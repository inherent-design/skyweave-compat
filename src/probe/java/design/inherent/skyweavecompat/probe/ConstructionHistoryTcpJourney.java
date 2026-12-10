package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Six original wire operations in one retained native history; no fabricated history entries. */
final class ConstructionHistoryTcpJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0), PAD = new BlockPos(6, 82, 2), FAR = new BlockPos(0, 82, 2);
    static final List<String> MODES = List.of("place", "undo", "redo", "deny-undo", "undo", "deny-redo");
    private final ServerPlayer actor;
    private JsonObject last;
    private net.minecraft.world.level.block.state.BlockState placedState;
    private final JsonObject fixtureContext = new JsonObject();
    private java.util.concurrent.atomic.AtomicBoolean backgroundGenerating;

    ConstructionHistoryTcpJourney(ServerPlayer actor, boolean isolateFlatAutoQuests) {
        this.actor = actor;
        require(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.EFFORTLESS_HISTORY_CUSTODY), "Effortless history guard must be active");
        if (isolateFlatAutoQuests) {
            var generator = actor.serverLevel().getChunkSource().getGenerator();
            require(generator.getClass().getName().equals("net.minecraft.world.level.levelgen.FlatLevelSource")
                    && !design.inherent.skyweavecompat.placement.DeliveryChunks.applies(actor.serverLevel()), "Quest isolation requires this exact foreign flat review world; observed " + generator.getClass().getName());
            try {
                var cfg = Class.forName("com.ladderstar.adq.ADQConfig");
                int limit = ((net.neoforged.neoforge.common.ModConfigSpec.IntValue) cfg.getField("MAX_ACTIVE_QUESTS").get(null)).get();
                require(limit == 0, "Native ADQ task-only quest limit must be zero");
                var field = Class.forName("com.ladderstar.adq.QuestGenerator").getDeclaredField("isGenerating"); field.setAccessible(true);
                backgroundGenerating = (java.util.concurrent.atomic.AtomicBoolean) field.get(null);
                require(!backgroundGenerating.get(), "Unexpected native ADQ generation is already active");
                fixtureContext.addProperty("nativeGeneratorClass", generator.getClass().getName());
                fixtureContext.addProperty("ownedDeliveryGenerator", false); fixtureContext.addProperty("nativeAdqMaxActiveQuests", limit);
                fixtureContext.addProperty("taskOnlyControl", true);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException("Native ADQ fixture control contract changed", e); }
        }
    }

    void prepare(int ordinal) {
        var level = actor.serverLevel();
        if (ordinal == 0) {
            require(actor.getInventory().isEmpty() && actor.containerMenu.getCarried().isEmpty(), "Unknown history actor custody");
            for (var p : List.of(AT, AT.below(), PAD, FAR)) require(level.getBlockState(p).isAir() && level.getBlockEntity(p) == null && cellsEmpty(p), "Occupied history station: " + p);
            require(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(3)).isEmpty(), "Foreign history station drops");
            require(history().get("undoStacksSize").getAsInt() == 0 && history().get("redoStacksSize").getAsInt() == 0, "Unexpected native history before setup");
            for (var p : List.of(AT.below(), PAD, FAR)) level.setBlockAndUpdate(p, Blocks.SMOOTH_STONE.defaultBlockState());
            actor.connection.teleport(6.5, 83, 2.5, 180, 10);
            actor.getInventory().selected = 0; actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_SLAB, 7));
            actor.connection.send(new ClientboundSetCarriedItemPacket(0));
        } else require(state().equals(last), "Native history journey changed between acknowledged operations");
        actor.setGameMode(MODES.get(ordinal).startsWith("deny-") ? GameType.ADVENTURE : GameType.SURVIVAL);
        actor.inventoryMenu.sendAllDataToRemote();
    }

    void verify(int ordinal, JsonObject before) {
        boolean placed = ordinal == 0 || ordinal == 2 || ordinal == 3;
        var expected = new ItemStack(Items.OAK_SLAB, placed ? 6 : 7);
        require(ItemStack.matches(actor.getMainHandItem(), expected), "Effortless held material/count/components differ");
        requireInventory(placed ? 6 : 7);
        var level = actor.serverLevel();
        require(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(3)).isEmpty(), "Unexpected history item drops; preserving them");
        if (backgroundGenerating != null) require(!backgroundGenerating.get(), "Native ADQ work escaped the task-only generation control");
        require(level.getBlockState(AT).is(placed ? Blocks.OAK_SLAB : Blocks.AIR) && level.getBlockEntity(AT) == null && cellsEmpty(AT), "Unexpected history target or Offgrid state");
        if (ordinal == 0) placedState = level.getBlockState(AT);
        else if (placed) require(level.getBlockState(AT).equals(placedState), "Native redo changed slab properties");
        var now = state();
        if (MODES.get(ordinal).startsWith("deny-")) require(now.equals(before), "Denied history operation mutated material, blocks, or history");
        else {
            var h = now.getAsJsonObject("history");
            require(h.get("undoStacksSize").getAsInt() == (placed ? 1 : 0) && h.get("redoStacksSize").getAsInt() == (placed ? 0 : 1), "Native history stack movement differs");
        }
        last = now;
    }

    JsonObject state() {
        var v = new JsonObject(); var level = actor.serverLevel(); var held = actor.getMainHandItem();
        v.addProperty("block", BuiltInRegistries.BLOCK.getKey(level.getBlockState(AT).getBlock()).toString());
        v.addProperty("nativeState", level.getBlockState(AT).toString());
        v.addProperty("tool", BuiltInRegistries.ITEM.getKey(held.getItem()).toString()); v.addProperty("damage", held.getDamageValue());
        v.addProperty("heldStack", held.isEmpty() ? "empty" : held.save(actor.registryAccess()).toString());
        v.addProperty("actor", actor.getUUID().toString()); v.addProperty("gameMode", actor.gameMode.getGameModeForPlayer().getName());
        v.addProperty("health", actor.getHealth()); v.addProperty("targetLoaded", level.hasChunkAt(AT)); v.add("history", history());
        var inventory = new JsonArray();
        for (int i = 0; i < actor.getInventory().getContainerSize(); i++) {
            var stack = actor.getInventory().getItem(i); if (stack.isEmpty()) continue;
            var row = new JsonObject(); row.addProperty("slot", i); row.addProperty("nativeStack", stack.save(actor.registryAccess()).toString()); inventory.add(row);
        }
        v.add("fullInventory", inventory);
        var drops = new JsonArray();
        for (var entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(3))) {
            var row = new JsonObject(); row.addProperty("uuid", entity.getUUID().toString()); row.addProperty("nativeStack", entity.getItem().isEmpty() ? "empty" : entity.getItem().save(actor.registryAccess()).toString()); drops.add(row);
        }
        v.add("nearbyItemEntities", drops); v.add("fixtureContext", fixtureContext.deepCopy());
        if (backgroundGenerating != null) v.addProperty("nativeAdqGenerating", backgroundGenerating.get());
        return v;
    }

    void boundary(boolean finalOperation) {
        require(state().equals(last), "History changed after client acknowledgement");
        if (!finalOperation) return;
        require(actor.serverLevel().getBlockState(AT).isAir() && ItemStack.matches(actor.getMainHandItem(), new ItemStack(Items.OAK_SLAB, 7)), "History materials not fully recovered");
        requireInventory(7);
        require(actor.serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(3)).isEmpty(), "Unknown history drops before retirement");
        try { Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.UndoManager").getMethod("clearPlayer", UUID.class).invoke(null, actor.getUUID()); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        require(history().get("undoStacksSize").getAsInt() == 0 && history().get("redoStacksSize").getAsInt() == 0, "Owned history teardown did not settle");
        for (var p : List.of(AT.below(), PAD, FAR)) {
            require(actor.serverLevel().getBlockState(p).is(Blocks.SMOOTH_STONE) && actor.serverLevel().getBlockEntity(p) == null && cellsEmpty(p), "History support changed");
            actor.serverLevel().removeBlock(p, false);
        }
        actor.getInventory().clearContent(); actor.setGameMode(GameType.SURVIVAL); actor.connection.teleport(.5, 82, 2.5, 0, 0); actor.inventoryMenu.sendAllDataToRemote();
    }

    private JsonObject history() {
        try {
            var v = new JsonObject(); var owner = Class.forName("neoforge.nl.requios.effortlessbuilding.utilities.UndoManager");
            for (String name : List.of("undoStacks", "redoStacks")) {
                var field = owner.getDeclaredField(name); field.setAccessible(true);
                var deque = (java.util.Deque<?>) ((Map<?, ?>) field.get(null)).get(actor.getUUID());
                v.addProperty(name + "Size", deque == null ? 0 : deque.size());
                v.addProperty(name + "Head", deque == null || deque.isEmpty() ? 0 : System.identityHashCode(deque.peek()));
            }
            return v;
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private void requireInventory(int count) {
        require(actor.containerMenu == actor.inventoryMenu && actor.containerMenu.getCarried().isEmpty() && actor.getInventory().selected == 0, "Unknown history menu, cursor, or selected slot");
        for (int i = 0; i < actor.getInventory().getContainerSize(); i++)
            require(ItemStack.matches(actor.getInventory().getItem(i), i == 0 ? new ItemStack(Items.OAK_SLAB, count) : ItemStack.EMPTY), "Unknown history inventory/armor/offhand custody at slot " + i);
    }
    private boolean cellsEmpty(BlockPos p) { var c = dev.tazer.offgrid.world.Cells.get(actor.serverLevel(), p); return c == null || c.isEmpty(); }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
