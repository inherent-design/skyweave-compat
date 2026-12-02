package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlock;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Original Sable assembly and Simulated bearing, observed through Radars' native consumers. */
final class ClientRadarsAssemblyProbe {
    private final Minecraft mc;
    private final Path root;
    private final ServerLevel level;
    private final Consumer<ServerTickEvent.Post> ticker;
    private final Consumer<RenderFrameEvent.Post> renderer;
    private final List<ChunkPos> tickets = new ArrayList<>();
    private final JsonObject report = new JsonObject();
    private ServerSubLevel parent, child;
    private SwivelBearingBlockEntity bearing;
    private UUID childId;
    private int phase, ticks, elapsed, frames;
    private volatile String renderStage = "";
    private String previousStage = "";

    private ClientRadarsAssemblyProbe(Path root, Minecraft mc) {
        this.root = root;
        this.mc = mc;
        level = mc.getSingleplayerServer().overworld();
        ticker = event -> { if (event.getServer() == mc.getSingleplayerServer()) tick(); };
        renderer = event -> render();
    }

    static void start(Path root, Minecraft mc) {
        check(Files.isRegularFile(root.resolve("misc-review-fixture.json")) && mc.player != null
                && mc.getSingleplayerServer() != null, "Expected an owned integrated Radars fixture");
        var fixture = new ClientRadarsAssemblyProbe(root, mc);
        NeoForge.EVENT_BUS.addListener(fixture.ticker);
        NeoForge.EVENT_BUS.addListener(fixture.renderer);
    }

