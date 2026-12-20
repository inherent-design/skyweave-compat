package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import neoforge.nl.requios.effortlessbuilding.buildmode.BuildModeEnum;
import neoforge.nl.requios.effortlessbuilding.buildmode.BuildSettings.ReplaceMode;
import neoforge.nl.requios.effortlessbuilding.buildmode.ModeOptions.ActionEnum;
import neoforge.nl.requios.effortlessbuilding.buildpipeline.BuildPipelineClient;
import neoforge.nl.requios.effortlessbuilding.network.PacketHandler;
import neoforge.nl.requios.effortlessbuilding.network.PlaceBuildModePacket;
import neoforge.nl.requios.effortlessbuilding.render.BlockPreviewRenderer;

/** Native preview-state helper and original payload; no hardware input or optical preview claim. */
final class ClientBatchPlacementProbe {
    private record Case(String name, BlockPos first, BlockPos extent, Direction face,
                        Vec3 localHit, Item item, boolean occupied) {}
    private static final BlockPos AT = new BlockPos(8, 80, 8);
    private static final List<Case> CASES = List.of(
            new Case("bottom", AT, new BlockPos(2, 0, 2), Direction.UP, new Vec3(.5, 0, .5), Items.OAK_SLAB, false),
            new Case("top", AT, new BlockPos(2, 0, 2), Direction.DOWN, new Vec3(.5, 1, .5), Items.OAK_SLAB, false),
            new Case("negative", new BlockPos(-10, 80, -10), new BlockPos(2, 0, 2), Direction.UP, new Vec3(.5, 0, .5), Items.OAK_SLAB, false),
            new Case("vertical", AT, new BlockPos(0, 2, 2), Direction.EAST, new Vec3(0, .5, .5), Items.OAK_SLAB, false),
            new Case("volume", AT, new BlockPos(2, 2, 2), Direction.UP, new Vec3(.5, 0, .5), Items.OAK_SLAB, false),
            new Case("edge", AT, new BlockPos(2, 0, 2), Direction.UP, new Vec3(0, 0, .5), Items.OAK_SLAB, false),
            new Case("occupied", AT, new BlockPos(2, 0, 2), Direction.UP, new Vec3(.5, 0, .5), Items.OAK_SLAB, true),
            new Case("plain-block", AT, new BlockPos(2, 0, 2), Direction.UP, new Vec3(.5, 0, .5), Items.STONE, false));
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = mc.gameDirectory.toPath();
    private final JsonObject report = new JsonObject();
    private final JsonArray rows = new JsonArray();
    private final String session;
    private final List<BlockPos> targets = new ArrayList<>();
    private boolean opened, done;
    private int ticks, phase, index, entered;
    private BlockState preview;

