package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Real native client packets and server history on an exact empty owned station. */
public final class ConstructionEffortlessProbe {
    public static final java.util.concurrent.atomic.AtomicLong handled = new java.util.concurrent.atomic.AtomicLong();
    public static volatile java.util.UUID handledActor;
    private static final BlockPos TARGET = new BlockPos(6, 83, 0);
    private static final BlockPos PAD = new BlockPos(6, 82, 2);
    private static final Component NAME = Component.literal("construction-paid-chest");
    private static boolean ownedOffset;
    private ConstructionEffortlessProbe() {}

    public static void handled(java.util.UUID actor) { handledActor = actor; handled.incrementAndGet(); }

    static void setup(Minecraft mc, String id) throws Exception {
        var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        server.submit(() -> {
            var level = server.overworld(); var player = server.getPlayerList().getPlayer(uuid);
            for (var pos : List.of(TARGET, TARGET.below(), PAD)) {
                if (!level.getBlockState(pos).isAir() || !cellEmpty(level, pos))
                    throw new IllegalStateException("Effortless station is not empty at " + pos);
            }
            level.setBlockAndUpdate(TARGET.below(), Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(PAD, Blocks.SMOOTH_STONE.defaultBlockState());
            var stack = new ItemStack(id.equals("effortless_named_cycle") ? Items.CHEST : Items.OAK_SLAB, 7);
            if (id.equals("effortless_named_cycle")) stack.set(DataComponents.CUSTOM_NAME, NAME);
            player.setGameMode(GameType.SURVIVAL); player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.teleportTo(level, 6.5, 83, 2.5, java.util.Set.of(), 180, 10);
            player.inventoryMenu.sendAllDataToRemote();
            clearHistory(uuid); return true;
        }).get(5, TimeUnit.SECONDS);
    }

    static void place() throws Exception {
        var mode = Class.forName("neoforge.nl.requios.effortlessbuilding.buildmode.BuildModeEnum");
        var option = Class.forName("neoforge.nl.requios.effortlessbuilding.buildmode.ModeOptions$ActionEnum");
        var replace = Class.forName("neoforge.nl.requios.effortlessbuilding.buildmode.BuildSettings$ReplaceMode");
        var packet = Class.forName("neoforge.nl.requios.effortlessbuilding.network.PlaceBuildModePacket");
        var value = packet.getConstructor(mode, BlockPos.class, BlockPos.class, BlockPos.class, Direction.class, Vec3.class,
                option, option, option, option, replace, boolean.class).newInstance(mode.getField("LINE").get(null),
                TARGET, TARGET, TARGET, Direction.UP, Vec3.atCenterOf(TARGET), option.getField("FULL").get(null),
                option.getField("CUBE_FULL").get(null), option.getField("SHORT_EDGE").get(null),
                option.getField("CIRCLE_START_CORNER").get(null), replace.getField("ONLY_AIR").get(null), true);
        send(packet, value);
    }

    static void history(boolean redo) throws Exception {
        var type = Class.forName("neoforge.nl.requios.effortlessbuilding.network." + (redo ? "RedoPacket" : "UndoPacket"));
        send(type, type.getConstructor().newInstance());
    }

    static void denyBuild(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        server.submit(() -> { server.getPlayerList().getPlayer(uuid).setGameMode(GameType.ADVENTURE); return true; }).get(5, TimeUnit.SECONDS);
    }

    static void offset(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            if (!server.overworld().getBlockState(TARGET).is(Blocks.OAK_SLAB) || !cellEmpty(server.overworld(), TARGET))
                throw new IllegalStateException("Expected the exact fresh native slab before offset fixture");
            dev.tazer.offgrid.world.Offsets.set(server.overworld(), TARGET, new Vec3(.25, 0, 0)); return true;
        }).get(5, TimeUnit.SECONDS);
        ownedOffset = true;
    }

    static void changedTarget(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            if (!server.overworld().getBlockState(TARGET).is(Blocks.OAK_SLAB) || !cellEmpty(server.overworld(), TARGET))
                throw new IllegalStateException("Expected exact owned slab before changed-target control");
            server.overworld().setBlockAndUpdate(TARGET, Blocks.CHEST.defaultBlockState()); return true;
        }).get(5, TimeUnit.SECONDS);
    }

    private static void send(Class<?> type, Object value) throws Exception {
        Class.forName("neoforge.nl.requios.effortlessbuilding.network.PacketHandler").getMethod("sendToServer", type).invoke(null, value);
    }

    static JsonObject state(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        var result = server.submit(() -> {
            var level = server.overworld(); var player = server.getPlayerList().getPlayer(uuid);
            var value = new JsonObject(); var stacks = new JsonArray(); int count = 0, named = 0;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                var stack = player.getInventory().getItem(slot);
                if (stack.isEmpty()) continue;
                if (!stack.is(Items.OAK_SLAB) && !stack.is(Items.CHEST)) throw new IllegalStateException("Unexpected owned inventory stack");
                count += stack.getCount(); if (NAME.equals(stack.get(DataComponents.CUSTOM_NAME))) named += stack.getCount();
                String witness = stack.save(level.registryAccess()).toString();
                if (witness.length() > 4096) throw new IllegalStateException("Effortless component witness exceeds bound");
                stacks.add(witness);
            }
            value.addProperty("block", BuiltInRegistries.BLOCK.getKey(level.getBlockState(TARGET).getBlock()).toString());
            value.addProperty("inventoryCount", count); value.addProperty("namedCount", named); value.add("stacks", stacks);
            value.addProperty("serverGameMode", player.gameMode.getGameModeForPlayer().getName());
            var entity = level.getBlockEntity(TARGET);
            value.addProperty("blockEntity", entity == null ? "none" : entity.getClass().getName());
            value.addProperty("chestNamed", entity instanceof net.minecraft.world.Nameable nameable && NAME.equals(nameable.getCustomName()));
            value.addProperty("offgridCellEmpty", cellEmpty(level, TARGET));
            value.addProperty("offgridOffset", offsetWitness(level));
            value.add("history", HistoryReader.snapshot(uuid));
            value.addProperty("handled", handled.get());
            value.addProperty("handledActorMatches", uuid.equals(handledActor));
            return value;
        }).get(5, TimeUnit.SECONDS);
        int count = 0; for (int slot = 0; slot < mc.player.getInventory().getContainerSize(); slot++) count += mc.player.getInventory().getItem(slot).getCount();
        result.addProperty("clientInventoryCount", count);
        result.addProperty("clientGameMode", mc.gameMode.getPlayerMode().getName());
        result.addProperty("clientBlock", BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(TARGET).getBlock()).toString());
        result.addProperty("clientOffgridOffset", offsetWitness(mc.level));
        return result;
    }

    static void reset(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        server.submit(() -> {
            var level = server.overworld(); var state = level.getBlockState(TARGET);
            if (!state.is(Blocks.OAK_SLAB) && !state.is(Blocks.CHEST) && !state.isAir())
                throw new IllegalStateException("Unknown Effortless station state; refusing reset");
            var entity = level.getBlockEntity(TARGET);
            if (entity instanceof net.minecraft.world.Container inventory && !inventory.isEmpty())
                throw new IllegalStateException("Unexpected furniture contents; refusing reset");
            if (!cellEmpty(level, TARGET)) {
                var cell = dev.tazer.offgrid.world.Cells.get(level, TARGET);
                if (!ownedOffset || !state.is(Blocks.OAK_SLAB) || !cell.overlays().isEmpty() || !cell.offset().equals(new Vec3(.25, 0, 0)))
                    throw new IllegalStateException("Unexpected Offgrid data; refusing reset");
                dev.tazer.offgrid.world.Offsets.set(level, TARGET, Vec3.ZERO);
                if (!cellEmpty(level, TARGET)) throw new IllegalStateException("Owned offset reset did not settle");
            }
            level.removeBlock(TARGET, false);
            for (var pos : List.of(TARGET.below(), PAD)) {
                if (!level.getBlockState(pos).is(Blocks.SMOOTH_STONE)) throw new IllegalStateException("Unknown support at " + pos);
                level.removeBlock(pos, false);
            }
            clearHistory(uuid); return true;
        }).get(5, TimeUnit.SECONDS);
        ownedOffset = false;
    }

    private static void clearHistory(java.util.UUID uuid) {
        try { Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.UndoManager").getMethod("clearPlayer", java.util.UUID.class).invoke(null, uuid); }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
    }

    private static boolean cellEmpty(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
        return cell == null || cell.isEmpty();
    }

    private static String offsetWitness(net.minecraft.world.level.BlockGetter level) {
        var offset = dev.tazer.offgrid.world.Offsets.at(level, TARGET);
        return offset == null ? "none" : offset.toString();
    }

    static JsonObject recoverSetup(Minecraft mc) throws Exception {
        var server = mc.getSingleplayerServer(); var uuid = mc.player.getUUID();
        var observed = server.submit(() -> {
            var level = server.overworld(); var player = server.getPlayerList().getPlayer(uuid);
            var held = player.getMainHandItem();
            int count = 0; for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) count += player.getInventory().getItem(slot).getCount();
            if (count != 7 || !held.is(Items.OAK_SLAB) || held.getCount() != 7 || !held.getComponentsPatch().isEmpty()
                    || player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                    || player.isUsingItem() || player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL
                    || !level.getBlockState(TARGET).isAir()
                    || !level.getBlockState(TARGET.below()).is(Blocks.SMOOTH_STONE) || !level.getBlockState(PAD).is(Blocks.SMOOTH_STONE)
                    || !cellEmpty(level, TARGET) || !cellEmpty(level, TARGET.below()) || !cellEmpty(level, PAD)
                    || !level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(TARGET).inflate(2)).isEmpty())
                throw new IllegalStateException("Interrupted Effortless setup differs from exact pre-action fixture; refusing recovery");
            var history = HistoryReader.snapshot(uuid);
            if (history.get("undoStacksSize").getAsInt() != 0 || history.get("redoStacksSize").getAsInt() != 0)
                throw new IllegalStateException("Unexpected history during pre-action fixture recovery");
            var result = new JsonObject(); result.addProperty("kind", "exact-interrupted-pre-action-effortless-setup");
            result.addProperty("heldCount", count); result.add("history", history); return result;
        }).get(5, TimeUnit.SECONDS);
        reset(mc); return observed;
    }

    /** Read-only exact 4.2 observer; no production accessors or history fabrication. */
    private static final class HistoryReader {
        private static final java.lang.reflect.Field UNDO = field("undoStacks"), REDO = field("redoStacks");
        private static java.lang.reflect.Field field(String name) {
            try {
                var field = Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.UndoManager").getDeclaredField(name);
                field.setAccessible(true); return field;
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
        static JsonObject snapshot(java.util.UUID actor) {
            try {
                var result = new JsonObject();
                for (var field : List.of(UNDO, REDO)) {
                    var stacks = (java.util.Map<?, ?>) field.get(null);
                    var stack = (java.util.Deque<?>) stacks.get(actor);
                    result.addProperty(field.getName() + "Size", stack == null ? 0 : stack.size());
                    result.addProperty(field.getName() + "Head", stack == null || stack.isEmpty() ? 0 : System.identityHashCode(stack.peek()));
                }
                return result;
            } catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
        }
    }
}
