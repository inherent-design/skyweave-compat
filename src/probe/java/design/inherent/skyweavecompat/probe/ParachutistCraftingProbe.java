/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/** Original loaded recipe matching/assembly; no inventory, progress or reward writes. */
final class ParachutistCraftingProbe {
    static JsonObject run(MinecraftServer server) {
        check(server.isSameThread(), "Crafting kernel left its server owner");
        var out = new JsonObject(); var rows = new JsonArray();
        var wing = assemble(server, "parachutist:wingsuit", CraftingInput.of(3, 3, List.of(
                item(Items.LEATHER), ItemStack.EMPTY, item(Items.LEATHER),
                item(Items.STRING), item(Items.LEATHER), item(Items.STRING),
                item(Items.LEATHER), item(Items.IRON_INGOT), item(Items.LEATHER))), rows);
        check(wing.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:wingsuit"))) && wing.getCount() == 1, "Native wingsuit acquisition result differs");
        if (Boolean.getBoolean("neighbors.probe.parachutistCanopyProgression")) {
            var coupling = BuiltInRegistries.ITEM.get(ResourceLocation.parse("simulated:rope_coupling"));
            check(coupling != Items.AIR, "Actual Simulated coupling is unavailable");
            for (var wool : List.of(Items.WHITE_WOOL, Items.RED_WOOL)) {
                var assembly = assemble(server, "parachutist:parachute", CraftingInput.of(3, 3, List.of(
                        item(wool), item(wool), item(wool),
                        item(Items.CHAIN), item(Items.LEATHER), item(Items.CHAIN),
                        item(coupling), ItemStack.EMPTY, item(coupling))), rows);
                check(assembly.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachute")))
                        && assembly.getCount() == 1 && !com.diggydwarff.parachutist.FabricData.painted(assembly),
                        "Assembly acquisition inherited ingredient color or changed its native neutral output");
            }
        }
        var altimeter = assemble(server, "parachutist:handheld_altimeter", CraftingInput.of(3, 3, List.of(
                ItemStack.EMPTY, item(Items.GOLD_INGOT), ItemStack.EMPTY,
                item(Items.GOLD_INGOT), item(Items.COMPASS), item(Items.GOLD_INGOT),
                ItemStack.EMPTY, item(Items.REDSTONE), ItemStack.EMPTY)), rows);
        check(altimeter.getItem() instanceof com.diggydwarff.parachutist.HandheldAltimeterItem, "Retained altimeter result differs");
        var goggles = assemble(server, "parachutist:parachutist_goggles", CraftingInput.of(3, 3, List.of(
                item(Items.IRON_NUGGET), item(Items.LEATHER), item(Items.IRON_NUGGET),
                item(Items.GLASS), ItemStack.EMPTY, item(Items.GLASS),
                ItemStack.EMPTY, item(Items.STRING), ItemStack.EMPTY)), rows);
        check(goggles.is(BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachutist_goggles"))), "Retained goggles result differs");
        int variants = 0;
        for (var item : BuiltInRegistries.ITEM) if (item instanceof com.diggydwarff.parachutist.WingsuitItem) {
            var named = item.getDefaultInstance(); named.setDamageValue(37);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Native recipe input"));
            var data = new net.minecraft.nbt.CompoundTag(); data.putString("e0_fixture", "retained");
            named.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(data));
            var painted = assemble(server, "parachutist:fabric_pattern", CraftingInput.of(2, 1, List.of(named, item(Items.RED_DYE))), rows);
            check(painted.is(item) && painted.getCount() == 1 && painted.getDamageValue() == 37
                    && painted.getHoverName().equals(named.getHoverName()), "Native coloring changed item/name/wear");
            check(com.diggydwarff.parachutist.FabricData.painted(painted)
                    && painted.get(DataComponents.CUSTOM_DATA).copyTag().getString("e0_fixture").equals("retained"), "Native coloring lost custom input data or pattern");
            var a = item.getDefaultInstance(); var b = item.getDefaultInstance();
            a.setDamageValue(700); b.setDamageValue(700);
            var repaired = assemble(server, "minecraft:repair_item", CraftingInput.of(2, 1, List.of(a, b)), rows);
            check(repaired.is(item) && repaired.getCount() == 1 && repaired.getDamageValue() < 700, "Native repair no longer restores suit durability");
            variants++;
        }
        check(variants == 17, "Native color/repair family differs");
        out.add("recipes", rows); out.addProperty("variants", variants);
        out.addProperty("scope", "Original server RecipeManager selection, matches and assemble on copied crafting inputs; no menu click, ingredient debit, connected acquisition, quest progress or reward claim proof");
        out.addProperty("passed", true); return out;
    }

    private static ItemStack assemble(MinecraftServer server, String expected, CraftingInput input, JsonArray rows) {
        var before = input.items().stream().map(ItemStack::copy).toList();
        var holder = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow();
        check(holder.id().equals(ResourceLocation.parse(expected)), "Unexpected native recipe winner: " + holder.id() + " expected " + expected);
        check(holder.value().matches(input, server.overworld()), "Selected original recipe refused its input");
        var output = holder.value().assemble(input, server.registryAccess());
        check(!output.isEmpty(), "Native recipe assembled no result");
        for (int i = 0; i < before.size(); i++) check(ItemStack.matches(before.get(i), input.getItem(i)), "Native matching/assembly mutated input");
        var row = new JsonObject(); row.addProperty("recipe", holder.id().toString());
        row.addProperty("output", BuiltInRegistries.ITEM.getKey(output.getItem()).toString());
        row.addProperty("count", output.getCount()); row.addProperty("damage", output.getDamageValue()); rows.add(row);
        return output;
    }
    private static ItemStack item(Item item) { return item.getDefaultInstance(); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
