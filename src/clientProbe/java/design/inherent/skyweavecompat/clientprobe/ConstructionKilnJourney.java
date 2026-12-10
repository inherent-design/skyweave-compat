package design.inherent.skyweavecompat.clientprobe;

import static design.inherent.skyweavecompat.clientprobe.ConstructionFurnitureJourney.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Native two-input processing through the menu and real elapsed ticks; never sets kiln progress. */
final class ConstructionKilnJourney {
    private static final BlockPos AT = new BlockPos(6, 83, 0), PAD = new BlockPos(6, 82, 2);
    private static final String MENU = "com.voxelutopia.ultramarine.world.block.menu.BrickKilnMenu";
    private static final ResourceLocation RECIPE = ResourceLocation.parse("ultramarine:black_roof_tile");
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final ItemStack kiln = item("ultramarine:brick_kiln");
    private final ItemStack primary = item("ultramarine:unfired_roof_tile");
    private final ItemStack secondary = item("ultramarine:black_dye_powder");
    private final ItemStack fuel = new ItemStack(Items.COAL, 3), pickaxe = new ItemStack(Items.IRON_PICKAXE);
    private final ItemStack result = item("ultramarine:black_roof_tile");
    private final JsonArray milestones = new JsonArray();
    private int phase, ingredient, click, coldTicks;
    private long startedCooking;
    private boolean captured;
    private List<ItemEntity> drops = List.of();
    private ItemStack recoveredPickaxe;

    ConstructionKilnJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access) throws Exception {
        this.mc = mc; this.access = access; access.check();
        primary.set(DataComponents.CUSTOM_NAME, Component.literal("construction-kiln-primary"));
        secondary.set(DataComponents.CUSTOM_NAME, Component.literal("construction-kiln-secondary"));
        fuel.set(DataComponents.CUSTOM_NAME, Component.literal("construction-kiln-fuel"));
        pickaxe.set(DataComponents.CUSTOM_NAME, Component.literal("construction-kiln-recovery"));
        if (!ConstructionParticles.settled(ConstructionParticles.snapshot(mc, AT))) throw new IllegalStateException("Kiln particles not settled");
        server(() -> {
            var level = actor().serverLevel();
            if (!actor().getInventory().isEmpty() || !actor().containerMenu.getCarried().isEmpty()
                    || !level.getEntitiesOfClass(ItemEntity.class, area()).isEmpty()) throw new IllegalStateException("Unexpected kiln custody baseline");
            for (var p : List.of(AT, AT.below(), PAD)) if (!empty(p)) throw new IllegalStateException("Kiln station occupied: " + p);
            var recipe = mc.getSingleplayerServer().getRecipeManager().byKey(RECIPE).orElseThrow().value();
            if (!recipe.getClass().getName().equals("com.voxelutopia.ultramarine.data.recipe.CompositeSmeltingRecipe")
                    || (int) call(recipe, "getCookingTime", new Class<?>[0]) != 20
                    || !ItemStack.matches(recipe.getResultItem(level.registryAccess()), result)) throw new IllegalStateException("Selected native kiln recipe changed");
            for (var p : List.of(AT.below(), PAD)) level.setBlockAndUpdate(p, Blocks.SMOOTH_STONE.defaultBlockState());
            actor().teleportTo(level, 6.5, 83, 2.5, Set.of(), 180, 20);
            for (var entry : java.util.Map.of(0, kiln, 5, pickaxe, 9, primary, 10, secondary, 11, fuel).entrySet()) actor().getInventory().setItem(entry.getKey(), entry.getValue().copy());
            actor().getInventory().selected = 0; actor().inventoryMenu.sendAllDataToRemote(); return true;
        });
    }

    int phase() { return phase * 100 + ingredient * 3 + click; }
    boolean needsCapture() { return phase == 5 && !captured; }
    void captured() { captured = true; }

    JsonObject tick(JsonObject row) throws Exception {
        access.check(); row.addProperty("kilnPhase", phase()); row.add("kilnState", state()); row.add("kilnMilestones", milestones);
        if (phase == 0) {
            if (!hands(kiln) || !use(AT.below(), new Vec3(6.5, 83.0001, .5))) return null; phase = 1;
        } else if (phase == 1) {
            if (!server(() -> actor().serverLevel().getBlockEntity(AT) != null) || mc.level.getBlockEntity(AT) == null || !hands(ItemStack.EMPTY)) return null;
            var shape = mc.level.getBlockState(AT).getShape(mc.level, AT); if (shape.isEmpty()) throw new IllegalStateException("Kiln has no outline");
            if (!use(AT, shape.bounds().getCenter().add(AT.getX(), AT.getY(), AT.getZ()))) return null; phase = 2;
        } else if (phase == 2) {
            if (!menu()) return null;
            if (ingredient < 2) { if (!moveIngredient(ingredient, ingredient, ingredient == 0 ? primary : secondary)) return null; ingredient++; click = 0; return null; }
            if (!server(() -> slot(0, primary) && slot(1, secondary) && slot(2, ItemStack.EMPTY) && slot(3, ItemStack.EMPTY))) return null;
            if (++coldTicks < 25) return null;
            if ((boolean) call(mc.player.containerMenu, "isLit", new Class<?>[0])) throw new IllegalStateException("Unfuelled kiln is lit");
            milestone("native-unfuelled-inputs-retained"); phase = 3;
        } else if (phase == 3) {
            if (!moveIngredient(2, 2, fuel)) return null;
            startedCooking = server(() -> actor().serverLevel().getGameTime()); phase = 4;
        } else if (phase == 4) {
            if (!ItemStack.matches(mc.player.containerMenu.slots.get(3).getItem(), result)
                    || !server(() -> slot(0, ItemStack.EMPTY) && slot(1, ItemStack.EMPTY) && slot(2, fuel.copyWithCount(2)) && slot(3, result))) return null;
            row.addProperty("nativeElapsedTicksAfterFuelTransfer", server(() -> actor().serverLevel().getGameTime()) - startedCooking);
            milestone("native-fuel-two-inputs-single-output"); phase = 5;
        } else if (phase == 5) {
            if (!captured) return null;
            mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 3, 0, ClickType.QUICK_MOVE, mc.player); phase = 6;
        } else if (phase == 6) {
            if (!server(() -> slot(3, ItemStack.EMPTY)) || !inventory(List.of(result, pickaxe))) return null;
            mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 2, 0, ClickType.QUICK_MOVE, mc.player); phase = 7;
        } else if (phase == 7) {
            if (!server(() -> slot(2, ItemStack.EMPTY)) || !inventory(List.of(result, pickaxe, fuel.copyWithCount(2)))) return null;
            mc.player.closeContainer(); mc.player.getInventory().selected = 5; mc.getConnection().send(new ServerboundSetCarriedItemPacket(5)); phase = 8;
        } else if (phase == 8) {
            if (mc.player.containerMenu != mc.player.inventoryMenu || !hands(pickaxe)) return null;
            server(() -> {
                var level = actor().serverLevel(); var be = level.getBlockEntity(AT);
                if (be == null || !be.getClass().getName().equals("com.voxelutopia.ultramarine.world.block.entity.BrickKilnBlockEntity") || !level.getEntitiesOfClass(ItemEntity.class, area()).isEmpty()) throw new IllegalStateException("Kiln recovery station changed");
                if (!actor().hasCorrectToolForDrops(level.getBlockState(AT))) throw new IllegalStateException("Kiln recovery tool refused");
                if (!actor().gameMode.destroyBlock(AT)) throw new IllegalStateException("Native kiln break refused");
                recoveredPickaxe = actor().getMainHandItem().copy();
                var expected = pickaxe.copy(); expected.setDamageValue(1);
                if (!ItemStack.matches(recoveredPickaxe, expected)) throw new IllegalStateException("Kiln recovery tool/components changed");
                drops = List.copyOf(level.getEntitiesOfClass(ItemEntity.class, area()));
                if (drops.size() != 1 || !ItemStack.matches(drops.getFirst().getItem(), kiln)) throw new IllegalStateException("Unexpected native kiln recovery drops");
                actor().teleportTo(6.5, 83, .5); return true;
            }); phase = 9;
        } else if (phase == 9) {
            if (!inventory(List.of(result, recoveredPickaxe, fuel.copyWithCount(2))) || !server(() -> drops.stream().allMatch(ItemEntity::isRemoved))) return null;
            if (!ConstructionParticles.settled(ConstructionParticles.snapshot(mc, AT))) return null;
            row.add("nativeDropCustody", drops());
            server(() -> {
                if (!empty(AT) || !actor().serverLevel().getEntitiesOfClass(ItemEntity.class, area()).isEmpty()) throw new IllegalStateException("Kiln retained block/item custody");
                for (var p : List.of(AT.below(), PAD)) {
                    if (!actor().serverLevel().getBlockState(p).is(Blocks.SMOOTH_STONE) || actor().serverLevel().getBlockEntity(p) != null) throw new IllegalStateException("Kiln support changed");
                    actor().serverLevel().removeBlock(p, false);
                } return true;
            });
            var checks = new JsonObject();
            for (var key : List.of("native_menu_and_recipe", "unfuelled_refusal", "native_elapsed_processing", "both_inputs_consumed_once", "named_fuel_leftover_preserved", "result_and_kiln_recovered", "named_tool_one_durability", "station_particles_settled")) checks.addProperty(key, true);
            return checks;
        }
        return null;
    }

    private boolean moveIngredient(int inv, int destination, ItemStack expected) throws Exception {
        var menu = mc.player.containerMenu;
        if (click == 0) {
            int source = -1;
            for (var s : menu.slots) if (s instanceof net.neoforged.neoforge.items.SlotItemHandler h
                    && h.getItemHandler() instanceof net.neoforged.neoforge.items.wrapper.InvWrapper w
                    && w.getInv() == mc.player.getInventory() && h.getSlotIndex() == inv + 9) source = s.index;
            if (source < 0) throw new IllegalStateException("Native kiln player slot binding absent");
            if (!ItemStack.matches(menu.slots.get(source).getItem(), expected)) return false;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, source, 0, ClickType.PICKUP, mc.player); click = 1; return false;
        }
        if (click == 1) {
            if (!ItemStack.matches(menu.getCarried(), expected) || !server(() -> ItemStack.matches(actor().containerMenu.getCarried(), expected))) return false;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, destination, 0, ClickType.PICKUP, mc.player); click = 2; return false;
        }
        if (!menu.getCarried().isEmpty() || !server(() -> actor().containerMenu.getCarried().isEmpty())) return false;
        click = 0; return true;
    }
    private JsonObject state() throws Exception {
        var r = server(() -> {
            var v = new JsonObject(); v.addProperty("serverMenu", actor().containerMenu.getClass().getName()); v.addProperty("gameTime", actor().serverLevel().getGameTime());
            var a = new JsonArray(); for (var s : actor().getInventory().items) if (!s.isEmpty()) a.add(saved(s)); v.add("inventory", a);
            if (actor().containerMenu.getClass().getName().equals(MENU)) { var slots = new JsonArray(); for (int i = 0; i < 4; i++) slots.add(saved(actor().containerMenu.slots.get(i).getItem())); v.add("slots", slots); }
            var be = actor().serverLevel().getBlockEntity(AT); if (be != null) v.addProperty("nativeBlockEntity", be.saveWithFullMetadata(actor().serverLevel().registryAccess()).toString());
            return v;
        }); r.addProperty("clientMenu", mc.player.containerMenu.getClass().getName()); r.addProperty("clientCursor", saved(mc.player.containerMenu.getCarried())); return r;
    }
    private JsonArray drops() { var a = new JsonArray(); for (var e : drops) { var r = new JsonObject(); r.addProperty("uuid", e.getUUID().toString()); r.addProperty("removed", e.isRemoved()); r.addProperty("stack", saved(e.getItem())); a.add(r); } return a; }
    private boolean menu() throws Exception { return mc.player.containerMenu.getClass().getName().equals(MENU) && server(() -> actor().containerMenu.getClass().getName().equals(MENU) && actor().containerMenu.stillValid(actor())); }
    private boolean slot(int i, ItemStack expected) { return ItemStack.matches(actor().containerMenu.slots.get(i).getItem(), expected); }
    private boolean hands(ItemStack stack) throws Exception { return ItemStack.matches(mc.player.getMainHandItem(), stack) && server(() -> ItemStack.matches(actor().getMainHandItem(), stack)); }
    private boolean inventory(List<ItemStack> expected) throws Exception {
        return server(() -> {
            var actual = new java.util.ArrayList<ItemStack>(); for (var s : actor().getInventory().items) if (!s.isEmpty()) actual.add(s.copy());
            var target = new java.util.ArrayList<>(expected); if (phase >= 9) target.add(kiln);
            if (!actor().containerMenu.getCarried().isEmpty() || actual.size() != target.size()) return false;
            for (var s : target) { int found = -1; for (int i = 0; i < actual.size(); i++) if (ItemStack.matches(actual.get(i), s)) { found = i; break; } if (found < 0) return false; actual.remove(found); } return true;
        });
    }
    private boolean use(BlockPos expected, Vec3 target) {
        var d = target.subtract(mc.player.getEyePosition()); mc.player.setYRot((float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90)); mc.player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        var hit = mc.player.pick(5, 1, false);
        if (!(hit instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK || !b.getBlockPos().equals(expected)) return false;
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, b); return true;
    }
    private void milestone(String id) { milestones.add(id); }
    private String saved(ItemStack stack) { return stack.isEmpty() ? "empty" : stack.save(mc.level.registryAccess()).toString(); }
    private boolean empty(BlockPos p) { var l = actor().serverLevel(); var c = dev.tazer.offgrid.world.Cells.get(l, p); return l.getBlockState(p).isAir() && l.getBlockEntity(p) == null && (c == null || c.isEmpty()); }
    private AABB area() { return new AABB(AT).inflate(2); }
    private ServerPlayer actor() { return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()); }
    private <T> T server(Supplier<T> task) throws Exception { access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return task.get(); }).get(5, TimeUnit.SECONDS); }
    private static ItemStack item(String id) { var s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id))); if (s.isEmpty()) throw new IllegalStateException("Required kiln item absent: " + id); return s; }
}
