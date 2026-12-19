package design.inherent.skyweaveprison.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** New saved generator; emits only the requested chunk from immutable local structural plans. */
public final class SpatialPrisonGenerator extends ChunkGenerator implements PrisonTerrain {
    public static final MapCodec<SpatialPrisonGenerator> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(SpatialPrisonGenerator::getBiomeSource),
            PrisonSpatialProfile.CODEC.fieldOf("profile").forGetter(g->g.profile),
            Codec.intRange(1,2).fieldOf("layout_revision").forGetter(g->g.layoutRevision)
    ).apply(i,SpatialPrisonGenerator::new));
    public final PrisonSpatialProfile profile;
    public final int layoutRevision;
    private final Map<PrisonSpatialPlan.Material,BlockState> palette;
    private record Seeded(long seed,PrisonSpatialPlanner planner) {}
    private volatile Seeded seeded;

    public SpatialPrisonGenerator(BiomeSource biomes,PrisonSpatialProfile profile) {
        this(biomes,profile,1);
    }
    public SpatialPrisonGenerator(BiomeSource biomes,PrisonSpatialProfile profile,int layoutRevision) {
        super(biomes);this.profile=Objects.requireNonNull(profile);
        if (layoutRevision<1 || layoutRevision>2) throw new IllegalArgumentException("Unsupported spatial layout revision");
        this.layoutRevision=layoutRevision;
        var map=new EnumMap<PrisonSpatialPlan.Material,BlockState>(PrisonSpatialPlan.Material.class);
        map.put(PrisonSpatialPlan.Material.UNOWNED,Blocks.AIR.defaultBlockState());
        map.put(PrisonSpatialPlan.Material.AIR,Blocks.AIR.defaultBlockState());
        map.put(PrisonSpatialPlan.Material.WALL,block(profile.wall()));
        map.put(PrisonSpatialPlan.Material.FLOOR,block(profile.floor()));
        map.put(PrisonSpatialPlan.Material.DETAIL,block(profile.detail()));
        map.put(PrisonSpatialPlan.Material.LIGHT,block(profile.light()));
        var stairId=ResourceLocation.parse(profile.stairs());
        if (!BuiltInRegistries.BLOCK.containsKey(stairId) || !(BuiltInRegistries.BLOCK.get(stairId) instanceof StairBlock))
            throw new IllegalArgumentException("Spatial stairs need a native stair block: "+stairId);
        var stairs=BuiltInRegistries.BLOCK.get(stairId).defaultBlockState()
                .setValue(StairBlock.HALF,Half.BOTTOM).setValue(StairBlock.SHAPE,StairsShape.STRAIGHT)
                .setValue(StairBlock.WATERLOGGED,false);
        map.put(PrisonSpatialPlan.Material.STAIR_NORTH,stairs.setValue(StairBlock.FACING,Direction.NORTH));
        map.put(PrisonSpatialPlan.Material.STAIR_EAST,stairs.setValue(StairBlock.FACING,Direction.EAST));
        map.put(PrisonSpatialPlan.Material.STAIR_SOUTH,stairs.setValue(StairBlock.FACING,Direction.SOUTH));
        map.put(PrisonSpatialPlan.Material.STAIR_WEST,stairs.setValue(StairBlock.FACING,Direction.WEST));
        palette=Map.copyOf(map);
    }
    private static BlockState block(String name) {
        var id=ResourceLocation.parse(name);
        if (!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalArgumentException("Unknown spatial block: "+name);
        var state=BuiltInRegistries.BLOCK.get(id).defaultBlockState();
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()
                || state.getBlock() instanceof FallingBlock || state.is(Blocks.TNT) || state.is(Blocks.MAGMA_BLOCK)
                || !Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO)))
            throw new IllegalArgumentException("Spatial volume needs a stable full-cube palette: "+name);
        return state;
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public synchronized ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures,RandomState random,long seed) {
        if (seeded!=null && seeded.seed!=seed) throw new IllegalStateException("Spatial generator is already bound to another seed");
        if (seeded==null) seeded=new Seeded(seed,new PrisonSpatialPlanner(seed^profile.salt(),layoutRevision));
        return ChunkGeneratorStructureState.createForFlat(random,seed,getBiomeSource(),java.util.stream.Stream.empty());
    }
    public PrisonSpatialPlanner.Result plan(int districtX,int districtZ) {
        var current=seeded;
        if (current==null) throw new IllegalStateException("Spatial generator seed is not bound");
        return current.planner.planLocal(districtX,districtZ);
    }
    public BlockState state(PrisonSpatialPlan.Material material) { return palette.get(Objects.requireNonNull(material)); }
    public BlockState stateAt(int x,int y,int z) {
        if (y==0) return Blocks.BEDROCK.defaultBlockState();
        if (y<profile.verticalOffset() || y>=profile.verticalOffset()+192) return Blocks.AIR.defaultBlockState();
        var plan=plan(Math.floorDiv(x,256),Math.floorDiv(z,256)).structure();
        return state(plan.materialAt(Math.floorMod(x,256),y-profile.verticalOffset(),Math.floorMod(z,256)));
    }
    @Override public PrisonTerrain.Point entry(int districtX,int districtZ) {
        // Central ground routes cover 127..129, including the partial districts at world limits.
        plan(districtX,districtZ);
        long originX=(long)districtX*256,originZ=(long)districtZ*256;
        int x=(int)Math.clamp(originX+128,-30_000_000,29_999_999);
        int z=(int)Math.clamp(originZ+128,-30_000_000,29_999_999);
        return new PrisonTerrain.Point(x,profile.verticalOffset()+PrisonSpatialPlanner.FLOOR_Y+1,z);
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState random,StructureManager structures,ChunkAccess chunk) {
        var at=chunk.getPos();var plan=plan(Math.floorDiv(at.x,16),Math.floorDiv(at.z,16)).structure();
        if (chunk.getMinBuildHeight()>0 || chunk.getMaxBuildHeight()<profile.verticalOffset()+192)
            throw new IllegalArgumentException("Dimension height cannot contain the complete spatial profile");
        var position=new BlockPos.MutableBlockPos();
        var surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var floor=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            var bedrock=Blocks.BEDROCK.defaultBlockState();chunk.setBlockState(position.set(x,0,z),bedrock,false);
            surface.update(x,0,z,bedrock);floor.update(x,0,z,bedrock);
        }
        plan.emitChunk(Math.floorMod(at.x,16),Math.floorMod(at.z,16),(x,z,from,to,material)->{
            var state=state(material);if (state.isAir()) return;
            int localX=Math.floorMod(x,16),localZ=Math.floorMod(z,16);
            for (int y=from+profile.verticalOffset();y<to+profile.verticalOffset();y++) {
                chunk.setBlockState(position.set(localX,y,localZ),state,false);
                surface.update(localX,y,localZ,state);floor.update(localX,y,localZ,state);
            }
        });
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState random) {
        var result=new BlockState[level.getHeight()];Arrays.fill(result,Blocks.AIR.defaultBlockState());
        if (level.getMinBuildHeight()<=0 && level.getMaxBuildHeight()>0) result[-level.getMinBuildHeight()]=Blocks.BEDROCK.defaultBlockState();
        var plan=plan(Math.floorDiv(x,256),Math.floorDiv(z,256)).structure();
        for (var run : plan.column(Math.floorMod(x,256),Math.floorMod(z,256))) {
            var state=state(run.material());
            int from=Math.max(level.getMinBuildHeight(),run.minY()+profile.verticalOffset());
            int to=Math.min(level.getMaxBuildHeight(),run.maxY()+profile.verticalOffset());
            if (from<to) Arrays.fill(result,from-level.getMinBuildHeight(),to-level.getMinBuildHeight(),state);
        }
        return new NoiseColumn(level.getMinBuildHeight(),result);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState random) {
        var plan=plan(Math.floorDiv(x,256),Math.floorDiv(z,256)).structure();
        var column=plan.column(Math.floorMod(x,256),Math.floorMod(z,256));
        for (int i=column.size()-1;i>=0;i--) {
            var run=column.get(i);int from=Math.max(level.getMinBuildHeight(),run.minY()+profile.verticalOffset());
            int to=Math.min(level.getMaxBuildHeight(),run.maxY()+profile.verticalOffset());
            if (from<to && type.isOpaque().test(state(run.material()))) return to;
        }
        return level.getMinBuildHeight()<=0 && level.getMaxBuildHeight()>0?1:level.getMinBuildHeight();
    }
    @Override public void buildSurface(WorldGenRegion level,StructureManager structures,RandomState random,ChunkAccess chunk) {}
    @Override public void applyCarvers(WorldGenRegion level,long seed,RandomState random,BiomeManager biomes,StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step) {}
    @Override public void spawnOriginalMobs(WorldGenRegion level) {}
    @Override public int getGenDepth() { return 256; }
    @Override public int getMinY() { return 0; }
    @Override public int getSeaLevel() { return 0; }
    @Override public void addDebugScreenInfo(List<String> lines,RandomState random,BlockPos at) {
        lines.add("Spatial prison: "+profile.identity()+" / district "+Math.floorDiv(at.getX(),256)+", "+Math.floorDiv(at.getZ(),256));
    }
}