    private void tick() {
        try {
            check(++ticks < 1200, "Radars fixture exceeded tick bound; phase=" + phase + " report=" + report);
            elapsed++;
            if (phase == 0) {
                var base = new BlockPos(0, 0, 24);
                var blocks = new ArrayList<BlockPos>();
                for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) {
                    var pos = base.offset(x, 0, z);
                    var chunk = new ChunkPos(pos);
                    if (!tickets.contains(chunk)) {
                        check(!level.getForcedChunks().contains(chunk.toLong()), "Foreign fixture chunk ticket");
                        check(level.setChunkForced(chunk.x, chunk.z, true), "Chunk ticket refused");
                        tickets.add(chunk);
                    }
                    check(level.getBlockState(pos).isAir(), "Large fixture would replace existing content: " + pos);
                    level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState());
                    blocks.add(pos);
                }
                var bearingPos = base.offset(16, 1, 16);
                check(level.getBlockState(bearingPos).isAir(), "Bearing position occupied");
                level.setBlockAndUpdate(bearingPos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("simulated:swivel_bearing")).defaultBlockState()
                        .setValue(SwivelBearingBlock.FACING, Direction.UP));
                blocks.add(bearingPos);
                parent = SubLevelAssemblyHelper.assembleBlocks(level, base, blocks, BoundingBox3i.from(blocks));
                check(parent != null, "Original large-body assembly refused");
                report.addProperty("largeBodyBlocks", blocks.size());
                report.addProperty("parentId", parent.getUniqueId().toString());
                phase = 1; elapsed = 0;
            } else if (phase == 1 && elapsed >= 3) {
                for (var actor : parent.getPlot().getBlockEntityActors())
                    if (actor instanceof SwivelBearingBlockEntity found) bearing = found;
                check(bearing != null, "Original bearing actor absent from assembled parent");
                bearing.assemble();
                childId = bearing.getSubLevelID();
                check(childId != null && bearing.isAssembled(), "Original bearing assembly refused");
                child = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(childId);
                check(child != null, "Original bearing child is not loaded");
                report.addProperty("childId", childId.toString());
                report.addProperty("bearingClass", bearing.getClass().getName());
                phase = 2; elapsed = 0;
            } else if (phase == 2 && elapsed >= 6) {
                var joined = observe(true);
                report.add("joined", joined);
                write("radars-joined.json", joined);
                positionCamera();
                renderStage = "joined";
                phase = 3;
            } else if (phase == 3 && Files.isRegularFile(root.resolve("radars-remove-child"))) {
                SubLevelContainer.getContainer(level).removeSubLevel(child, SubLevelRemovalReason.REMOVED);
                phase = 4; elapsed = 0;
            } else if (phase == 4 && elapsed >= 6) {
                var removed = observe(false);
                report.add("removed", removed);
                write("radars-removed.json", removed);
                positionCamera();
                renderStage = "removed";
                phase = 5;
            } else if (phase == 5 && Files.isRegularFile(root.resolve("radars-finish"))) finish(null);
        } catch (Throwable failure) { finish(failure); }
    }

    private JsonObject observe(boolean joined) throws Exception {
        var parentId = parent.getUniqueId();
        var registry = type("SableAssemblyRegistry").getMethod("get", ServerLevel.class).invoke(null, level);
        var ids = (Collection<?>) registry.getClass().getMethod("connectedIds", ServerLevel.class, UUID.class)
                .invoke(registry, level, parentId);
        var members = (List<?>) registry.getClass().getMethod("loadedMembers", ServerLevel.class, UUID.class)
                .invoke(registry, level, parentId);
        var rwr = (List<?>) type("SableRwrReceiverAccess").getMethod("resolveReceiverChain", ServerLevel.class, BlockPos.class)
                .invoke(null, level, bearing.getBlockPos());
        var rwrIds = new ArrayList<String>();
        for (var target : rwr) rwrIds.add(target.getClass().getMethod("shipId").invoke(target).toString());
        var silhouettes = (List<?>) type("SableSilhouetteServerCache").getMethod("getConnectedSilhouettes", ServerLevel.class, UUID.class)
                .invoke(null, level, parentId);
        var silhouetteIds = new ArrayList<String>();
        for (var member : silhouettes) silhouetteIds.add(member.getClass().getMethod("sublevelId").invoke(member).toString());
        var bounds = (AABB) type("SableChaffAccess").getMethod("getShipBounds", ServerLevel.class, UUID.class)
                .invoke(null, level, parentId);
        var childLoaded = (boolean) type("SableChaffAccess").getMethod("isShipLoaded", ServerLevel.class, UUID.class)
                .invoke(null, level, childId);
        var result = new JsonObject();
        result.addProperty("gameTime", level.getGameTime());
        result.addProperty("connectedIds", ids.toString());
        result.addProperty("loadedMembers", members.size());
        result.addProperty("rwrIds", rwrIds.toString());
        result.addProperty("silhouetteIds", silhouetteIds.toString());
        result.addProperty("chaffChildLoaded", childLoaded);
        result.addProperty("bounds", String.valueOf(bounds));
        report.add(joined ? "joiningFacts" : "removalFacts", result);
        check(ids.contains(parentId) && ids.contains(childId) == joined && members.size() == (joined ? 2 : 1),
                "Radars connected/loaded members differ: " + result);
        check(rwrIds.contains(parentId.toString()) && rwrIds.contains(childId.toString()) == joined,
                "Radars RWR chain differs: " + result);
        check(silhouetteIds.contains(parentId.toString()) && silhouetteIds.contains(childId.toString()) == joined,
                "Radars drawable silhouettes differ: " + result);
        check(childLoaded == joined && bounds != null && Double.isFinite(bounds.getSize())
                && Math.max(bounds.getXsize(), bounds.getZsize()) >= 31, "Radars large-body chaff bounds differ: " + result);
        result.addProperty("passed", true);
        return result;
    }

    private void positionCamera() {
        var bounds = parent.boundingBox();
        var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        player.setGameMode(GameType.CREATIVE);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo((bounds.minX() + bounds.maxX()) / 2, bounds.maxY() + 17, bounds.minZ() - 27);
        level.setDayTime(6000);
    }

    private void render() {
        try {
            var stage = renderStage;
            if (stage.isEmpty() || mc.player == null || mc.level == null || mc.getOverlay() != null) return;
            if (!stage.equals(previousStage)) {
                previousStage = stage; frames = 0;
                mc.setScreen(null);
                mc.player.setYRot(0); mc.player.setXRot(25);
            }
            if (++frames == 30) {
                var state = new JsonObject();
                state.addProperty("stage", stage); state.addProperty("worldFrames", frames);
                state.addProperty("camera", mc.gameRenderer.getMainCamera().getPosition().toString());
                state.addProperty("renderer", mc.levelRenderer.getClass().getName());
                write("radars-render-" + stage + ".json", state);
            }
        } catch (Throwable failure) {
            renderStage = "";
            mc.getSingleplayerServer().execute(() -> finish(failure));
        }
    }

    private void finish(Throwable failure) {
        NeoForge.EVENT_BUS.unregister(ticker);
        NeoForge.EVENT_BUS.unregister(renderer);
        renderStage = "";
        try {
            var container = SubLevelContainer.getContainer(level);
            if (child != null && container.getAllSubLevels().contains(child)) container.removeSubLevel(child, SubLevelRemovalReason.REMOVED);
            if (parent != null && container.getAllSubLevels().contains(parent)) container.removeSubLevel(parent, SubLevelRemovalReason.REMOVED);
            for (var chunk : tickets) level.setChunkForced(chunk.x, chunk.z, false);
            report.addProperty("fixtureTicketsReleased", tickets.stream().noneMatch(p -> level.getForcedChunks().contains(p.toLong())));
            report.addProperty("passed", failure == null);
            report.addProperty("serverTicks", ticks);
            if (failure != null) { report.addProperty("error", failure.toString()); failure.printStackTrace(); }
            write("radars-assembly-proof.json", report);
        } catch (Exception e) { throw new IllegalStateException("Cannot retain Radars fixture result", e); }
    }

    private static Class<?> type(String name) throws ClassNotFoundException { return Class.forName("com.happysg.radar.compat.sable." + name); }
    private void write(String name, JsonObject value) throws java.io.IOException { Files.writeString(root.resolve(name), value.toString()); }
    private static void check(boolean ok, String reason) { if (!ok) throw new IllegalStateException(reason); }
}