    ClientBatchPlacementProbe() {
        try {
            var marker = JsonParser.parseString(Files.readString(root.resolve("batch-placement-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("construction40"), "Wrong fixture owner");
            check(!Files.exists(root.resolve("saves/batch-placement-owned")), "Fresh owned world required");
            session = marker.get("session").getAsString();
        } catch (Exception e) { throw new IllegalStateException(e); }
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void authorized() throws Exception {
        var p = root.resolve("batch-placement-client-control.json");
        check(Files.isRegularFile(p) && Files.size(p) < 4096, "Missing bounded desktop control");
        var value = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
        long deadline = value.get("validUntilEpochMillis").getAsLong(), now = System.currentTimeMillis();
        check(!value.get("paused").getAsBoolean() && session.equals(value.get("session").getAsString())
                && deadline > now && deadline <= now + 95000, "Desktop ownership expired or changed");
    }

    private void tick(ClientTickEvent.Post event) {
        if (done) return;
        try {
            authorized(); check(++ticks <= 3600, "Bounded client fixture timeout");
            if (!opened && mc.getOverlay() == null && mc.screen instanceof TitleScreen) {
                opened = true;
                mc.createWorldOpenFlows().createFreshLevel("batch-placement-owned",
                        new LevelSettings("Batch placement control", GameType.SURVIVAL, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                        registry -> registry.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                return;
            }
            if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null || mc.getOverlay() != null) return;
            if (index == CASES.size()) { finish(null); return; }
            var c = CASES.get(index); var server = mc.getSingleplayerServer(); var actorId = mc.player.getUUID();
            if (phase == 0) {
                targets.clear();
                for (int x = 0; x <= c.extent.getX(); x++) for (int y = 0; y <= c.extent.getY(); y++) for (int z = 0; z <= c.extent.getZ(); z++)
                    targets.add(c.first.offset(x, y, z));
                server.submit(() -> {
                    var p = server.getPlayerList().getPlayer(actorId); var level = p.serverLevel();
                    for (var pos : targets) check(level.getBlockState(pos).isAir(), "Occupied owned station");
                    level.setBlockAndUpdate(c.first.relative(c.face.getOpposite()), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(c.first.offset(0, -1, 5), Blocks.STONE.defaultBlockState());
                    if (c.occupied) level.setBlockAndUpdate(targets.get(4), Blocks.STONE.defaultBlockState());
                    p.teleportTo(c.first.getX() + .5, c.first.getY(), c.first.getZ() + 5.5);
                    p.setGameMode(GameType.SURVIVAL); p.getInventory().clearContent();
                    p.getInventory().setItem(0, new ItemStack(c.item, 64)); p.getInventory().selected = 0;
                    p.inventoryMenu.sendAllDataToRemote();
                }).join();
                phase = 1; entered = ticks;
            } else if (phase == 1 && ticks - entered > 30 && mc.screen == null && mc.player.getMainHandItem().is(c.item)
                    && mc.player.getMainHandItem().getCount() == 64 && mc.level.hasChunkAt(c.first)
                    && mc.level.getBlockState(c.first.relative(c.face.getOpposite())).is(Blocks.STONE)) {
                var hit = Vec3.atLowerCornerOf(c.first).add(c.localHit);
                var firstClick = BuildPipelineClient.class.getDeclaredField("firstClickHit"); firstClick.setAccessible(true);
                firstClick.set(null, new BlockHitResult(hit, c.face, c.first.relative(c.face.getOpposite()), false));
                var helper = BlockPreviewRenderer.class.getDeclaredMethod("getPlacementState", BlockItem.class, Minecraft.class, ItemStack.class);
                helper.setAccessible(true); preview = (BlockState) helper.invoke(null, (BlockItem) c.item, mc, mc.player.getMainHandItem());
                firstClick.set(null, null);
                var mode = c.extent.getY() == 0 ? BuildModeEnum.FLOOR : c.extent.getX() == 0 ? BuildModeEnum.WALL : BuildModeEnum.CUBE;
                var last = c.first.offset(c.extent);
                PacketHandler.sendToServer(new PlaceBuildModePacket(mode, c.first, last, last, c.face, hit,
                        ActionEnum.FULL, ActionEnum.CUBE_FULL, ActionEnum.SHORT_EDGE, ActionEnum.CIRCLE_START_CORNER, ReplaceMode.ONLY_AIR, true));
                phase = 2; entered = ticks;
            } else if (phase == 2 && ticks - entered > 30) {
                int paid = targets.size() - (c.occupied ? 1 : 0);
                server.submit(() -> {
                    var actor = server.getPlayerList().getPlayer(actorId); var level = actor.serverLevel();
                    for (var pos : targets) check(level.getBlockState(pos).equals(c.occupied && pos.equals(targets.get(4))
                            ? Blocks.STONE.defaultBlockState() : preview), "Preview/server disagreement at " + pos + ": " + level.getBlockState(pos) + " versus " + preview);
                    check(actor.getMainHandItem().is(c.item) && actor.getMainHandItem().getCount() == 64 - paid, "Paid payload count changed");
                    for (var pos : targets) level.removeBlock(pos, false);
                    level.removeBlock(c.first.relative(c.face.getOpposite()), false); level.removeBlock(c.first.offset(0, -1, 5), false);
                }).join();
                var row = new JsonObject(); row.addProperty("name", c.name); row.addProperty("previewState", preview.toString());
                row.addProperty("paid", paid); row.addProperty("originalPayload", true); row.addProperty("matchingServerStates", true); rows.add(row);
                index++; phase = 0;
            }
        } catch (Throwable failure) { failure.printStackTrace(); finish(failure); }
    }

    private void finish(Throwable failure) {
        done = true; report.addProperty("passed", failure == null); report.add("cases", rows);
        report.addProperty("scope", "Arranged first-click/Survival setup, actual native preview-state helper and EB client payload through integrated networking; not hardware input, optical preview, remote TCP, or owner acceptance");
        if (failure != null) report.addProperty("error", failure.toString());
        try { ProbeStateFiles.write(root.resolve("batch-placement-client-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report)); }
        catch (Exception e) { throw new IllegalStateException(e); }
        mc.stop();
    }
    private static void check(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
