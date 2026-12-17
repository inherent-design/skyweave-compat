package design.inherent.skyweaveprison.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Owns only its generated chunk. It never queries neighboring chunks or mutates saved geography. */
public final class PrisonGenerator extends ChunkGenerator {
    public static final MapCodec<PrisonGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.getBiomeSource()),
            PrisonProfile.CODEC.fieldOf("profile").forGetter(g -> g.profile),
            com.mojang.serialization.Codec.intRange(1,1).fieldOf("layout_revision").forGetter(g -> 1)
    ).apply(i, (biomes,profile,revision)->new PrisonGenerator(biomes,profile)));
    public final PrisonProfile profile;
    private final Map<RegionPlan.District, Palette> palettes;
    private volatile long worldSeed;
    private record Palette(BlockState floor, BlockState wall, BlockState ceiling, BlockState light, int height) {}

    public PrisonGenerator(BiomeSource biomes, PrisonProfile profile) {
        super(biomes);
        this.profile = profile;
        var map = new java.util.EnumMap<RegionPlan.District, Palette>(RegionPlan.District.class);
        for (var district : RegionPlan.District.values()) {
            var t = profile.template(district);
            map.put(district, new Palette(block(t.floor(),"floor"), block(t.wall(),"wall"), block(t.ceiling(),"ceiling"), block(t.light(),"light"), t.height()));
        }
        palettes = Map.copyOf(map);
    }
    private static BlockState block(String id,String role) {
        var key = ResourceLocation.parse(id);
        if (!BuiltInRegistries.BLOCK.containsKey(key)) throw new IllegalArgumentException("Unknown prison template block: " + id);
        var state = BuiltInRegistries.BLOCK.get(key).defaultBlockState();
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()
                ||state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock||state.is(Blocks.TNT)||state.is(Blocks.MAGMA_BLOCK)
                ||!state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO))
            throw new IllegalArgumentException("Prison "+role+" palette requires a stable, harmless full-cube block: " + id);
        if(role.equals("light")&&state.getLightEmission(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO)<=0)
            throw new IllegalArgumentException("Prison light palette block does not emit light in its default state: "+id);
        return state;
    }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState random, long seed) {
        worldSeed = seed;
        return ChunkGeneratorStructureState.createForFlat(random, seed, getBiomeSource(), java.util.stream.Stream.empty());
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    public BlockState stateAt(int x, int y, int z) {
        if (y == 0) return Blocks.BEDROCK.defaultBlockState();
        if(y<profile.floorY()||y>profile.floorY()+16)return Blocks.AIR.defaultBlockState();
        var plan = new RegionPlan(worldSeed ^ profile.salt()); var cell = RegionPlan.cell(x,z);
        var district = plan.district(cell); var palette = palettes.get(district);
        int lx = Math.floorMod(x,16), lz = Math.floorMod(z,16), dy = y - profile.floorY();
        if (dy == 0) return palette.floor;
        if (dy < 0 || dy > palette.height) return Blocks.AIR.defaultBlockState();
        boolean openRoof = district == RegionPlan.District.COURTYARD;
        if (dy == palette.height && !openRoof) return palette.ceiling;
        boolean west = lx == 0, east = lx == 15, north = lz == 0, south = lz == 15;
        if (west || east || north || south) {
            // Courtyard interiors have no cell seams. Outer doors use the same reciprocal graph.
            if (west && passage(plan,cell,new RegionPlan.Cell(cell.x()-1,cell.z()),lz,dy)) return Blocks.AIR.defaultBlockState();
            if (east && passage(plan,cell,new RegionPlan.Cell(cell.x()+1,cell.z()),lz,dy)) return Blocks.AIR.defaultBlockState();
            if (north && passage(plan,cell,new RegionPlan.Cell(cell.x(),cell.z()-1),lx,dy)) return Blocks.AIR.defaultBlockState();
            if (south && passage(plan,cell,new RegionPlan.Cell(cell.x(),cell.z()+1),lx,dy)) return Blocks.AIR.defaultBlockState();
            return palette.wall;
        }
        if (dy == palette.height - 1 && lx == 7 && lz == 7) return palette.light;
        // Fixed low shelves are decoration only and never occupy connectors or arrival clearance.
        if (district == RegionPlan.District.SERVICE && dy == 1 && lx == 2 && lz == 3)
            return Blocks.BARREL.defaultBlockState();
        return Blocks.AIR.defaultBlockState();
    }
    private boolean passage(RegionPlan plan, RegionPlan.Cell a, RegionPlan.Cell b, int along, int dy) {
        if (!plan.connects(a,b)) return false;
        if (plan.district(a) == RegionPlan.District.COURTYARD && plan.district(b) == RegionPlan.District.COURTYARD) return true;
        int low = 8 - profile.doorWidth()/2;
        return dy <= profile.doorHeight() && along >= low && along < low + profile.doorWidth();
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        var position = new BlockPos.MutableBlockPos();
        var surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        int height = profile.floorY() + 17;
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) for(int y=0;y<=height;y++) {
            var state = stateAt(chunk.getPos().getMinBlockX()+x,y,chunk.getPos().getMinBlockZ()+z);
            if (state.isAir()) continue;
            chunk.setBlockState(position.set(x,y,z),state,false);
            surface.update(x,y,z,state); floor.update(x,y,z,state);
            if(state.is(Blocks.BARREL)) {
                var global=new BlockPos(chunk.getPos().getMinBlockX()+x,y,chunk.getPos().getMinBlockZ()+z);
                var barrel=new net.minecraft.world.level.block.entity.BarrelBlockEntity(global,state);
                barrel.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        ResourceLocation.fromNamespaceAndPath("skyweave_prison","chests/service")),
                        RegionPlan.mix(worldSeed^global.asLong()));
                chunk.setBlockEntity(barrel);
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState random) {
        for(int y=Math.min(level.getMaxBuildHeight()-1,profile.floorY()+16);y>=level.getMinBuildHeight();y--)
            if(type.isOpaque().test(stateAt(x,y,z))) return y+1;
        return level.getMinBuildHeight();
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState random) {
        var states = new BlockState[level.getHeight()];
        for(int y=0;y<states.length;y++) states[y]=stateAt(x,y+level.getMinBuildHeight(),z);
        return new NoiseColumn(level.getMinBuildHeight(),states);
    }
    @Override public void buildSurface(WorldGenRegion level,StructureManager structures,RandomState random,ChunkAccess chunk) {}
    @Override public void applyCarvers(WorldGenRegion level,long seed,RandomState random,BiomeManager biomes,StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step) {}
    @Override public void spawnOriginalMobs(WorldGenRegion level) {}
    @Override public int getGenDepth() { return 256; }
    @Override public int getMinY() { return 0; }
    @Override public int getSeaLevel() { return 0; }
    @Override public void addDebugScreenInfo(List<String> lines,RandomState random,BlockPos pos) {
        lines.add("Prison profile: " + profile.identity() + " / region " + RegionPlan.region(pos.getX()) + ", " + RegionPlan.region(pos.getZ()));
    }
}
