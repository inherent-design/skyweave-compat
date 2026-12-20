package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Original EB server handler and AP resolver; arranged native actor, not TCP or a client preview. */
final class BatchPlacementProbe {
    private MinecraftServer pending;
    private final List<BlockPos> owned = new ArrayList<>();

    BatchPlacementProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending == null) return;
            var server = pending; pending = null; run(server);
        });
    }

    private void run(MinecraftServer server) {
        var report = new JsonObject(); var rows = new JsonArray(); ServerPlayer actor = null;
        boolean repaired = System.getProperty("neighbors.probe.placementContext").equals("repaired");
        try {
            check(OptionalIntegrations.enabled(Feature.EFFORTLESS_PLACEMENT_CONTEXT) == repaired, "Unexpected placement adaptation selection");
            actor = ProbePlayers.stationary(server, "BatchPlacement", new BlockPos(8, 80, 12));
            actor.setGameMode(GameType.SURVIVAL);
            batch(server, actor, rows, new BlockPos(8, 80, 8), new BlockPos(2, 0, 2), "FLOOR", Direction.UP, repaired, false);
            batch(server, actor, rows, new BlockPos(-10, 80, -10), new BlockPos(2, 0, 2), "FLOOR", Direction.UP, repaired, false);
            batch(server, actor, rows, new BlockPos(8, 80, 8), new BlockPos(2, 0, 2), "FLOOR", Direction.DOWN, repaired, false);
            if (repaired) {
                batch(server, actor, rows, new BlockPos(8, 80, 8), new BlockPos(0, 2, 2), "WALL", Direction.EAST, true, false);
                batch(server, actor, rows, new BlockPos(-10, 80, -10), new BlockPos(2, 2, 2), "CUBE", Direction.UP, true, false);
                batch(server, actor, rows, new BlockPos(8, 80, 8), new BlockPos(2, 0, 2), "FLOOR", Direction.UP, true, true);
            }
            report.addProperty("passed", true);
        } catch (Throwable failure) {
            failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString());
        } finally {
            report.add("cases", rows); report.addProperty("repaired", repaired);
            report.addProperty("scope", "Original dedicated-server EB handler and native AP placement/state resolution with arranged Survival actor; not remote TCP, client preview, or owner visual acceptance");
            for (var pos : owned) server.overworld().removeBlock(pos, false);
            if (actor != null) {
                actor.getInventory().clearContent(); server.getPlayerList().remove(actor);
                ((io.netty.channel.embedded.EmbeddedChannel) actor.connection.getConnection().channel()).finishAndReleaseAll();
            }
            try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("placement-context-proof.json"), report.toString()); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
            server.halt(false);
        }
    }

    private void batch(MinecraftServer server, ServerPlayer actor, JsonArray rows, BlockPos first,
            BlockPos extent, String buildMode, Direction face, boolean repaired, boolean randomized) throws Exception {
        var level = server.overworld(); var targets = new ArrayList<BlockPos>();
        for (int x = 0; x <= extent.getX(); x++) for (int y = 0; y <= extent.getY(); y++) for (int z = 0; z <= extent.getZ(); z++) {
            var pos = first.offset(x, y, z);
            check(level.getBlockState(pos).isAir(), "Occupied batch station");
            targets.add(pos); owned.add(pos);
        }
        actor.teleportTo(first.getX() + 1.5, first.getY(), first.getZ() + 3.5);
        actor.getInventory().clearContent(); actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_SLAB, 64));
        actor.getInventory().setItem(2, new ItemStack(Items.IRON_PICKAXE));
        if (randomized) {
            var tool = BuiltInRegistries.ITEM.stream().filter(item -> item.getClass().getName().equals(
                    "neoforge.nl.requios.effortlessbuilding.item.RandomizerToolItem")).findFirst().orElseThrow();
            var stack = new ItemStack(tool);
            Class.forName("neoforge.nl.requios.effortlessbuilding.item.RandomizerToolData")
                    .getMethod("setConfiguration", ItemStack.class, List.class, List.class)
                    .invoke(null, stack, List.of(Items.OAK_SLAB), List.of(1));
            actor.setItemInHand(InteractionHand.MAIN_HAND, stack);
            actor.getInventory().setItem(1, new ItemStack(Items.OAK_SLAB, 64));
        }
        Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.UndoManager").getMethod("clearPlayer", java.util.UUID.class).invoke(null, actor.getUUID());
        var mode = Class.forName("neoforge.nl.requios.effortlessbuilding.buildmode.BuildModeEnum");
        var option = Class.forName("neoforge.nl.requios.effortlessbuilding.buildmode.ModeOptions$ActionEnum");
        var replace = Class.forName("neoforge.nl.requios.effortlessbuilding.buildmode.BuildSettings$ReplaceMode");
        var packet = Class.forName("neoforge.nl.requios.effortlessbuilding.network.PlaceBuildModePacket");
        var localHit = face == Direction.UP ? new Vec3(.5, 0, .5)
                : face == Direction.DOWN ? new Vec3(.5, 1, .5) : new Vec3(0, .5, .5);
        var hit = Vec3.atLowerCornerOf(first).add(localHit);
        var last = first.offset(extent);
        var value = packet.getConstructor(mode, BlockPos.class, BlockPos.class, BlockPos.class, Direction.class, Vec3.class,
                option, option, option, option, replace, boolean.class).newInstance(mode.getField(buildMode).get(null), first, last, last,
                        face, hit, option.getField("FULL").get(null), option.getField("CUBE_FULL").get(null),
                        option.getField("SHORT_EDGE").get(null), option.getField("CIRCLE_START_CORNER").get(null),
                        replace.getField("ONLY_AIR").get(null), true);
        Class.forName("neoforge.nl.requios.effortlessbuilding.network.PacketHandler").getMethod("handlePlaceBuildMode", packet, ServerPlayer.class).invoke(null, value, actor);
        boolean ap = OptionalIntegrations.loaded("additionalplacements");
        Class<?> slab = ap ? Class.forName("com.firemerald.additionalplacements.block.interfaces.ISlabBlock") : SlabBlock.class;
        var placing = ap ? slab.getMethod("additionalplacements$getPlacing", BlockState.class) : null;
        var states = new JsonArray(); int correct = 0;
        for (var pos : targets) {
            var state = level.getBlockState(pos); check(!state.isAir() && slab.isInstance(state.getBlock()), "Batch did not place the expected native slabs");
            Direction direction = ap ? (Direction) placing.invoke(state.getBlock(), state)
                    : state.getValue(SlabBlock.TYPE) == SlabType.TOP ? Direction.UP : Direction.DOWN;
            Direction expected = !ap && face.getAxis().isHorizontal() ? Direction.DOWN : face.getOpposite();
            if (direction == expected) correct++;
            var row = new JsonObject(); row.addProperty("position", pos.toShortString()); row.addProperty("state", state.toString()); row.addProperty("placing", direction.name()); states.add(row);
        }
        var paid = actor.getInventory().getItem(randomized ? 1 : 0);
        check(paid.is(Items.OAK_SLAB) && paid.getCount() == 64 - targets.size(), "Native Survival payment changed");
        check(actor.getInventory().getItem(2).getDamageValue() == 0, "Placement changed tool durability");
        check(repaired || !ap ? correct == targets.size() : correct < targets.size(), "Original/corrected orientation witness differs");
        var result = new JsonObject(); result.addProperty("first", first.toShortString()); result.addProperty("face", face.name());
        result.addProperty("mode", buildMode); result.addProperty("randomized", randomized); result.addProperty("apPresent", ap);
        result.addProperty("matchingIntent", correct); result.addProperty("paidSlabs", targets.size()); result.add("states", states); rows.add(result);
        if (repaired && !randomized) history(actor, targets, result);
        for (var pos : targets) { level.removeBlock(pos, false); }
        owned.clear(); actor.getInventory().clearContent();
    }

    private void history(ServerPlayer actor, List<BlockPos> targets, JsonObject result) throws Exception {
        var level = actor.serverLevel();
        var original = targets.stream().map(level::getBlockState).toList();
        var handler = Class.forName("neoforge.nl.requios.effortlessbuilding.network.PacketHandler");
        var owner = Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.UndoManager");
        var field = owner.getDeclaredField("undoStacks"); field.setAccessible(true);
        var stack = (java.util.Deque<?>) ((java.util.Map<?, ?>) field.get(null)).get(actor.getUUID());
        check(stack != null && stack.size() == 1, "Missing native placement history");
        var entry = stack.peek();
        actor.setGameMode(GameType.SPECTATOR);
        handler.getMethod("handleUndo", ServerPlayer.class).invoke(null, actor);
        check(stack.size() == 1 && stack.peek() == entry && targets.stream().map(level::getBlockState).toList().equals(original),
                "Denied undo changed native history or blocks");
        actor.setGameMode(GameType.CREATIVE);
        level.setBlockAndUpdate(targets.getFirst(), Blocks.CHEST.defaultBlockState());
        var chest = level.getBlockEntity(targets.getFirst());
        handler.getMethod("handleUndo", ServerPlayer.class).invoke(null, actor);
        check(stack.size() == 1 && stack.peek() == entry && level.getBlockEntity(targets.getFirst()) == chest,
                "Unsafe undo changed history or block-entity custody");
        level.removeBlock(targets.getFirst(), false); level.setBlockAndUpdate(targets.getFirst(), original.getFirst());
        actor.setGameMode(GameType.SURVIVAL);
        handler.getMethod("handleUndo", ServerPlayer.class).invoke(null, actor);
        check(targets.stream().allMatch(pos -> level.getBlockState(pos).isAir()) && actor.getMainHandItem().getCount() == 64,
                "Native undo did not restore air and materials");
        handler.getMethod("handleRedo", ServerPlayer.class).invoke(null, actor);
        check(targets.stream().map(level::getBlockState).toList().equals(original)
                && actor.getMainHandItem().getCount() == 64 - targets.size(), "Native redo changed exact placement states or payment");
        result.addProperty("historyPermissionRefusal", true); result.addProperty("historyCustodyRefusal", true);
        result.addProperty("undoRedoStatesAndPayment", true);
    }

    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
