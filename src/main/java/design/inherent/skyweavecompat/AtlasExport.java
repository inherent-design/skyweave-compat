package design.inherent.skyweavecompat;

import com.google.gson.Gson;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import design.inherent.skyweavecompat.terrain.IslandAccess;
import design.inherent.skyweavecompat.terrain.RegionalAtlas;
import design.inherent.skyweavecompat.terrain.RegionalWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A bounded, local survey. No tickets, block writes, generation hooks or outbound seed packets. */
public final class AtlasExport {
    public interface Terrain {
        Integer sample(int x, int z, Map<String,Object> point);
    }

    private static final int SIZE = 65;
    private static final Map<MinecraftServer,AtlasExport> JOBS = new java.util.concurrent.ConcurrentHashMap<>();
    private final CommandSourceStack source;
    private final ServerLevel level;
    private final int x0, z0, y, step;
    private final Map<String,Object> data = new LinkedHashMap<>();
    private final Map<String,Object> palettes = new TreeMap<>();
    private final Map<String,Integer> blocks = new TreeMap<>();
    private final Map<String,Object> starts = new TreeMap<>();
    private final List<Map<String,Object>> points = new ArrayList<>();
    private final Terrain terrain;
    private final Object resources;
    private CompletableFuture<String> writing;

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> install(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            var job = JOBS.get(event.getServer());
            if (job != null) job.advance();
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> JOBS.remove(event.getServer()));
    }

    static void install(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = dispatcher.getRoot().getChild("skyweave");
        if (root != null && root.getChild("debug") != null) return;
        dispatcher.register(Commands.literal("skyweave")
                .then(Commands.literal("debug").requires(s -> SkyweaveCommands.trusted(s, 4))
                    .executes(c -> SkyweaveCommands.help(c.getSource(),"debug"))
                    .then(Commands.literal("atlas")
                        .executes(c -> start(c.getSource(),16))
                        .then(Commands.argument("step", IntegerArgumentType.integer(1,256))
                            .executes(c -> start(c.getSource(),IntegerArgumentType.getInteger(c,"step"))))
                        .then(Commands.literal("cancel").executes(c -> cancel(c.getSource()))))));
    }

    private static Component message(String name, Object... args) {
        return Component.translatable("skyweave_compat.commands.atlas." + name, args);
    }

    private static int cancel(CommandSourceStack source) {
        if (!SkyweaveCommands.trusted(source, 4)) return 0;
        var job = JOBS.get(source.getServer());
        if (job != null && job.writing != null) {
            source.sendFailure(message("writing"));
            return 0;
        }
        boolean cancelled = JOBS.remove(source.getServer()) != null;
        source.sendSuccess(() -> message(cancelled ? "cancelled" : "idle"), false);
        return cancelled ? 1 : 0;
    }

    private static int start(CommandSourceStack source, int step) {
        if (!SkyweaveCommands.trusted(source, 4)) return 0;
        if (JOBS.containsKey(source.getServer())) {
            source.sendFailure(message("busy"));
            return 0;
        }
        var level = source.getLevel();
        if (OptionalIntegrations.loaded("skyweave")) {
            if (RegionalWorld.matches(level) != RegionalWorld.owns(level)) {
                source.sendFailure(message("unavailable"));
                return 0;
            }
            if (RegionalWorld.matches(level)) {
                var pos = BlockPos.containing(source.getPosition());
                int margin = step * (SIZE / 2);
                if (Math.abs((long)pos.getX()) + margin > 29_999_984 || Math.abs((long)pos.getZ()) + margin > 29_999_984) {
                    source.sendFailure(message("outside"));
                    return 0;
                }
            }
        }
        try {
            var survey = new AtlasExport(source,step);
            JOBS.put(source.getServer(),survey);
            source.sendSuccess(() -> message("started",step,survey.y),false);
            return 1;
        } catch (RuntimeException failure) {
            LogUtils.getLogger().warn("Cannot start island atlas",failure);
            source.sendFailure(message("failed"));
            return 0;
        }
    }

    private AtlasExport(CommandSourceStack source, int step) {
        this.source = source;
        this.level = source.getLevel();
        resources = level.getServer().getResourceManager();
        this.step = step;
        var origin = BlockPos.containing(source.getPosition());
        x0 = origin.getX() - step * (SIZE/2);
        z0 = origin.getZ() - step * (SIZE/2);
        y = Math.clamp(origin.getY(),level.getMinBuildHeight(),level.getMaxBuildHeight()-1);
        data.put("format","island-atlas/1");
        data.put("seed",Long.toString(level.getSeed()));
        data.put("dimension",level.dimension().location().toString());
        data.put("generator",level.getChunkSource().getGenerator().getClass().getName());
        data.put("packs",List.copyOf(level.getServer().getPackRepository().getSelectedIds()));
        data.put("size",SIZE);
        data.put("step",step);
        data.put("x",x0);
        data.put("z",z0);
        data.put("y",y);
        data.put("biomes",palettes);
        data.put("blocks",blocks);
        data.put("structures",starts);
        data.put("points",points);
        if (RegionalWorld.matches(level)) terrain = new RegionalAtlas(IslandAccess.open(level), y, data);
        else terrain = OptionalIntegrations.selection().enabled(Feature.TERRAIN)
                ? design.inherent.skyweavecompat.terrain.AtlasIslands.open(level,data) : null;
    }

    private void advance() {
        var server = level.getServer();
        try {
            if (writing != null) {
                if (!writing.isDone()) return;
                JOBS.remove(server,this);
                var name = writing.join();
                if (SkyweaveCommands.trusted(source, 4)) source.sendSuccess(() -> message("saved",name),false);
                return;
            }
            var player = source.getPlayer();
            if (server.getLevel(level.dimension()) != level || server.getResourceManager() != resources
                    || (player != null && (server.getPlayerList().getPlayer(player.getUUID()) != player
                    || !player.hasPermissions(4)))) {
                JOBS.remove(server,this);
                source.sendFailure(message("expired"));
                return;
            }
            long start = System.nanoTime();
            for (int i=0; i<48 && points.size()<SIZE*SIZE; i++) {
                int index = points.size();
                sample(x0 + index % SIZE * step, z0 + index / SIZE * step);
                if (System.nanoTime()-start > 2_000_000L) break;
            }
            if (points.size() < SIZE*SIZE) return;
            var dir = server.getServerDirectory().resolve("debug");
            // Hand off detached scalar values only. Never read level state on the writer thread.
            writing = CompletableFuture.supplyAsync(() -> {
                try {
                    return "debug/"+save(dir,data).getFileName();
                } catch (IOException e) {
                    throw new CompletionException(e);
                }
            },net.minecraft.Util.ioPool());
        } catch (RuntimeException failure) {
            LogUtils.getLogger().warn("Cannot export island atlas",failure);
            source.sendFailure(message("failed"));
            JOBS.remove(server,this);
        }
    }

    static Path save(Path dir, Map<String,Object> data) throws IOException {
        Files.createDirectories(dir);
        if (!Files.isDirectory(dir, java.nio.file.LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Atlas output requires a local debug directory");
        var path = Files.createTempFile(dir,"islands-", ".partial");
        var target = path.resolveSibling(path.getFileName().toString().replace(".partial",".atlas.json"));
        try {
            try (var writer = Files.newBufferedWriter(path)) { new Gson().toJson(data,writer); }
            Files.move(path,target);
        } finally {
            Files.deleteIfExists(path);
        }
        return target;
    }

    private static String id(Holder<?> holder) {
        return holder.unwrapKey().map(key -> key.location().toString()).orElse("(inline)");
    }

    private static Map<String,List<String>> roster(ChunkGenerator generator, Holder<Biome> biome) {
        var generation = generator.getBiomeGenerationSettings(biome);
        var result = new TreeMap<String,List<String>>();
        for (var step : GenerationStep.Carving.values()) {
            var names = new ArrayList<String>();
            generation.getCarvers(step).forEach(entry -> names.add(id(entry)));
            result.put("CARVERS_"+step,names);
        }
        var all = generation.features();
        for (var step : GenerationStep.Decoration.values())
            if (step.ordinal()<all.size()) result.put(step.name(),all.get(step.ordinal()).stream().map(AtlasExport::id).toList());
        return result;
    }

    static Map<String,Object> fields(ChunkGenerator generator, RandomState random, LevelHeightAccessor level,
            Terrain terrain, Map<String,Object> palettes, int x, int y, int z) {
        var router = random.router();
        var p = new DensityFunction.SinglePointContext(x,y,z);
        Map<String,Object> row = new LinkedHashMap<>();
        row.put("temperature",router.temperature().compute(p));
        row.put("humidity",router.vegetation().compute(p));
        row.put("erosion",router.erosion().compute(p));
        row.put("continents",router.continents().compute(p));
        row.put("ridges",router.ridges().compute(p));
        row.put("depth",router.depth().compute(p));
        row.put("initial",router.initialDensityWithoutJaggedness().compute(p));
        row.put("density",router.finalDensity().compute(p));
        var biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(y),
                QuartPos.fromBlock(z),random.sampler());
        row.put("biome",id(biome));
        palettes.computeIfAbsent(id(biome),key -> roster(generator,biome));
        if (terrain != null) row.put("height",terrain.sample(x,z,row));
        else if (generator.getClass()==NoiseBasedChunkGenerator.class) {
            int top = generator.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,level,random);
            if (top>level.getMinBuildHeight()) row.put("height",top-1);
        }
        return row;
    }

    private void sample(int x, int z) {
        var chunks = level.getChunkSource();
        var row = fields(chunks.getGenerator(),chunks.randomState(),level,terrain,palettes,x,y,z);
        var chunk = chunks.getChunkNow(x>>4,z>>4);
        if (chunk != null) {
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15);
            row.put("loaded",true);
            if (top>=level.getMinBuildHeight()) {
                var pos = new BlockPos(x,top,z);
                var state = chunk.getBlockState(pos);
                var name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                row.put("surface",top);
                row.put("block",name);
                blocks.computeIfAbsent(name,key -> state.getMapColor(chunk,pos).col);
                row.put("surfaceBiome",id(chunk.getNoiseBiome(x>>2,top>>2,z>>2)));
            }
            int caveAir=0, ore=0, foliage=0;
            for (var section : chunk.getSections()) {
                for (int dy=0;dy<16;dy++) {
                    var block = section.getBlockState(x&15,dy,z&15).getBlock();
                    if (block == net.minecraft.world.level.block.Blocks.CAVE_AIR) caveAir++;
                    var path = BuiltInRegistries.BLOCK.getKey(block).getPath();
                    if (path.endsWith("_ore")) ore++;
                    if (path.endsWith("_log") || path.endsWith("_leaves")) foliage++;
                }
            }
            row.put("caveAir",caveAir);
            row.put("ore",ore);
            row.put("logs",foliage);
            var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            chunk.getAllStarts().forEach((structure,start) -> {
                if (start.isValid()) {
                    var at = start.getChunkPos();
                    String key = registry.getKey(structure)+"@"+at.x+","+at.z;
                    starts.putIfAbsent(key,Map.of("x",at.getMiddleBlockX(),"z",at.getMiddleBlockZ(),"id",registry.getKey(structure).toString()));
                }
            });
        }
        points.add(row);
    }
}
