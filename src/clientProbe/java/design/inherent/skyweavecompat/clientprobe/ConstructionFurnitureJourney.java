package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Native client packets, storage serialization, and gameplay recovery in the owned station. */
public final class ConstructionFurnitureJourney {
    private static final java.util.List<JsonObject> ACTIONS = new java.util.ArrayList<>();
    public static synchronized void observedAction(Object context, net.minecraft.world.entity.player.Player player, Object action, boolean accepted) {
        if (!player.getUUID().toString().equals("11111111-2222-3333-4444-555555555557") || ACTIONS.size() >= 32) return;
        var v = new JsonObject(); v.addProperty("side", player.level().isClientSide ? "client" : "server");
        v.addProperty("gameTime", player.level().getGameTime()); v.addProperty("action", action.toString()); v.addProperty("accepted", accepted);
        v.addProperty("inventory0", player.getInventory().getItem(0).toString());
        v.addProperty("inventoryCursor", player.inventoryMenu.getCarried().toString()); v.addProperty("currentMenuCursor", player.containerMenu.getCarried().toString());
        v.addProperty("currentMenu", player.containerMenu.getClass().getName()); ACTIONS.add(v);
    }
    private static synchronized JsonArray actionSnapshot() { var result = new JsonArray(); ACTIONS.forEach(x -> result.add(x.deepCopy())); return result; }
    private static final BlockPos AT = new BlockPos(6, 83, 0), PAD = new BlockPos(6, 82, 2);
    private static final String ROOT = "com.pockyl.diegesis.";
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final ItemStack cabinet, specimen;
    private final JsonArray milestones = new JsonArray();
    private final JsonObject baselineParticles;
    private List<ItemEntity> drops = List.of();
    private int phase, lastSlot, nativeSlots;
    private boolean captured;
    private final boolean reviewDoor;

    ConstructionFurnitureJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, boolean reviewDoor) throws Exception {
        this.reviewDoor = reviewDoor;
        this.mc = mc; this.access = access; access.check();
        synchronized (ConstructionFurnitureJourney.class) { ACTIONS.clear(); }
        cabinet = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("refurbished_furniture:oak_storage_cabinet")));
        specimen = new ItemStack(Items.DIAMOND, 5);
        specimen.set(DataComponents.CUSTOM_NAME, Component.literal("construction-cabinet-custody"));
        baselineParticles = ConstructionParticles.snapshot(mc, AT);
        if (!ConstructionParticles.settled(baselineParticles) || cabinet.isEmpty()) throw new IllegalStateException("Furniture station baseline unavailable");
        onServer(() -> {
            var level = actor().serverLevel();
            for (var pos : List.of(AT, AT.below(), PAD))
                if (!level.getBlockState(pos).isAir() || !emptyCell(pos) || level.getBlockEntity(pos) != null)
                    throw new IllegalStateException("Furniture station is occupied");
            if (!actor().getInventory().isEmpty() || !actor().containerMenu.getCarried().isEmpty()
                    || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty())
                throw new IllegalStateException("Unexpected furniture custody baseline");
            level.setBlockAndUpdate(AT.below(), Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(PAD, Blocks.SMOOTH_STONE.defaultBlockState());
            actor().teleportTo(level, 6.5, 83, 2.5, java.util.Set.of(), 180, 20);
            actor().setItemInHand(InteractionHand.MAIN_HAND, cabinet.copy()); actor().inventoryMenu.sendAllDataToRemote(); return true;
        });
    }

    int phase() { return phase; }
    boolean needsCapture() { return phase == 6 && !captured; }
    void captured() { captured = true; }

    JsonObject tick(JsonObject row) throws Exception {
        row.add("nativeActionReturns", actionSnapshot()); row.addProperty("furniturePhase", phase); row.add("furnitureState", state()); row.add("stationParticleBaseline", baselineParticles);
        if (phase == 0) {
            if (!ItemStack.matches(mc.player.getMainHandItem(), cabinet)) return null;
            var hit = pickAt(new Vec3(6.5, 83.0001, .5), AT.below()); if (hit == null) return null;
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit); phase = 1;
        } else if (phase == 1) {
            if (!onServer(() -> actor().serverLevel().getBlockState(AT).getBlock().asItem() == cabinet.getItem())
                    || mc.level.getBlockState(AT).getBlock().asItem() != cabinet.getItem() || !mc.player.getMainHandItem().isEmpty()) return null;
            var shape = mc.level.getBlockState(AT).getShape(mc.level, AT); if (shape.isEmpty()) throw new IllegalStateException("Cabinet outline unavailable");
            var hit = pickAt(shape.bounds().getCenter().add(AT.getX(), AT.getY(), AT.getZ()), AT); if (hit == null) return null;
            row.addProperty("stationEntryRay", hit.getLocation().toString());
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit); phase = 2;
        } else if (phase == 2) {
            var client = clientStation();
            if (client == null || !(boolean) call(client, "isInUse", new Class<?>[0])
                    || !(boolean) call(client, "isFocused", new Class<?>[0])
                    || !(boolean) call(focus(), "isInteractive", new Class<?>[0]) || !onServer(this::serverInUse)) return null;
            onServer(() -> {
                var container = (Container) actor().serverLevel().getBlockEntity(AT);
                lastSlot = container.getContainerSize() - 1;
                nativeSlots = (int) invoke(type("com.pockyl.handson_furniture.station.RoomyContainer"), container, "handson$ownSize", new Class<?>[0]);
                if (nativeSlots <= 0 || lastSlot < nativeSlots || !container.isEmpty()) throw new IllegalStateException("Expected empty extended native storage");
                actor().getInventory().setItem(0, specimen.copy()); actor().inventoryMenu.sendAllDataToRemote(); return true;
            });
            if (reviewDoor) action(construct(ROOT + "impl.action.StationAction$Custom", new Class<?>[]{String.class, net.minecraft.nbt.CompoundTag.class}, "door", new net.minecraft.nbt.CompoundTag()));
            phase = 3;
        } else if (phase == 3) {
            if (reviewDoor && !doorOpen()) return null;
            if (!ItemStack.matches(mc.player.getInventory().getItem(0), specimen)) return null;
            // Diegesis owns inventory interaction while a station is active; the vanilla click is intentionally not its path.
            var target = construct(ROOT + "impl.action.StationAction$Target$Inventory", new Class<?>[]{int.class}, 0);
            clickTarget(target, "PICKUP", 0); phase = 4;
        } else if (phase == 4) {
            if (!cursors(specimen)) return null;
            place(7, 1); phase = 5;
        } else if (phase == 5) {
            if (!cursors(specimen.copyWithCount(4)) || !items(7, specimen.copyWithCount(1))) return null;
            milestone("right-click-one-keeps-four-on-cursor"); place(lastSlot, 0); phase = 6;
        } else if (phase == 6) {
            if (!cursors(ItemStack.EMPTY) || !items(7, specimen.copyWithCount(1)) || !items(lastSlot, specimen.copyWithCount(4))) return null;
            if (!captured) return null;
            var saved = onServer(() -> {
                var level = actor().serverLevel(); var entity = level.getBlockEntity(AT);
                var tag = entity.saveWithFullMetadata(level.registryAccess());
                var fresh = BlockEntity.loadStatic(AT, entity.getBlockState(), tag, level.registryAccess());
                if (!(fresh instanceof Container c) || c.getContainerSize() != lastSlot + 1
                        || !ItemStack.matches(c.getItem(7), specimen.copyWithCount(1))
                        || !ItemStack.matches(c.getItem(lastSlot), specimen.copyWithCount(4)))
                    throw new IllegalStateException("Extended native storage serialization differs");
                return tag.toString();
            }); row.addProperty("savedExtendedStorage", saved); milestone("native-last-slot-and-serialization");
            var target = construct(ROOT + "impl.action.StationAction$Target$Station", new Class<?>[]{type(ROOT + "api.state.SlotRef")}, slot(7));
            clickTarget(target, "PICKUP", 0); phase = 7;
        } else if (phase == 7) {
            if (!cursors(specimen.copyWithCount(1)) || !items(7, ItemStack.EMPTY) || !items(lastSlot, specimen.copyWithCount(4))) return null;
            var target = construct(ROOT + "impl.action.StationAction$Target$Inventory", new Class<?>[]{int.class}, 0);
            clickTarget(target, "PUT_AWAY", 1); phase = 8;
        } else if (phase == 8) {
            if (!cursors(ItemStack.EMPTY) || !inventories(List.of(specimen.copyWithCount(1)))) return null;
            milestone("native-click-and-put-away"); call(focus(), "requestExit", new Class<?>[0]); phase = 9;
        } else if (phase == 9) {
            if (onServer(this::serverInUse) || clientStation() != null && (boolean) call(clientStation(), "isInUse", new Class<?>[0])) return null;
            if (mc.screen != null || (boolean) call(focus(), "isActive", new Class<?>[0]) || !cursors(ItemStack.EMPTY)) return null;
            onServer(() -> {
                var level = actor().serverLevel();
                if (!emptyCell(AT) || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty()) throw new IllegalStateException("Unexpected furniture recovery state");
                if (!actor().gameMode.destroyBlock(AT) || !level.getBlockState(AT).isAir()) throw new IllegalStateException("Native cabinet recovery refused");
                drops = List.copyOf(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)));
                if (drops.stream().anyMatch(e -> !ItemStack.isSameItemSameComponents(e.getItem(), cabinet) && !ItemStack.isSameItemSameComponents(e.getItem(), specimen)))
                    throw new IllegalStateException("Unexpected native cabinet drop components");
                actor().teleportTo(6.5, 83, .5); return true;
            }); phase = 10;
        } else if (phase == 10) {
            if (!inventories(List.of(cabinet, specimen)) || !onServer(() -> drops.stream().allMatch(ItemEntity::isRemoved))) return null;
            var particles = ConstructionParticles.snapshot(mc, AT); row.add("stationParticleReset", particles); if (!ConstructionParticles.settled(particles)) return null;
            milestone("native-block-and-stored-items-recovered");
            onServer(() -> {
                var level = actor().serverLevel();
                if (!level.getBlockState(AT).isAir()) throw new IllegalStateException("Cabinet survived recovery");
                for (var pos : List.of(AT, AT.below(), PAD)) if (!emptyCell(pos) || level.getBlockEntity(pos) != null) throw new IllegalStateException("Residual furniture data");
                if (!level.getBlockState(AT.below()).is(Blocks.SMOOTH_STONE) || !level.getBlockState(PAD).is(Blocks.SMOOTH_STONE)) throw new IllegalStateException("Support state changed");
                level.removeBlock(AT.below(), false); level.removeBlock(PAD, false); return true;
            }); row.add("furnitureMilestones", milestones); row.addProperty("nativeMenuSlots", nativeSlots); row.addProperty("testedExtendedSlot", lastSlot);
            row.addProperty("nativeDoorReviewed", reviewDoor); row.addProperty("recoveryScope", "Native server game-mode destruction/pickup, not physical mining duration or TCP");
            var ids = new JsonArray(); drops.forEach(e -> ids.add(e.getUUID().toString())); row.add("recoveredDropIds", ids);
            var checks = new JsonObject(); for (String key : List.of("native_client_placement", "native_station_packets", "split_and_remaining_custody", "extended_slot_serialization", "native_take_and_put_away", "native_break_recovers_contents", "client_inventory_matches", "station_particles_settled")) checks.addProperty(key, true);
            if (reviewDoor) checks.addProperty("native_door_control", true);
            phase = 11; return checks;
        }
        return null;
    }

    static JsonObject recoverBeforeFirstAction(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); var level = player.serverLevel();
            var diamond = new ItemStack(Items.DIAMOND, 5); diamond.set(DataComponents.CUSTOM_NAME, Component.literal("construction-cabinet-custody"));
            if (player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty()
                    || !ConstructionChiselJourney.inventoryMatches(player.getInventory(), List.of(diamond))
                    || player.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SURVIVAL
                    || !BuiltInRegistries.BLOCK.getKey(level.getBlockState(AT).getBlock()).toString().equals("refurbished_furniture:oak_storage_cabinet")
                    || !(level.getBlockEntity(AT) instanceof Container c) || !c.isEmpty()
                    || !level.getBlockState(AT.below()).is(Blocks.SMOOTH_STONE) || !level.getBlockState(PAD).is(Blocks.SMOOTH_STONE)
                    || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty())
                throw new IllegalStateException("Interrupted furniture pre-action fixture differs; refusing recovery");
            for (var pos : List.of(AT, AT.below(), PAD)) {
                var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
                if (cell != null && !cell.isEmpty() || !pos.equals(AT) && level.getBlockEntity(pos) != null)
                    throw new IllegalStateException("Unexpected data in interrupted furniture fixture");
            }
            // Retire only the exact owned pre-action setup. This does not establish gameplay recovery.
            for (var pos : List.of(AT, AT.below(), PAD)) level.removeBlock(pos, false);
            var result = new JsonObject(); result.addProperty("kind", "exact-owned-furniture-before-first-action-fixture");
            result.addProperty("seededDiamondsToRetire", 5); result.addProperty("knownFixtureBlocksRemoved", 3); result.addProperty("gameplayRecoveryQualification", false); return result;
        }).get(5, TimeUnit.SECONDS);
    }

    private boolean doorOpen() throws Exception {
        var state = call(clientStation(), "state", new Class<?>[0]);
        if ((float) call(state, "getControl", new Class<?>[]{String.class}, "open") != 1f) return false;
        return onServer(() -> (boolean) invoke(type("com.pockyl.handson_furniture.station.StorageLogic"), null, "isDoorOpen", new Class<?>[]{BlockEntity.class}, actor().serverLevel().getBlockEntity(AT)));
    }
    private void place(int index, int count) throws Exception {
        var pose = construct(ROOT + "api.state.ItemPose", new Class<?>[]{float.class, float.class, float.class, float.class, org.joml.Quaternionfc.class, float.class, int.class}, 8f, 6f, 10f, 0f, new org.joml.Quaternionf(), 1f, -1);
        action(construct(ROOT + "impl.action.StationAction$Place", new Class<?>[]{type(ROOT + "api.state.SlotRef"), type(ROOT + "api.state.ItemPose"), int.class}, slot(index), pose, count));
    }
    private void clickTarget(Object target, String kind, int button) throws Exception {
        @SuppressWarnings({"rawtypes", "unchecked"}) Object value = Enum.valueOf((Class) type(ROOT + "impl.action.StationAction$ClickKind"), kind);
        action(construct(ROOT + "impl.action.StationAction$Click", new Class<?>[]{type(ROOT + "impl.action.StationAction$Target"), int.class, type(ROOT + "impl.action.StationAction$ClickKind")}, target, button, value));
    }
    private void action(Object action) throws Exception {
        access.check();
        milestone("before-client-action:" + action);
        if (!(boolean) call(clientStation(), "perform", new Class<?>[]{type(ROOT + "impl.action.StationAction")}, action))
            throw new IllegalStateException("Native Diegesis client action refused before server acceptance");
        milestone("after-client-action:" + action);
    }
    private Object slot(int index) throws Exception { return invoke(type(ROOT + "api.state.SlotRef"), null, "of", new Class<?>[]{String.class, int.class}, "items", index); }
    private Object focus() { return invoke(type(ROOT + "impl.client.focus.FocusController"), null, "get", new Class<?>[0]); }
    private Object clientStation() throws Exception { return call(invoke(type(ROOT + "impl.client.ClientStations"), null, "get", new Class<?>[0]), "at", new Class<?>[]{BlockPos.class}, AT); }
    private Object manager() { return invoke(type(ROOT + "impl.server.StationManager"), null, "get", new Class<?>[]{net.minecraft.server.MinecraftServer.class}, mc.getSingleplayerServer()); }
    private boolean serverInUse() {
        var active = (java.util.Optional<?>) call(manager(), "active", new Class<?>[]{net.minecraft.server.level.ServerLevel.class, BlockPos.class}, actor().serverLevel(), AT);
        return active.isPresent() && ((java.util.Collection<?>) invoke(type(ROOT + "api.station.StationContext"), active.get(), "users", new Class<?>[0])).contains(actor());
    }
    private boolean items(int index, ItemStack expected) throws Exception {
        var client = clientStation(); if (client == null) return false;
        var state = call(client, "state", new Class<?>[0]);
        return ItemStack.matches((ItemStack) call(state, "getItem", new Class<?>[]{type(ROOT + "api.state.SlotRef")}, slot(index)), expected)
            && onServer(() -> ItemStack.matches(((Container) actor().serverLevel().getBlockEntity(AT)).getItem(index), expected));
    }
    private boolean cursors(ItemStack expected) throws Exception { return ItemStack.matches(mc.player.containerMenu.getCarried(), expected) && onServer(() -> ItemStack.matches(actor().containerMenu.getCarried(), expected)); }
    private boolean inventories(List<ItemStack> expected) throws Exception { return ConstructionChiselJourney.inventoryMatches(mc.player.getInventory(), expected) && onServer(() -> ConstructionChiselJourney.inventoryMatches(actor().getInventory(), expected)); }
    private void milestone(String name) throws Exception { var value = state(); value.remove("actionMilestones"); value.addProperty("milestone", name); milestones.add(value); }
    private JsonObject state() throws Exception {
        var value = onServer(() -> {
            var result = new JsonObject(); result.addProperty("block", BuiltInRegistries.BLOCK.getKey(actor().serverLevel().getBlockState(AT).getBlock()).toString());
            result.addProperty("serverInUse", serverInUse()); result.addProperty("serverInventoryCursor", saved(actor().inventoryMenu.getCarried())); result.addProperty("serverMenu", actor().containerMenu.getClass().getName()); result.addProperty("serverCursor", saved(actor().containerMenu.getCarried()));
            var inv = new JsonArray(); for (var stack : actor().getInventory().items) if (!stack.isEmpty()) inv.add(saved(stack)); result.add("serverInventory", inv);
            if (actor().serverLevel().getBlockEntity(AT) instanceof Container c) { var contents = new JsonArray(); for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) { var item = new JsonObject(); item.addProperty("slot", i); item.addProperty("stack", saved(c.getItem(i))); contents.add(item); } result.add("contents", contents); }
            return result;
        }); value.addProperty("clientCursor", saved(mc.player.containerMenu.getCarried()));
        value.addProperty("clientInventoryCursor", saved(mc.player.inventoryMenu.getCarried()));
        value.addProperty("clientMenu", mc.player.containerMenu.getClass().getName());
        value.addProperty("clientInventory0", saved(mc.player.getInventory().getItem(0)));
        var station = clientStation();
        if (station != null) {
            value.addProperty("clientFocused", (boolean) call(station, "isFocused", new Class<?>[0]));
            value.addProperty("clientLockedSlot", (int) call(station, "lockedSlot", new Class<?>[0]));
            value.addProperty("clientAuthority", call(call(station, "type", new Class<?>[0]), "authority", new Class<?>[0]).toString());
        }
        value.add("nativeActionReturns", actionSnapshot()); value.add("actionMilestones", milestones.deepCopy()); return value;
    }
    private String saved(ItemStack stack) { return stack.isEmpty() ? "empty" : stack.save(mc.level.registryAccess()).toString(); }
    private boolean emptyCell(BlockPos pos) { var cell = dev.tazer.offgrid.world.Cells.get(actor().serverLevel(), pos); return cell == null || cell.isEmpty(); }
    private ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T onServer(Supplier<T> task) throws Exception { access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return task.get(); }).get(5, TimeUnit.SECONDS); }
    private BlockHitResult pickAt(Vec3 target, BlockPos expected) {
        var direction = target.subtract(mc.player.getEyePosition()); mc.player.setYRot((float) (Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90)); mc.player.setXRot((float) -Math.toDegrees(Math.atan2(direction.y, Math.hypot(direction.x, direction.z))));
        var hit = mc.player.pick(5, 1, false); return hit instanceof BlockHitResult block && block.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && block.getBlockPos().equals(expected) ? block : null;
    }
    static Class<?> type(String name) { try { return Class.forName(name); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
    static Object construct(String name, Class<?>[] types, Object... args) { try { return type(name).getConstructor(types).newInstance(args); } catch (ReflectiveOperationException e) { throw new IllegalStateException(name, e); } }
    static Object call(Object target, String name, Class<?>[] types, Object... args) { return invoke(target.getClass(), target, name, types, args); }
    static Object invoke(Class<?> owner, Object target, String name, Class<?>[] types, Object... args) { try { return owner.getMethod(name, types).invoke(target, args); } catch (ReflectiveOperationException e) { throw new IllegalStateException(owner.getName() + "." + name, e); } }
}
