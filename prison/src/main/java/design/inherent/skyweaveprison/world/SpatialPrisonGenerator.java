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
            Codec.intRange(1,3).fieldOf("layout_revision").forGetter(g->g.layoutRevision)
    ).apply(i,SpatialPrisonGenerator::new));
    public final PrisonSpatialProfile profile;
    public final int layoutRevision;
    private final Map<PrisonSpatialPlan.Material,BlockState> palette;
    private final PrisonFittings fittings;
    private record Seeded(long seed,PrisonSpatialPlanner planner) {}
    private volatile Seeded seeded;
    private volatile CourtNetwork network;
    private String providerIdentity;
    private MainIslands islands;
    public MainIslands islands() { return network==null ? null : islands; }
    public String providerIdentity() { return Objects.requireNonNull(providerIdentity); }
    public CourtNetwork.Socket socketAt(BlockPos pos) {
        if (layoutRevision!=3 || (pos.getY()!=49 && pos.getY()!=73 && pos.getY()!=97)) return null;
        return district(pos.getX()>>8,pos.getZ()>>8).socketAt(pos.getX(),pos.getY(),pos.getZ());
    }
    public MainIslands.Main mainAt(BlockPos pos) {
        var socket=socketAt(pos);
        return socket==null ? null : socket.main();
    }
    private final Map<Long,CourtNetwork.District> districts = new LinkedHashMap<>(32,0.75f,true);

    public SpatialPrisonGenerator(BiomeSource biomes,PrisonSpatialProfile profile) {
        this(biomes,profile,1);
    }
    public SpatialPrisonGenerator(BiomeSource biomes,PrisonSpatialProfile profile,int layoutRevision) {
        super(biomes);this.profile=Objects.requireNonNull(profile);
        if (layoutRevision<1 || layoutRevision>3 || !profile.validConstruction() || (layoutRevision==3)!=profile.construction().isPresent()) throw new IllegalArgumentException("Unsupported spatial layout revision");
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
        profile.construction().ifPresent(policy -> {
            CourtPolicy.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,policy).getOrThrow();
            map.put(PrisonSpatialPlan.Material.TRIM,block(policy.trim()));
            map.put(PrisonSpatialPlan.Material.SKY,design.inherent.skyweaveprison.PrisonContent.SKY.get().defaultBlockState());
            map.put(PrisonSpatialPlan.Material.EXIT,design.inherent.skyweaveprison.PrisonContent.EXIT.get().defaultBlockState());
            policy.cellMasonry().ifPresent(id->map.put(PrisonSpatialPlan.Material.CELL_BRICK,block(id)));
            policy.galleries().ifPresent(g -> {
                map.put(PrisonSpatialPlan.Material.MASONRY,block(g.masonry()));
                map.put(PrisonSpatialPlan.Material.IRON,block(g.iron()));
                var bench=fitting(g.bench());
                if (!bench.is(Blocks.OAK_SLAB) || bench.hasBlockEntity())
                    throw new IllegalArgumentException("Expected a passive oak bench");
                map.put(PrisonSpatialPlan.Material.BENCH,bench
                        .setValue(BlockStateProperties.SLAB_TYPE,SlabType.BOTTOM)
                        .setValue(BlockStateProperties.WATERLOGGED,false));
            });
            var deck = fitting(policy.deck());
            if (deck.hasBlockEntity() || deck.getCollisionShape(EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty())
                throw new IllegalArgumentException("Unsupported Deco platform: "+policy.deck());
            map.put(PrisonSpatialPlan.Material.DECK,deck);
            for (var role : List.of(policy.table(),policy.basin(),policy.sink(),policy.toilet())) fitting(role);
        });
        fittings=profile.construction().filter(p->p.rooms().isPresent()).map(PrisonFittings::new).orElse(null);
        if (fittings!=null) {
            map.put(PrisonSpatialPlan.Material.QUARTZ,Blocks.SMOOTH_QUARTZ.defaultBlockState());
            map.put(PrisonSpatialPlan.Material.GLASS,Blocks.GLASS.defaultBlockState());
            map.put(PrisonSpatialPlan.Material.BARS,Blocks.IRON_BARS.defaultBlockState()
                    .setValue(BlockStateProperties.WEST,true).setValue(BlockStateProperties.EAST,true));
            map.put(PrisonSpatialPlan.Material.CROSS_BARS,Blocks.IRON_BARS.defaultBlockState()
                    .setValue(BlockStateProperties.NORTH,true).setValue(BlockStateProperties.SOUTH,true));
            map.put(PrisonSpatialPlan.Material.WOOL,Blocks.WHITE_WOOL.defaultBlockState());
            map.put(PrisonSpatialPlan.Material.BOOKS,Blocks.BOOKSHELF.defaultBlockState());
            map.put(PrisonSpatialPlan.Material.WOOD,Blocks.OAK_PLANKS.defaultBlockState());
            map.put(PrisonSpatialPlan.Material.TROUGH,Blocks.WATER_CAULDRON.defaultBlockState());
            map.put(PrisonSpatialPlan.Material.PANEL,Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
        }
        palette=Map.copyOf(map);
    }
    static BlockState fitting(String name) {
        var id=ResourceLocation.parse(name);
        var state=BuiltInRegistries.BLOCK.getOptional(id)
                .orElseThrow(() -> new IllegalArgumentException("Missing Prison fitting: "+name)).defaultBlockState();
        if (state.isAir() || !state.getFluidState().isEmpty() || state.getBlock() instanceof FallingBlock)
            throw new IllegalArgumentException("Unsafe Prison fitting state: "+name);
        return state;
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
        if (seeded==null) seeded=new Seeded(seed,layoutRevision==3 ? null : new PrisonSpatialPlanner(seed^profile.salt(),layoutRevision));
        return ChunkGeneratorStructureState.createForFlat(random,seed,getBiomeSource(),java.util.stream.Stream.empty());
    }
    /** Called after the saved Prison and Overworld identities pass, before terrain access. */
    public synchronized void bindNetwork(String identity, MainIslands source) {
        if (layoutRevision!=3 || seeded==null) throw new IllegalStateException("Court network is not seeded");
        if (network!=null) {
            if (!providerIdentity.equals(identity)) throw new IllegalStateException("Prison island provider changed");
            return;
        }
        providerIdentity=Objects.requireNonNull(identity);
        islands=source;
        network=new CourtNetwork(seeded.seed^profile.salt(),profile.construction().orElseThrow(),source);
    }
    public List<HousingSurvey.Wing> housingDoors(CourtNetwork.Socket socket) {
        var policy=profile.construction().orElseThrow();
        if (network==null || policy.version()<5)
            throw new IllegalStateException("Housing directions require construction 5 or later");
        return HousingSurvey.local(socket,seeded.seed^profile.salt(),policy.rooms().orElseThrow());
    }

    public List<RoomDirectory.Door> roomDoors(CourtNetwork.Socket socket,RoomDirectory.Level level) {
        var policy=profile.construction().orElseThrow();
        if (network==null || policy.version()<5)
            throw new IllegalStateException("Room directions require construction 5 or later");
        return RoomDirectory.doors(socket,seeded.seed^profile.salt(),policy.rooms().orElseThrow(),level);
    }

    /** Read-only location review. Does not request chunks or grant player discoveries. */
    public HousingSurvey housing(CourtNetwork.Socket entry) {
        if (islands()==null || profile.construction().orElseThrow().version()<5)
            throw new IllegalStateException("Stacked housing review requires a bound provider and construction 5 or later");
        return HousingSurvey.find(islands(),seeded.seed^profile.salt(),profile.construction().orElseThrow().rooms().orElseThrow(),
                entry.main().blockX()>>8,entry.main().blockZ()>>8,this::district);
    }

    public CourtNetwork.District district(int x,int z) {
        var current=network;
        if (current==null) throw new IllegalStateException("Court generation requires verified island profiles");
        long key=((long)x<<32)|Integer.toUnsignedLong(z);
        synchronized (districts) {
            var cached=districts.get(key);
            if (cached!=null) return cached;
        }
        var built=current.plan(x,z);
        synchronized (districts) {
            districts.put(key,built);
            if (districts.size()>32) districts.remove(districts.keySet().iterator().next());
        }
        return built;
    }
    public PrisonSpatialPlan structure(int x,int z) {
        return layoutRevision==3 ? district(x,z).structure() : plan(x,z).structure();
    }
    public PrisonSpatialPlanner.Result plan(int districtX,int districtZ) {
        if (layoutRevision==3) throw new IllegalStateException("Use district() for court network sockets");
        var current=seeded;
        if (current==null) throw new IllegalStateException("Spatial generator seed is not bound");
        return current.planner.planLocal(districtX,districtZ);
    }
    public BlockState state(PrisonSpatialPlan.Material material) { return palette.get(Objects.requireNonNull(material)); }
    public boolean furnished() { return fittings!=null; }
    private BlockState resolve(PrisonSpatialPlan plan,int x,int y,int z,PrisonSpatialPlan.Material material) {
        if (material!=PrisonSpatialPlan.Material.FITTING) return state(material);
        return fittings.state(plan.fittings().get(new PrisonSpatialPlan.Point(x&255,y,z&255)));
    }
    public BlockState stateAt(int x,int y,int z) {
        if (y==0) return Blocks.BEDROCK.defaultBlockState();
        if (y<profile.verticalOffset() || y>=profile.verticalOffset()+192) return Blocks.AIR.defaultBlockState();
        var plan=structure(Math.floorDiv(x,256),Math.floorDiv(z,256));
        int localY=y-profile.verticalOffset();
        return resolve(plan,x,localY,z,plan.materialAt(x&255,localY,z&255));
    }
    @Override public PrisonTerrain.Point entry(int districtX,int districtZ) {
        if (layoutRevision==3) {
            var sockets=district(districtX,districtZ).sockets();
            if (!sockets.isEmpty()) {
                var socket=sockets.getFirst();
                return new PrisonTerrain.Point(socket.main().blockX()+2,socket.exitY(),socket.main().blockZ());
            }
        }
        // Central ground routes cover 127..129, including the partial districts at world limits.
        structure(districtX,districtZ);
        long originX=(long)districtX*256,originZ=(long)districtZ*256;
        int x=(int)Math.clamp(originX+128,-30_000_000,29_999_999);
        int z=(int)Math.clamp(originZ+128,-30_000_000,29_999_999);
        return new PrisonTerrain.Point(x,profile.verticalOffset()+PrisonSpatialPlanner.FLOOR_Y+1,z);
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender,RandomState random,StructureManager structures,ChunkAccess chunk) {
        var at=chunk.getPos();var plan=structure(Math.floorDiv(at.x,16),Math.floorDiv(at.z,16));
        if (chunk.getMinBuildHeight()>0 || chunk.getMaxBuildHeight()<profile.verticalOffset()+192)
            throw new IllegalArgumentException("Dimension height cannot contain the complete spatial profile");
        var position=new BlockPos.MutableBlockPos();
        var surface=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var floor=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            var bedrock=Blocks.BEDROCK.defaultBlockState();chunk.setBlockState(position.set(x,0,z),bedrock,false);
            surface.update(x,0,z,bedrock);floor.update(x,0,z,bedrock);
        }
        var actions=new ArrayList<Long>();
        plan.emitChunk(Math.floorMod(at.x,16),Math.floorMod(at.z,16),(x,z,from,to,material)->{
            var state=resolve(plan,x,from,z,material);if (state.isAir()) return;
            int localX=Math.floorMod(x,16),localZ=Math.floorMod(z,16);
            for (int y=from+profile.verticalOffset();y<to+profile.verticalOffset();y++) {
                position.set(at.getMinBlockX()+localX,y,at.getMinBlockZ()+localZ);
                chunk.setBlockState(position,state,false);
                if (material==PrisonSpatialPlan.Material.FITTING) {
                    var fit=plan.fittings().get(new PrisonSpatialPlan.Point(x,y-profile.verticalOffset(),z));
                    PrisonFittings.initialize(chunk,position.immutable(),state,fit);
                    if (fit.fixture().cache() || fit.fixture().workstation()) actions.add(position.asLong());
                } else if (material==PrisonSpatialPlan.Material.PANEL) actions.add(position.asLong());
                surface.update(localX,y,localZ,state);floor.update(localX,y,localZ,state);
            }
        });
        if (!actions.isEmpty()) GeneratedActions.record(chunk,actions);
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState random) {
        var result=new BlockState[level.getHeight()];Arrays.fill(result,Blocks.AIR.defaultBlockState());
        if (level.getMinBuildHeight()<=0 && level.getMaxBuildHeight()>0) result[-level.getMinBuildHeight()]=Blocks.BEDROCK.defaultBlockState();
        var plan=structure(Math.floorDiv(x,256),Math.floorDiv(z,256));
        for (var run : plan.column(Math.floorMod(x,256),Math.floorMod(z,256))) {
            var state=resolve(plan,x,run.minY(),z,run.material());
            int from=Math.max(level.getMinBuildHeight(),run.minY()+profile.verticalOffset());
            int to=Math.min(level.getMaxBuildHeight(),run.maxY()+profile.verticalOffset());
            if (from<to) Arrays.fill(result,from-level.getMinBuildHeight(),to-level.getMinBuildHeight(),state);
        }
        return new NoiseColumn(level.getMinBuildHeight(),result);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState random) {
        var plan=structure(Math.floorDiv(x,256),Math.floorDiv(z,256));
        var column=plan.column(Math.floorMod(x,256),Math.floorMod(z,256));
        for (int i=column.size()-1;i>=0;i--) {
            var run=column.get(i);int from=Math.max(level.getMinBuildHeight(),run.minY()+profile.verticalOffset());
            int to=Math.min(level.getMaxBuildHeight(),run.maxY()+profile.verticalOffset());
            if (from<to && type.isOpaque().test(resolve(plan,x,run.minY(),z,run.material()))) return to;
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
