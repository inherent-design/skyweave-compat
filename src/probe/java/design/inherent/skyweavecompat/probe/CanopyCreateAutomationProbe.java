/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** Placed native basin transaction; no kinetic timing, actual mixer ticks, or connected UI claim. */
final class CanopyCreateAutomationProbe {
    static JsonObject run(MinecraftServer server) throws Exception {
        var report = new JsonObject(); var rows = new JsonArray(); report.add("cases", rows);
        var level = server.overworld(); var pos = new BlockPos(48, 80, 0);
        var basinType = Class.forName("com.simibubi.create.content.processing.basin.BasinBlockEntity");
        var basinRecipe = Class.forName("com.simibubi.create.content.processing.basin.BasinRecipe");
        var mixerType = Class.forName("com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity");
        var eligible = mixerType.getDeclaredMethod("matchStaticFilters", RecipeHolder.class); eligible.setAccessible(true);
        var apply = basinRecipe.getMethod("apply", basinType, Recipe.class);
        var holder = server.getRecipeManager().byKey(ResourceLocation.parse("skyweave_compat:canopy_upgrade")).orElseThrow();
        var basinBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:basin"));
        var mixerBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_mixer"));
        check(basinBlock != net.minecraft.world.level.block.Blocks.AIR && mixerBlock != net.minecraft.world.level.block.Blocks.AIR, "Missing native Create blocks");
        level.setBlockAndUpdate(pos.above(2), mixerBlock.defaultBlockState());
        var mixer = level.getBlockEntity(pos.above(2)); check(mixerType.isInstance(mixer), "Native mixer not placed");
        check((Boolean) eligible.invoke(mixer, holder), "Native mixer does not select the canopy recipe");
        report.addProperty("nativeMixerStaticFilter", true);
        boolean expectedExact = System.getProperty("neighbors.probe.canopyCreateAutomation").equals("repaired");
        for (boolean named : List.of(false, true)) {
            level.removeBlock(pos, false); level.setBlockAndUpdate(pos, basinBlock.defaultBlockState());
            var basin = level.getBlockEntity(pos); check(basinType.isInstance(basin), "Native basin not placed");
            var input = (IItemHandlerModifiable) basinType.getMethod("getInputInventory").invoke(basin);
            var output = (IItemHandlerModifiable) basinType.getMethod("getOutputInventory").invoke(basin);
            var canopy = item(named ? "parachutist:red_parachute" : "parachutist:parachute");
            var blank = item("travelersbackpack:blank_upgrade"); blank.setCount(3);
            if (named) {
                canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained red canopy"));
                blank.set(DataComponents.CUSTOM_NAME, Component.literal("Retained blank"));
            }
            input.setStackInSlot(0, canopy.copy()); input.setStackInSlot(1, blank.copy());
            check(ItemStack.matches(input.getStackInSlot(0), canopy) && ItemStack.matches(input.getStackInSlot(1), blank), "Native basin arrangement changed inputs");
            check((Boolean) apply.invoke(null, basin, holder.value()), "Original native basin refused recipe");
            check(input.getStackInSlot(0).isEmpty() && ItemStack.matches(input.getStackInSlot(1), blank.copyWithCount(2)), "Native basin ingredient debit differs");
            var actual = new java.util.ArrayList<ItemStack>();
            for (int i = 0; i < output.getSlots(); i++) if (!output.getStackInSlot(i).isEmpty()) actual.add(output.getStackInSlot(i).copy());
            check(actual.size() == 1 && actual.getFirst().is(CanopyModule.item()), "Native basin output cardinality/item");
            var result = actual.getFirst(); var exact = ItemStack.matches(result, CanopyModule.create(canopy, blank));
            var row = new JsonObject(); row.addProperty("case", named ? "named-red-canopy-and-blank" : "plain-control");
            row.addProperty("exactComponents", exact); row.addProperty("sourceCanopy", BuiltInRegistries.ITEM.getKey(canopy.getItem()).toString());
            row.addProperty("outputCanopy", BuiltInRegistries.ITEM.getKey(CanopyModule.canopy(result).getItem()).toString());
            row.addProperty("canopyNamePreserved", ItemStack.matches(CanopyModule.canopy(result), canopy));
            row.addProperty("blankNamePreserved", ItemStack.matches(CanopyModule.blank(result), blank.copyWithCount(1))); rows.add(row);
            check(exact == (!named || expectedExact), "Native basin component outcome differs from selected control");
        }
        // Native output-capacity refusal must not debit either named source.
        level.removeBlock(pos, false); level.setBlockAndUpdate(pos, basinBlock.defaultBlockState());
        var fullBasin = level.getBlockEntity(pos);
        var fullInput = (IItemHandlerModifiable) basinType.getMethod("getInputInventory").invoke(fullBasin);
        var fullOutput = (IItemHandlerModifiable) basinType.getMethod("getOutputInventory").invoke(fullBasin);
        var red = item("parachutist:red_parachute"); red.set(DataComponents.CUSTOM_NAME, Component.literal("Full-output canopy"));
        var namedBlank = item("travelersbackpack:blank_upgrade"); namedBlank.set(DataComponents.CUSTOM_NAME, Component.literal("Full-output blank"));
        fullInput.setStackInSlot(0, red.copy()); fullInput.setStackInSlot(1, namedBlank.copy());
        for (int i = 0; i < fullOutput.getSlots(); i++) fullOutput.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        check(!(Boolean) apply.invoke(null, fullBasin, holder.value()), "Full native basin unexpectedly processed");
        check(ItemStack.matches(fullInput.getStackInSlot(0), red) && ItemStack.matches(fullInput.getStackInSlot(1), namedBlank), "Full output consumed named inputs");
        report.addProperty("fullOutputRefusesWithoutDebit", true);

        // The wrapper must leave a different native shapeless recipe's result and debit unchanged.
        level.removeBlock(pos, false); level.setBlockAndUpdate(pos, basinBlock.defaultBlockState());
        var foreignBasin = level.getBlockEntity(pos);
        var foreignInput = (IItemHandlerModifiable) basinType.getMethod("getInputInventory").invoke(foreignBasin);
        var foreignOutput = (IItemHandlerModifiable) basinType.getMethod("getOutputInventory").invoke(foreignBasin);
        var foreign = server.getRecipeManager().byKey(ResourceLocation.parse("minecraft:fire_charge")).orElseThrow();
        check((Boolean) eligible.invoke(mixer, foreign), "Native foreign control not admitted by mixer");
        for (int i = 0; i < foreign.value().getIngredients().size(); i++) foreignInput.setStackInSlot(i, foreign.value().getIngredients().get(i).getItems()[0].copyWithCount(1));
        check((Boolean) apply.invoke(null, foreignBasin, foreign.value()), "Native foreign control refused");
        var found = new java.util.ArrayList<ItemStack>();
        for (int i = 0; i < foreignOutput.getSlots(); i++) if (!foreignOutput.getStackInSlot(i).isEmpty()) found.add(foreignOutput.getStackInSlot(i));
        check(found.size() == 1 && ItemStack.matches(found.getFirst(), foreign.value().getResultItem(server.registryAccess())), "Foreign recipe result changed");
        for (int i = 0; i < foreignInput.getSlots(); i++) check(foreignInput.getStackInSlot(i).isEmpty(), "Foreign recipe debit changed");
        report.addProperty("nativeFireChargeUnchanged", true);
        if (!System.getProperty("neighbors.probe.canopyCreateRemainder", "").isEmpty())
            report.add("nativeMechanicalRemainder", mechanicalRemainder(server));
        report.addProperty("passed", true); report.addProperty("expectedRepaired", expectedExact);
        report.addProperty("scope", "Native mixer static recipe eligibility plus placed BasinRecipe.apply and exact inventory debit/output. Arranged inputs, not actual powered mixer ticking or player clicks.");
        return report;
    }
    private static JsonObject mechanicalRemainder(MinecraftServer server) throws Exception {
        boolean repaired = System.getProperty("neighbors.probe.canopyCreateRemainder").equals("repaired");
        var canopy = item("parachutist:red_parachute"); canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Mechanical canopy"));
        var blank = item("travelersbackpack:blank_upgrade"); blank.set(DataComponents.CUSTOM_NAME, Component.literal("Mechanical blank"));
        var module = CanopyModule.create(canopy, blank); var before = module.copy();
        var grouped = Class.forName("com.simibubi.create.content.kinetics.crafter.RecipeGridHandler$GroupedItems");
        var grid = grouped.getConstructor(ItemStack.class).newInstance(module.copy());
        var result = (ItemStack) Class.forName("com.simibubi.create.content.kinetics.crafter.RecipeGridHandler")
                .getMethod("tryToApplyRecipe", net.minecraft.world.level.Level.class, grouped).invoke(null, server.overworld(), grid);
        check(ItemStack.matches(result, blank), "Original mechanical crafter blank result changed");
        var collector = Class.forName("com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlockEntity")
                .getDeclaredMethod("lambda$tick$2", List.class, ItemStack.class); collector.setAccessible(true);
        var remainders = new java.util.ArrayList<ItemStack>();
        collector.invoke(null, remainders, module);
        check(module.hasCraftingRemainingItem() == repaired, "Native module remainder declaration differs");
        check(repaired ? remainders.size() == 1 && ItemStack.matches(remainders.getFirst(), canopy) : remainders.isEmpty(), "Native mechanical crafter canopy remainder differs");
        check(ItemStack.matches(module, before), "Native remainder query mutated source module");
        var returned = module.getCraftingRemainingItem();
        check(repaired ? ItemStack.matches(returned, canopy) : returned.isEmpty(), "Native item remainder differs");
        if (repaired) {
            returned.set(DataComponents.CUSTOM_NAME, Component.literal("Changed returned copy"));
            check(ItemStack.matches(module, before) && ItemStack.matches(CanopyModule.canopy(module), canopy), "Returned remainder aliases stored payload");
        }
        check(!new ItemStack(CanopyModule.item()).hasCraftingRemainingItem(), "Malformed module exposed a remainder");
        var ordinary = new java.util.ArrayList<ItemStack>();
        collector.invoke(null, ordinary, new ItemStack(Items.WATER_BUCKET)); collector.invoke(null, ordinary, new ItemStack(Items.STONE));
        check(ordinary.size() == 1 && ItemStack.matches(ordinary.getFirst(), new ItemStack(Items.BUCKET)), "Foreign item remainder behavior changed");
        var row = new JsonObject(); row.addProperty("nativeBlankResultExact", true); row.addProperty("nativeCanopyRemainder", repaired);
        row.addProperty("sourceUnchanged", true); row.addProperty("foreignBucketAndStoneUnchanged", true);
        row.addProperty("scope", "Original RecipeGridHandler.tryToApplyRecipe plus actual Create tick item-remainder collector; not a powered machine chain or export timing");
        return row;
    }
    private static ItemStack item(String name) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(name)); check(item != Items.AIR, "Missing native item " + name); return new ItemStack(item); }
    private static void check(boolean condition, String reason) { if (!condition) throw new AssertionError(reason); }
}
