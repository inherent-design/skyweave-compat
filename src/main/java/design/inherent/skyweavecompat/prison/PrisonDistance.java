package design.inherent.skyweavecompat.prison;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.*;
import com.seibel.distanthorizons.api.interfaces.block.*;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.*;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.objects.data.*;
import com.seibel.distanthorizons.coreapi.DependencyInjection.WorldGeneratorInjector;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.world.*;
import design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Level-local C14–C17 prediction. DH owns the queue, pool, cache and all downsampling. */
public final class PrisonDistance implements IDhApiWorldGenerator {
    @FunctionalInterface interface Plans { PrisonSpatialPlan get(int x,int z); }
    record Surface(IDhApiBlockStateWrapper block,int emission) {}
    private final Plans plans;
    private final int offset;
    private final IDhApiBiomeWrapper biome;
    private final IDhApiBlockStateWrapper air, bedrock;
    private final Map<Material,Surface> palette;
    private final ConcurrentMap<Long,CompletableFuture<PrisonSpatialPlan>> building=new ConcurrentHashMap<>();
    private volatile long epoch;
    private volatile boolean unloaded;

    static boolean supports(int version) {
        return version>=14 && version<=17;
    }

    public static void register() {
        DhApi.events.bind(DhApiLevelLoadEvent.class,new DhApiLevelLoadEvent() {
            @Override public void onLevelLoad(DhApiEventParam<EventParam> event) {
                var wrapper=event.value.levelWrapper;
                if (!(wrapper.getWrappedMcObject() instanceof ServerLevel level)
                        || !level.dimension().equals(PrisonContent.DIMENSION)
                        || !(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator source)
                        || source.layoutRevision!=3 || source.getGenDepth()!=512 || level.getMinBuildHeight()!=0
                        || level.getHeight()!=512 || !supports(source.profile.construction().orElseThrow().version())) return;
                try {
                    if (WorldGeneratorInjector.INSTANCE.get(wrapper)!=null) return;
                    var result=DhApi.worldGenOverrides.registerWorldGeneratorOverride(wrapper,create(wrapper,source));
                    if (!result.success) com.mojang.logging.LogUtils.getLogger().warn("DH declined Prison terrain: {}",result.message);
                } catch (RuntimeException unavailable) {
                    com.mojang.logging.LogUtils.getLogger().warn("Keeping standard DH generation in Prison",unavailable);
                }
            }
        });
        DhApi.events.bind(DhApiLevelUnloadEvent.class,new DhApiLevelUnloadEvent() {
            @Override public void onLevelUnload(DhApiEventParam<EventParam> event) {
                if (WorldGeneratorInjector.INSTANCE.get(event.value.levelWrapper) instanceof PrisonDistance owner)
                    owner.unload();
            }
        });
    }

    PrisonDistance(Plans plans,int offset,IDhApiBiomeWrapper biome,IDhApiBlockStateWrapper air,
            IDhApiBlockStateWrapper bedrock,Map<Material,Surface> palette) {
        this.plans=plans;
        this.offset=offset;
        this.biome=biome;
        this.air=air;
        this.bedrock=bedrock;
        this.palette=new EnumMap<>(palette);
    }

    private static PrisonDistance create(IDhApiLevelWrapper level,SpatialPrisonGenerator generator) {
        var palette=new EnumMap<Material,Surface>(Material.class);
        var factory=DhApi.Delayed.wrapperFactory;
        var biomes=generator.getBiomeSource().possibleBiomes();
        if (biomes.size()!=1) throw new IllegalArgumentException("Expected a single Prison biome");
        var biome=factory.getBiomeWrapper(new Object[]{biomes.iterator().next()},level);
        var air=factory.getAirBlockStateWrapper();
        var bedrock=factory.getBlockStateWrapper(new Object[]{Blocks.BEDROCK.defaultBlockState()},level);
        for (var material:Material.values()) {
            if (!material.solid() || material.bedding() || material==Material.FITTING || material==Material.BLANKET) continue;
            var state=generator.state(material);
            if (state!=null) palette.put(material,new Surface(factory.getBlockStateWrapper(new Object[]{state},level),state.getLightEmission()));
        }
        return new PrisonDistance((x,z)->{
            if (generator.islands()==null) throw new CancellationException("Prison profile pending");
            return generator.structure(x,z);
        },generator.profile.verticalOffset(),biome,air,bedrock,palette);
    }

