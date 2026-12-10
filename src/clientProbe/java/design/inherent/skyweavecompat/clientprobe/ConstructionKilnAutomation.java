package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** Unpaid station setup; native registered sided handlers and real processing ticks. */
final class ConstructionKilnAutomation {
    private static final BlockPos AT = new BlockPos(6, 83, 0);
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final boolean components;
    private final boolean expectGuard;
    private final JsonArray recovered = new JsonArray();
    private IItemHandler ingredients, fuel, result;
    private ItemStack primary, secondary, product, coal;
    private long start;
    private int phase;

    ConstructionKilnAutomation(Minecraft mc, ConstructionChiselJourney.AccessCheck access, boolean components, boolean expectGuard) throws Exception {
        this.mc = mc; this.access = access; this.components = components; this.expectGuard = expectGuard;
        server(() -> {
            var level = mc.getSingleplayerServer().overworld();
            var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (!actor.getInventory().isEmpty() || !actor.containerMenu.getCarried().isEmpty()
                    || !level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(2)).isEmpty()) throw new IllegalStateException("Unexpected automation custody baseline");
            for (var p : List.of(AT, AT.below())) {
                var cells = dev.tazer.offgrid.world.Cells.get(level, p);
                if (!level.getBlockState(p).isAir() || level.getBlockEntity(p) != null || (cells != null && !cells.isEmpty())) throw new IllegalStateException("Automation station occupied: " + p);
            }
            level.setBlockAndUpdate(AT.below(), Blocks.SMOOTH_STONE.defaultBlockState());
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ultramarine:brick_kiln"));
            if (block == Blocks.AIR) throw new IllegalStateException("Native kiln absent");
            level.setBlockAndUpdate(AT, block.defaultBlockState());
            var be = level.getBlockEntity(AT);
            if (be == null || !be.getClass().getName().equals("com.voxelutopia.ultramarine.world.block.entity.BrickKilnBlockEntity")) throw new IllegalStateException("Wrong kiln owner");
            ingredients = level.getCapability(Capabilities.ItemHandler.BLOCK, AT, Direction.NORTH);
            fuel = level.getCapability(Capabilities.ItemHandler.BLOCK, AT, Direction.UP);
            result = level.getCapability(Capabilities.ItemHandler.BLOCK, AT, Direction.DOWN);
            if (ingredients == null || ingredients.getSlots() != 2 || fuel == null || fuel.getSlots() != 1 || result == null || result.getSlots() != 1
                    || level.getCapability(Capabilities.ItemHandler.BLOCK, AT, null) != null) throw new IllegalStateException("Native side capability contract changed");
            for (var side : List.of(Direction.EAST, Direction.SOUTH, Direction.WEST))
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, AT, side) != ingredients) throw new IllegalStateException("Horizontal capability identity changed");
            primary = item("ultramarine:unfired_roof_tile", components ? 1 : 2);
            secondary = item("ultramarine:black_dye_powder", components ? 1 : 2);
            coal = new ItemStack(Items.COAL, 2);
            coal.set(DataComponents.CUSTOM_NAME, Component.literal("construction-automation-fuel"));
            product = item("ultramarine:black_roof_tile", components ? 63 : 64);
            if (components) product.set(DataComponents.CUSTOM_NAME, Component.literal("construction-existing-output"));
            var invalid = new ItemStack(Items.DIAMOND);
            if (!ItemStack.matches(fuel.insertItem(0, invalid.copy(), false), invalid) || !fuel.getStackInSlot(0).isEmpty()
                    || !ItemStack.matches(result.insertItem(0, primary.copy(), false), primary)) throw new IllegalStateException("Wrong-slot insertion did not refuse unchanged");
            if (!ingredients.insertItem(0, primary.copy(), true).isEmpty() || !ingredients.getStackInSlot(0).isEmpty()) throw new IllegalStateException("Simulated insertion mutated state");
            // Output seeding is an explicit fixture operation, never claimed as automated insertion.
            ((IItemHandlerModifiable) result).setStackInSlot(0, product.copy());
            if (!ingredients.insertItem(0, primary.copy(), false).isEmpty() || !ingredients.insertItem(1, secondary.copy(), false).isEmpty()
                    || !fuel.insertItem(0, coal.copy(), false).isEmpty()) throw new IllegalStateException("Native sided input insertion refused");
            start = level.getGameTime(); return null;
        });
    }

    int phase() { return phase; }

    JsonObject tick(JsonObject row) throws Exception {
        access.check();
        row.addProperty("automationPhase", phase);
        row.add("automationState", server(() -> {
            var o = new JsonObject(); o.addProperty("gameTime", mc.getSingleplayerServer().overworld().getGameTime());
            var a = new JsonArray(); for (var h : List.of(ingredients, fuel, result)) for (int i = 0; i < h.getSlots(); i++) a.add(saved(h.getStackInSlot(i)));
            o.add("nativeHandlerStacks", a); return o;
        }));
        long elapsed = server(() -> mc.getSingleplayerServer().overworld().getGameTime()) - start;
        if (elapsed < 45) return null;
        if (phase == 0 && !components) {
            server(() -> {
                require(ingredients, 0, primary); require(ingredients, 1, secondary); require(fuel, 0, coal); require(result, 0, product);
                take(result, 0, product.copyWithCount(1)); return null;
            });
            phase = 1; start = server(() -> mc.getSingleplayerServer().overworld().getGameTime()); return null;
        }
        final boolean equivalent = server(() -> {
            if (components && expectGuard) {
                require(ingredients, 0, primary); require(ingredients, 1, secondary); require(fuel, 0, coal); require(result, 0, product);
            } else if (components) {
                // Observe the native outcome; do not manufacture a passing component-equivalence check.
                require(ingredients, 0, ItemStack.EMPTY); require(ingredients, 1, ItemStack.EMPTY); require(fuel, 0, coal.copyWithCount(1));
                require(result, 0, product.copyWithCount(64));
            } else {
                require(ingredients, 0, primary.copyWithCount(1)); require(ingredients, 1, secondary.copyWithCount(1));
                require(fuel, 0, coal.copyWithCount(1)); require(result, 0, product);
            }
            boolean equal = !components || expectGuard || ItemStack.isSameItemSameComponents(result.getStackInSlot(0), item("ultramarine:black_roof_tile", 1));
            for (var h : List.of(ingredients, fuel, result)) for (int i = 0; i < h.getSlots(); i++) {
                var stack = h.getStackInSlot(i).copy(); if (!stack.isEmpty()) take(h, i, stack);
            }
            var level = mc.getSingleplayerServer().overworld();
            if (!level.getBlockState(AT).is(BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ultramarine:brick_kiln")))
                    || !level.getBlockState(AT.below()).is(Blocks.SMOOTH_STONE) || level.getBlockEntity(AT.below()) != null) throw new IllegalStateException("Automation station changed before retirement");
            level.removeBlock(AT, false); level.removeBlock(AT.below(), false); return equal;
        });
        row.add("nativeExtractedCustody", recovered); row.addProperty("unpaidFixtureSeed", true);
        row.addProperty("expectedComponentGuard", expectGuard);
        var checks = new JsonObject();
        checks.addProperty("registered_sided_handlers", true); checks.addProperty("simulation_and_wrong_item_refusal", true);
        checks.addProperty("full_output_preserves_inputs", !components); checks.addProperty("one_space_one_recipe", !components);
        if (components) { checks.remove("full_output_preserves_inputs"); checks.remove("one_space_one_recipe"); }
        if (components && expectGuard) checks.addProperty("incompatible_output_preserves_inputs_and_fuel", true);
        checks.addProperty("output_component_equivalence", equivalent); checks.addProperty("exact_extraction_before_fixture_retirement", true);
        return checks;
    }

    private void take(IItemHandler h, int slot, ItemStack expected) {
        var actual = h.extractItem(slot, expected.getCount(), false);
        if (!ItemStack.matches(actual, expected)) throw new IllegalStateException("Native extraction changed custody");
        recovered.add(saved(actual));
        var inventory = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()).getInventory();
        if (!inventory.add(actual)) throw new IllegalStateException("Recovered automation stack did not fit owned actor inventory");
    }
    private static void require(IItemHandler h, int slot, ItemStack expected) {
        if (!ItemStack.matches(h.getStackInSlot(slot), expected)) throw new IllegalStateException("Unexpected native kiln stack at slot " + slot);
    }
    private String saved(ItemStack s) { return s.isEmpty() ? "empty" : s.save(mc.getSingleplayerServer().registryAccess()).toString(); }
    private <T> T server(Supplier<T> task) throws Exception {
        access.check(); return mc.getSingleplayerServer().submit(() -> { try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); } return task.get(); }).get(5, TimeUnit.SECONDS);
    }
    private static ItemStack item(String id, int count) {
        var s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), count);
        if (s.isEmpty()) throw new IllegalStateException("Required automation item absent: " + id); return s;
    }
}
