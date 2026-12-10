package design.inherent.skyweavecompat.clientprobe;

import static design.inherent.skyweavecompat.clientprobe.ConstructionFurnitureJourney.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One real fuel/link/recipe journey. Never assigns node power, energy, or connection fields. */
final class ConstructionPowerJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0), GEN = AT.east(), PAD = new BlockPos(6, 82, 2);
    private static final String RF = "com.mrcrayfish.furniture.refurbished.", DG = "com.pockyl.diegesis.";
    private static final String MENU = RF + "inventory.WorkbenchMenu";
    private static final ResourceLocation RECIPE = ResourceLocation.parse("refurbished_furniture:constructing/oak_storage_cabinet");
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final ItemStack workbench = item("refurbished_furniture:workbench"), generator = item("refurbished_furniture:light_electricity_generator");
    private final ItemStack wrench = item("refurbished_furniture:wrench"), coal = new ItemStack(Items.COAL), planks = new ItemStack(Items.OAK_PLANKS, 16), iron = new ItemStack(Items.IRON_INGOT, 2);
    private final ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
    private ItemStack recoveredPickaxe;
    private final ItemStack cabinet = item("refurbished_furniture:oak_storage_cabinet");
    private final JsonArray milestones = new JsonArray();
    private final Set<SoundInstance> observedSounds = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private List<ItemEntity> drops = List.of();
    private ResourceLocation generatorSound;
    private int phase, selectedRecipe = -1, resultSlot = -1;
    private boolean captured, unpoweredRefused;

    ConstructionPowerJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        this.mc = mc; this.access = access; access.check();
        wrench.set(DataComponents.CUSTOM_NAME, Component.literal("construction-native-wrench"));
        pickaxe.set(DataComponents.CUSTOM_NAME, Component.literal("construction-recovery-pickaxe"));
        planks.set(DataComponents.CUSTOM_NAME, Component.literal("construction-workbench-planks"));
        iron.set(DataComponents.CUSTOM_NAME, Component.literal("construction-workbench-iron"));
        if (!ConstructionParticles.settled(ConstructionParticles.snapshot(mc, AT))) throw new IllegalStateException("Power station particles not settled");
        server(() -> {
            var level = actor().serverLevel();
            if (!actor().getInventory().isEmpty() || !actor().containerMenu.getCarried().isEmpty() || pendingLink() != null
                    || actor().isShiftKeyDown() || mc.player.isShiftKeyDown()
                    || !level.getEntitiesOfClass(ItemEntity.class, area()).isEmpty()) throw new IllegalStateException("Unexpected power station custody/link baseline");
            for (var pos : positions()) if (!level.getBlockState(pos).isAir() || level.getBlockEntity(pos) != null || !emptyCell(pos))
                throw new IllegalStateException("Power station is occupied: " + pos);
            for (var pos : List.of(AT.below(), GEN.below(), PAD)) level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
            actor().teleportTo(level, 6.5, 83, 2.5, Set.of(), 180, 20);
            for (var entry : java.util.Map.of(0, workbench, 1, generator, 2, wrench, 3, coal, 5, pickaxe, 9, planks, 10, iron).entrySet()) actor().getInventory().setItem(entry.getKey(), entry.getValue().copy());
            actor().getInventory().selected = 0; actor().inventoryMenu.sendAllDataToRemote(); return true;
        });
    }

    int phase() { return phase; }
    boolean needsCapture() { return phase == 19 && !captured; }
    void captured() { captured = true; }

    JsonObject tick(JsonObject row) throws Exception {
        access.check(); row.addProperty("powerPhase", phase); row.add("powerState", state());
        row.add("powerMilestones", milestones); row.add("generatorSoundObservation", sounds());
        var nativeDrops = new JsonArray(); for (var e : drops) { var d = new JsonObject(); d.addProperty("uuid", e.getUUID().toString()); d.addProperty("removed", e.isRemoved()); d.addProperty("stack", e.getItem().toString()); d.addProperty("position", e.position().toString()); nativeDrops.add(d); } row.add("nativeRecoveryDrops", nativeDrops);
        if (phase == 0) {
            if (!hands(workbench)) return null;
            if (!useBlock(AT.below(), new Vec3(6.5, 83.0001, .5))) return null; phase = 1;
        } else if (phase == 1) {
            if (!placed(AT, workbench)) return null; select(1); phase = 2;
        } else if (phase == 2) {
            if (!hands(generator)) return null;
            if (!useBlock(GEN.below(), new Vec3(7.5, 83.0001, .5))) return null; phase = 3;
        } else if (phase == 3) {
            if (!placed(GEN, generator)) return null;
            var entity = mc.level.getBlockEntity(GEN); if (entity == null) return null;
            generatorSound = ((net.minecraft.sounds.SoundEvent) call(entity, "getSound", new Class<?>[0])).getLocation();
            select(4); phase = 4;
        } else if (phase == 4) {
            if (!hands(ItemStack.EMPTY) || !useStation(AT)) return null; phase = 5;
        } else if (phase == 5) {
            if (!menuReady()) return null; chooseRecipe(); phase = 6;
        } else if (phase == 6) {
            if (!recipeChosen()) return null;
            if (powered() || (boolean) call(mc.player.containerMenu, "isPowered", new Class<?>[0])) throw new IllegalStateException("Unexpected power in unpowered control");
            if (!mc.player.containerMenu.slots.get(resultSlot).getItem().isEmpty()
                    || !server(() -> actor().containerMenu.slots.get(resultSlot).getItem().isEmpty())) throw new IllegalStateException("Unpowered workbench offered a result");
            if (!materialCounts(16, 2)) throw new IllegalStateException("Unpowered recipe changed materials");
            unpoweredRefused = true; milestone("unpowered-result-refused"); mc.player.closeContainer(); phase = 7;
        } else if (phase == 7) {
            if (!closed()) return null; select(2); phase = 8;
        } else if (phase == 8) {
            if (!hands(wrench) || !wrenchAt(GEN)) return null;
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); phase = 9;
        } else if (phase == 9) {
            if (!server(() -> GEN.equals(pendingLink())) || !wrenchAt(AT)) return null;
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND); phase = 10;
        } else if (phase == 10) {
            if (!server(() -> pendingLink() == null && connected())) return null;
            milestone("native-wrench-link"); select(4); phase = 11;
        } else if (phase == 11) {
            if (!hands(ItemStack.EMPTY) || !useStation(GEN)) return null; phase = 12;
        } else if (phase == 12) {
            var station = station();
            if (station == null || !(boolean) call(station, "isFocused", new Class<?>[0]) || !(boolean) call(focus(), "isInteractive", new Class<?>[0])) return null;
            var target = construct(DG + "impl.action.StationAction$Target$Inventory", new Class<?>[]{int.class}, 3);
            @SuppressWarnings({"unchecked", "rawtypes"}) var pickup = Enum.valueOf((Class) type(DG + "impl.action.StationAction$ClickKind"), "PICKUP");
            perform(construct(DG + "impl.action.StationAction$Click", new Class<?>[]{type(DG + "impl.action.StationAction$Target"), int.class, type(DG + "impl.action.StationAction$ClickKind")}, target, 0, pickup)); phase = 13;
        } else if (phase == 13) {
            if (!cursors(coal)) return null;
            var slot = invoke(type(DG + "api.state.SlotRef"), null, "of", new Class<?>[]{String.class, int.class}, "items", 0);
            var pose = construct(DG + "api.state.ItemPose", new Class<?>[]{float.class, float.class, float.class, float.class, org.joml.Quaternionfc.class, float.class, int.class}, 8f, 6f, 10f, 0f, new org.joml.Quaternionf(), 1f, -1);
            perform(construct(DG + "impl.action.StationAction$Place", new Class<?>[]{type(DG + "api.state.SlotRef"), type(DG + "api.state.ItemPose"), int.class}, slot, pose, 0)); phase = 14;
        } else if (phase == 14) {
            if (!cursors(ItemStack.EMPTY) || !server(() -> ItemStack.matches(((net.minecraft.world.Container) actor().serverLevel().getBlockEntity(GEN)).getItem(0), coal))) return null;
            perform(construct(DG + "impl.action.StationAction$SetControl", new Class<?>[]{String.class, float.class}, "power", 1f)); phase = 15;
        } else if (phase == 15) {
            if (!powered() || !server(() -> (int) call(actor().serverLevel().getBlockEntity(GEN), "getEnergy", new Class<?>[0]) > 0
                    && ((net.minecraft.world.Container) actor().serverLevel().getBlockEntity(GEN)).isEmpty())) return null;
            milestone("native-coal-and-generator-power"); call(focus(), "requestExit", new Class<?>[0]); phase = 16;
        } else if (phase == 16) {
            if (!closed() || (boolean) call(focus(), "isActive", new Class<?>[0])) return null;
            if (!useStation(AT)) return null; phase = 17;
        } else if (phase == 17) {
            if (!menuReady()) return null; chooseRecipe(); phase = 18;
        } else if (phase == 18) {
            if (!recipeChosen() || !powered() || !(boolean) call(mc.player.containerMenu, "isPowered", new Class<?>[0])
                    || !ItemStack.matches(mc.player.containerMenu.slots.get(resultSlot).getItem(), cabinet)
                    || !server(() -> ItemStack.matches(actor().containerMenu.slots.get(resultSlot).getItem(), cabinet))) return null;
            milestone("powered-native-recipe-offered"); phase = 19;
        } else if (phase == 19) {
            if (!captured) return null;
            row.add("menuWidgetOwners", ConstructionChiselJourney.widgetOwners(mc.screen));
            mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, resultSlot, 0, ClickType.PICKUP, mc.player); phase = 20;
        } else if (phase == 20) {
            if (!cursors(cabinet) || !materialCounts(8, 1)) return null;
            var admission = server(() -> {
                var state = actor().serverLevel().getBlockState(GEN); var value = new JsonObject();
                value.addProperty("requiresCorrectTool", state.requiresCorrectToolForDrops()); value.addProperty("currentHand", actor().getMainHandItem().toString()); value.addProperty("currentHandEmpty", actor().getMainHandItem().isEmpty());
                value.addProperty("bareHandAdmitted", actor().hasCorrectToolForDrops(state)); return value;
            }); row.add("recoveryToolAdmission", admission);
            if (!admission.get("requiresCorrectTool").getAsBoolean() || !admission.get("currentHandEmpty").getAsBoolean() || admission.get("bareHandAdmitted").getAsBoolean())
                throw new IllegalStateException("Native generator bare-hand control differs");
            milestone("native-materials-consumed-once"); mc.player.closeContainer(); select(5); phase = 21;
        } else if (phase == 21) {
            if (!closed() || !hands(pickaxe) || !inventories(List.of(wrench, planks.copyWithCount(8), iron.copyWithCount(1), cabinet, pickaxe))) return null;
            server(() -> {
                var level = actor().serverLevel();
                if (pendingLink() != null || !connected() || !level.getEntitiesOfClass(ItemEntity.class, area()).isEmpty()
                        || !((net.minecraft.world.Container) level.getBlockEntity(AT)).isEmpty()
                        || !((net.minecraft.world.Container) level.getBlockEntity(GEN)).isEmpty()) throw new IllegalStateException("Unexpected power recovery custody");
                var genState = level.getBlockState(GEN); var tool = actor().getMainHandItem();
                if (!genState.requiresCorrectToolForDrops() || !actor().hasCorrectToolForDrops(genState) || !ItemStack.matches(tool, pickaxe)) throw new IllegalStateException("Native generator recovery tool not admitted");
                if (!actor().gameMode.destroyBlock(AT) || !actor().gameMode.destroyBlock(GEN)) throw new IllegalStateException("Native power station recovery refused");
                recoveredPickaxe = actor().getMainHandItem().copy();
                if (recoveredPickaxe.getDamageValue() != 2 || !ItemStack.isSameItemSameComponents(recoveredPickaxe.copyWithCount(1), expectedPickaxe())) throw new IllegalStateException("Native recovery pickaxe data/durability changed unexpectedly");
                drops = List.copyOf(level.getEntitiesOfClass(ItemEntity.class, area()));
                if (drops.stream().anyMatch(e -> !ItemStack.matches(e.getItem(), workbench) && !ItemStack.matches(e.getItem(), generator))) throw new IllegalStateException("Unexpected power station drops");
                actor().teleportTo(7, 83, .5); return true;
            }); phase = 22;
        } else if (phase == 22) {
            if (!inventories(List.of(wrench, planks.copyWithCount(8), iron.copyWithCount(1), cabinet, workbench, generator, recoveredPickaxe))
                    || !server(() -> drops.stream().allMatch(ItemEntity::isRemoved))) return null;
            var particles = ConstructionParticles.snapshot(mc, AT); row.add("stationParticleReset", particles);
            var sounds = sounds(); row.add("generatorSoundReset", sounds);
            if (!ConstructionParticles.settled(particles) || sounds.get("activeMatching").getAsInt() != 0 || sounds.get("activeStation").getAsInt() != 0 || observedSounds.stream().anyMatch(mc.getSoundManager()::isActive)) return null;
            server(() -> {
                var level = actor().serverLevel();
                if (pendingLink() != null) throw new IllegalStateException("Wrench selection survived recovery");
                for (var pos : positions()) if (!emptyCell(pos) || level.getBlockEntity(pos) != null) throw new IllegalStateException("Power station retained data");
                if (!level.getBlockState(AT).isAir() || !level.getBlockState(GEN).isAir()) throw new IllegalStateException("Power blocks survived recovery");
                for (var pos : List.of(AT.below(), GEN.below(), PAD)) {
                    if (!level.getBlockState(pos).is(Blocks.SMOOTH_STONE)) throw new IllegalStateException("Power support changed"); level.removeBlock(pos, false);
                }
                return true;
            });
            row.add("powerMilestones", milestones); row.addProperty("nativeWrenchPendingEmpty", true); row.addProperty("observedGeneratorSoundHandles", observedSounds.size()); row.addProperty("nativeRecoveryToolDamage", recoveredPickaxe.getDamageValue());
            row.addProperty("scope", "Native local-channel placement/wrench/fuel/power/menu/drop path; no physical mouse, mining duration, TCP, or broad electricity/audio lifetime claim");
            var checks = new JsonObject(); for (String key : List.of("unpowered_refused", "native_wrench_link", "native_fuel_power", "native_recipe_cost", "named_leftovers_and_wrench", "native_station_recovered", "native_recovery_tool", "client_inventory_matches", "station_particles_and_sound_settled")) checks.addProperty(key, true);
            phase = 23; return checks;
        }
        return null;
    }

    private ItemStack expectedPickaxe() { var expected = pickaxe.copy(); expected.setDamageValue(2); return expected; }

    static JsonObject recoverAfter44(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        access.check();
        return mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); var level = player.serverLevel();
            var wrench = item("refurbished_furniture:wrench"); wrench.set(DataComponents.CUSTOM_NAME, Component.literal("construction-native-wrench"));
            var wood = new ItemStack(Items.OAK_PLANKS, 8); wood.set(DataComponents.CUSTOM_NAME, Component.literal("construction-workbench-planks"));
            var iron = new ItemStack(Items.IRON_INGOT); iron.set(DataComponents.CUSTOM_NAME, Component.literal("construction-workbench-iron"));
            var expected = List.of(wrench, wood, iron, item("refurbished_furniture:oak_storage_cabinet"), item("refurbished_furniture:workbench"));
            if (!ConstructionChiselJourney.inventoryMatches(player.getInventory(), expected) || !player.containerMenu.getCarried().isEmpty()
                    || player.containerMenu != player.inventoryMenu || player.isUsingItem() || player.gameMode.getGameModeForPlayer() != net.minecraft.world.level.GameType.SURVIVAL
                    || player.getInventory().selected != 0 || mc.player.getInventory().selected != 0 || !level.getEntitiesOfClass(ItemEntity.class, area()).isEmpty()) throw new IllegalStateException("44 post-recovery actor/custody differs; refusing setup retirement; typedInventory=" + ConstructionChiselJourney.inventoryMatches(player.getInventory(), expected) + ",selected=" + player.getInventory().selected + ",clientSelected=" + mc.player.getInventory().selected + ",cursor=" + player.containerMenu.getCarried() + ",drops=" + level.getEntitiesOfClass(ItemEntity.class, area()).size());
            for (var pos : positions()) {
                var cell = dev.tazer.offgrid.world.Cells.get(level, pos);
                if (level.getBlockEntity(pos) != null || cell != null && !cell.isEmpty()) throw new IllegalStateException("44 post-recovery stored data differs");
                boolean air = pos.equals(AT) || pos.equals(GEN);
                if (air ? !level.getBlockState(pos).isAir() : !level.getBlockState(pos).is(Blocks.SMOOTH_STONE)) throw new IllegalStateException("44 post-recovery blocks differ");
            }
            var manager = ((java.util.Optional<?>) invoke(type(RF + "electricity.LinkManager"), null, "get", new Class<?>[]{net.minecraft.server.MinecraftServer.class}, mc.getSingleplayerServer())).orElseThrow();
            try { var field = manager.getClass().getDeclaredField("lastNodeMap"); field.setAccessible(true); if (((java.util.Map<?, ?>) field.get(manager)).containsKey(player.getUUID())) throw new IllegalStateException("44 wrench pending selection differs"); }
            catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            for (var pos : List.of(AT.below(), GEN.below(), PAD)) level.removeBlock(pos, false);
            var result = new JsonObject(); result.addProperty("kind", "exact-owned44-barehand-generator-post-recovery-fixture"); result.addProperty("knownItemsToRetire", 12); result.addProperty("supportsRemoved", 3);
            result.addProperty("generatorRefunded", false); result.addProperty("gameplayRecoveryQualification", false); return result;
        }).get(5, TimeUnit.SECONDS);
    }

    private Object focus() { return invoke(type(DG + "impl.client.focus.FocusController"), null, "get", new Class<?>[0]); }
    private Object station() { return call(invoke(type(DG + "impl.client.ClientStations"), null, "get", new Class<?>[0]), "at", new Class<?>[]{BlockPos.class}, GEN); }
    private void perform(Object action) throws Exception { access.check(); if (!(boolean) call(station(), "perform", new Class<?>[]{type(DG + "impl.action.StationAction")}, action)) throw new IllegalStateException("Native generator action refused"); }
    private void select(int slot) { mc.player.getInventory().selected = slot; mc.getConnection().send(new ServerboundSetCarriedItemPacket(slot)); }
    private boolean hands(ItemStack expected) throws Exception { return ItemStack.matches(mc.player.getMainHandItem(), expected) && server(() -> ItemStack.matches(actor().getMainHandItem(), expected)); }
    private boolean cursors(ItemStack expected) throws Exception { return ItemStack.matches(mc.player.containerMenu.getCarried(), expected) && server(() -> ItemStack.matches(actor().containerMenu.getCarried(), expected)); }
    private boolean closed() throws Exception { return mc.screen == null && mc.player.containerMenu == mc.player.inventoryMenu && server(() -> actor().containerMenu == actor().inventoryMenu) && cursors(ItemStack.EMPTY); }
    private boolean inventories(List<ItemStack> items) throws Exception { return ConstructionChiselJourney.inventoryMatches(mc.player.getInventory(), items) && server(() -> ConstructionChiselJourney.inventoryMatches(actor().getInventory(), items)); }
    private boolean materialCounts(int wood, int metal) throws Exception { return count(mc.player.getInventory(), planks) == wood && count(mc.player.getInventory(), iron) == metal && server(() -> count(actor().getInventory(), planks) == wood && count(actor().getInventory(), iron) == metal); }
    private static int count(net.minecraft.world.entity.player.Inventory inventory, ItemStack exemplar) { int count = 0; for (int i = 0; i < inventory.getContainerSize(); i++) if (ItemStack.isSameItemSameComponents(inventory.getItem(i), exemplar)) count += inventory.getItem(i).getCount(); return count; }
    private boolean menuReady() throws Exception { return mc.player.containerMenu.getClass().getName().equals(MENU) && server(() -> actor().containerMenu.getClass().getName().equals(MENU) && actor().containerMenu.stillValid(actor())); }
    private void chooseRecipe() {
        @SuppressWarnings("unchecked") var recipes = (List<RecipeHolder<?>>) call(mc.player.containerMenu, "getRecipes", new Class<?>[0]);
        selectedRecipe = -1; resultSlot = -1;
        for (int i = 0; i < recipes.size(); i++) if (recipes.get(i).id().equals(RECIPE)) selectedRecipe = i;
        for (var slot : mc.player.containerMenu.slots) if (slot.getClass().getName().equals(MENU + "$WorkbenchResultSlot")) resultSlot = slot.index;
        if (selectedRecipe < 0 || resultSlot < 0 || !mc.player.containerMenu.clickMenuButton(mc.player, selectedRecipe)) throw new IllegalStateException("Native workbench recipe/result slot unavailable");
        mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, selectedRecipe);
    }
    private boolean recipeChosen() throws Exception { return (int) call(mc.player.containerMenu, "getSelectedRecipeIndex", new Class<?>[0]) == selectedRecipe && server(() -> (int) call(actor().containerMenu, "getSelectedRecipeIndex", new Class<?>[0]) == selectedRecipe); }
    private boolean powered() throws Exception { return server(() -> (boolean) call(actor().serverLevel().getBlockEntity(AT), "isNodePowered", new Class<?>[0])); }
    private boolean connected() { var level = actor().serverLevel(); return (boolean) invoke(type(RF + "electricity.IElectricityNode"), level.getBlockEntity(AT), "isConnectedToNode", new Class<?>[]{type(RF + "electricity.IElectricityNode")}, level.getBlockEntity(GEN)); }
    private BlockPos pendingLink() {
        var manager = ((java.util.Optional<?>) invoke(type(RF + "electricity.LinkManager"), null, "get", new Class<?>[]{net.minecraft.server.MinecraftServer.class}, mc.getSingleplayerServer())).orElseThrow();
        try { var field = manager.getClass().getDeclaredField("lastNodeMap"); field.setAccessible(true); return (BlockPos) ((java.util.Map<?, ?>) field.get(manager)).get(actor().getUUID()); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Native wrench pending selection is unavailable", e); }
    }
    private boolean wrenchAt(BlockPos pos) throws Exception {
        var entity = mc.level.getBlockEntity(pos); if (entity == null) return false;
        var box = (AABB) invoke(type(RF + "electricity.IElectricityNode"), entity, "getPositionedNodeInteractBox", new Class<?>[0]); look(box.getCenter());
        Object client = invoke(type(RF + "item.WrenchItem"), null, "performNodeRaycast", new Class<?>[]{net.minecraft.world.level.Level.class, net.minecraft.world.entity.player.Player.class, double.class, float.class}, mc.level, mc.player, 4.5d, 1f);
        return pos.equals(call(client, "getPos", new Class<?>[0])) && server(() -> {
            var hit = invoke(type(RF + "item.WrenchItem"), null, "performNodeRaycast", new Class<?>[]{net.minecraft.world.level.Level.class, net.minecraft.world.entity.player.Player.class, double.class, float.class}, actor().serverLevel(), actor(), 4.5d, 1f);
            return pos.equals(call(hit, "getPos", new Class<?>[0]));
        });
    }
    private boolean useStation(BlockPos pos) { var shape = mc.level.getBlockState(pos).getShape(mc.level, pos); return !shape.isEmpty() && useBlock(pos, shape.bounds().getCenter().add(pos.getX(), pos.getY(), pos.getZ())); }
    private boolean useBlock(BlockPos pos, Vec3 point) { look(point); var hit = mc.player.pick(5, 1, false); if (!(hit instanceof BlockHitResult block) || block.getType() != HitResult.Type.BLOCK || !block.getBlockPos().equals(pos)) return false; mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, block); return true; }
    private void look(Vec3 target) { var delta = target.subtract(mc.player.getEyePosition()); mc.player.setYRot((float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90)); mc.player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)))); }
    private boolean placed(BlockPos pos, ItemStack item) throws Exception { return mc.level.getBlockState(pos).getBlock().asItem() == item.getItem() && server(() -> actor().serverLevel().getBlockState(pos).getBlock().asItem() == item.getItem()); }
    private void milestone(String name) throws Exception { var row = state(); row.addProperty("milestone", name); milestones.add(row); }
    private JsonObject state() throws Exception {
        var row = server(() -> {
            var value = new JsonObject(); value.addProperty("pendingWrenchNode", String.valueOf(pendingLink())); value.addProperty("serverCursor", actor().containerMenu.getCarried().toString()); value.addProperty("serverPosition", actor().position().toString()); value.addProperty("serverYaw", actor().getYRot()); value.addProperty("serverPitch", actor().getXRot());
            for (var entry : java.util.Map.of("workbench", AT, "generator", GEN).entrySet()) {
                var pos = entry.getValue(); value.addProperty(entry.getKey() + "Block", actor().serverLevel().getBlockState(pos).toString());
                var entity = actor().serverLevel().getBlockEntity(pos);
                if (entity != null) { value.addProperty(entry.getKey() + "Data", entity.saveWithFullMetadata(actor().serverLevel().registryAccess()).toString()); value.addProperty(entry.getKey() + "Powered", (boolean) call(entity, "isNodePowered", new Class<?>[0])); }
            }
            var inventory = new JsonArray(); for (int i = 0; i < actor().getInventory().getContainerSize(); i++) { var item = actor().getInventory().getItem(i); if (!item.isEmpty()) inventory.add(item.save(actor().serverLevel().registryAccess()).toString()); } value.add("serverInventory", inventory); return value;
        }); row.addProperty("clientPosition", mc.player.position().toString()); row.addProperty("clientYaw", mc.player.getYRot()); row.addProperty("clientPitch", mc.player.getXRot()); row.addProperty("clientMenu", mc.player.containerMenu.getClass().getName()); row.addProperty("clientCursor", mc.player.containerMenu.getCarried().toString()); row.addProperty("unpoweredRefused", unpoweredRefused); return row;
    }
    private JsonObject sounds() throws Exception {
        var result = new JsonObject(); int active = 0, stationActive = 0; var stationRows = new JsonArray();
        for (SoundInstance sound : soundInstances()) {
            if (!mc.getSoundManager().isActive(sound)) continue;
            if (generatorSound != null && sound.getLocation().equals(generatorSound)) { observedSounds.add(sound); active++; }
            double dx = sound.getX() - 7, dy = sound.getY() - 83.5, dz = sound.getZ() - .5;
            if (dx * dx + dy * dy + dz * dz <= 16) {
                stationActive++; if (stationRows.size() < 32) stationRows.add(sound.getLocation() + "@" + sound.getX() + "," + sound.getY() + "," + sound.getZ());
            }
        }
        result.addProperty("activeStation", stationActive); result.add("stationSoundSources", stationRows);
        result.addProperty("activeMatching", active); result.addProperty("observedHandles", observedSounds.size()); result.addProperty("source", String.valueOf(generatorSound)); return result;
    }
    private void sampleSounds() throws Exception { sounds(); }
    private List<SoundInstance> soundInstances() throws Exception {
        var manager = mc.getSoundManager(); var field = manager.getClass().getDeclaredField("soundEngine"); field.setAccessible(true); var engine = field.get(manager);
        var channels = engine.getClass().getDeclaredField("instanceToChannel"); channels.setAccessible(true);
        var result = new ArrayList<SoundInstance>(); for (var key : ((java.util.Map<?, ?>) channels.get(engine)).keySet()) if (key instanceof SoundInstance sound) result.add(sound); return result;
    }
    private static ItemStack item(String id) { var result = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); if (result.isEmpty()) throw new IllegalStateException("Native item absent: " + id); return result; }
    private static List<BlockPos> positions() { return List.of(AT, GEN, AT.below(), GEN.below(), PAD); }
    private static AABB area() { return new AABB(AT).expandTowards(1, 0, 0).inflate(2); }
    private boolean emptyCell(BlockPos pos) { var cell = dev.tazer.offgrid.world.Cells.get(actor().serverLevel(), pos); return cell == null || cell.isEmpty(); }
    private ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> action) throws Exception { access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return action.get(); }).get(5, TimeUnit.SECONDS); }
}