    @Override public EDhApiWorldGeneratorReturnType getReturnType() { return EDhApiWorldGeneratorReturnType.API_DATA_SOURCES; }
    @Override public void preGeneratorTaskStart() {}
    // DH can stop and recreate a queue for the same live level.
    @Override public synchronized void close() { epoch++; }
    synchronized void unload() { unloaded=true; close(); }

    private void check(long stamp) {
        if (unloaded || stamp!=epoch || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    private PrisonSpatialPlan district(int x,int z) {
        long key=((long)x<<32)|Integer.toUnsignedLong(z);
        var mine=new CompletableFuture<PrisonSpatialPlan>();
        var current=building.putIfAbsent(key,mine);
        if (current!=null) return current.join();
        try {
            var plan=plans.get(x,z);
            mine.complete(plan);
            return plan;
        } catch (Throwable failure) {
            mine.completeExceptionally(failure);
            throw failure;
        } finally { building.remove(key,mine); }
    }

    @Override public CompletableFuture<Void> generateLod(int chunkX,int chunkZ,int lodX,int lodZ,byte detail,
            IDhApiFullDataSource target,EDhApiDistantGeneratorMode mode,ExecutorService workers,Consumer<IDhApiFullDataSource> publish) {
        long stamp=epoch;
        if (detail!=0 || target.getWidthInDataColumns()!=64 || chunkX!=4L*lodX || chunkZ!=4L*lodZ)
            return CompletableFuture.failedFuture(new IllegalArgumentException("Expected an aligned 64-block Prison section"));
        try {
            return CompletableFuture.runAsync(()->{
                check(stamp);
                var plan=district(lodX>>2,lodZ>>2);
                int x0=(lodX&3)*64, z0=(lodZ&3)*64;
                // Share immutable plan runs within the request. Keep DH's mutable data
                // points separate and retain the original x-major publication order.
                var columns=new ArrayList<List<PrisonSpatialPlan.Run>>(Collections.nCopies(4096,null));
                for (int cx=x0/16;cx<x0/16+4;cx++) for (int cz=z0/16;cz<z0/16+4;cz++) {
                    check(stamp);
                    plan.columnTiles(cx,cz,(left,near,right,far,runs)->{
                        for (int x=left;x<right;x++) {
                            int base=(x-x0)*64-z0;
                            for (int z=near;z<far;z++) columns.set(base+z,runs);
                        }
                    });
                }
                var points=new ArrayList<DhApiTerrainDataPoint>();
                for (int x=0;x<64;x++) {
                    check(stamp);
                    for (int z=0;z<64;z++) {
                        points.clear();
                        int top=512;
                        for (var run:columns.get(x*64+z).reversed()) {
                            var block=palette.get(run.material());
                            if (block==null) continue;
                            int end=offset+run.maxY();
                            int start=offset+run.minY();
                            if (top>end) points.add(point(end,top,air,0));
                            points.add(point(start,end,block.block(),block.emission()));
                            top=start;
                        }
                        if (top>1) points.add(point(1,top,air,0));
                        points.add(point(0,1,bedrock,0));
                        // A native LIGHT column must outrank even a late prediction.
                        target.setApiDataPointColumn(x,z,EDhApiWorldGenerationStep.FEATURES,points);
                    }
                }
                synchronized (this) {
                    check(stamp);
                    publish.accept(target);
                }
            },workers);
        } catch (RejectedExecutionException stopped) { return CompletableFuture.failedFuture(stopped); }
    }

    private DhApiTerrainDataPoint point(int bottom,int top,IDhApiBlockStateWrapper block,int light) {
        return DhApiTerrainDataPoint.create((byte)0,light,0,bottom,top,block,biome);
    }
}
