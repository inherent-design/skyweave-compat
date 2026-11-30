/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** Native metadata, codec and actual dynamic custody; EMI's installed dispatch is inspected separately. */
final class CanopyRecipeProbe {
    static JsonObject run(MinecraftServer server, JsonObject parent) throws Exception {
        var out = new JsonObject(); out.addProperty("passed", false); parent.add("canopyRecipes", out);
        var combine = recipe(server, "canopy_upgrade");
        var recover = recipe(server, "canopy_upgrade_dismantle");
        check(combine instanceof ShapelessRecipe && recover instanceof ShapelessRecipe, "Not discoverable through EMI's native shapeless handler");
        check(combine.getIngredients().size() == 2 && recover.getIngredients().size() == 1, "Missing viewer ingredients");
        check(combine.getIngredients().getFirst().getItems().length == 17 && recover.getIngredients().getFirst().getItems().length == 17,
                "Viewer input variants missing from combine/recovery");
        for (var example : recover.getIngredients().getFirst().getItems()) {
            var input = CraftingInput.of(1, 1, List.of(example));
            check(!CanopyModule.canopy(example).isEmpty() && ItemStack.matches(recover.getRemainingItems(input).getFirst(), CanopyModule.canopy(example)),
                    "Recovery display lost exact canopy remainder");
        }
        var shown = combine.getResultItem(server.registryAccess());
        check(shown.is(CanopyModule.item()) && !CanopyModule.canopy(shown).isEmpty() && !CanopyModule.blank(shown).isEmpty(), "Display module has invalid custody payload");
        check(recover.getIngredients().getFirst().test(shown), "Module usage cannot find recovery recipe");
        var blank = item("travelersbackpack:blank_upgrade");
        blank.set(DataComponents.CUSTOM_NAME, Component.literal("Retained blank"));
        check(combine.getIngredients().get(1).test(blank), "Blank usage cannot find combination recipe");
        int checked = 0;
        for (String name : java.util.stream.Stream.concat(java.util.stream.Stream.of("parachute"), java.util.Arrays.stream(DyeColor.values()).map(color -> color.getName() + "_parachute")).toList()) {
            var canopy = item("parachutist:" + name);
            canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained " + name));
            canopy.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(net.minecraft.nbt.TagParser.parseTag("{fixture:1}")));
            check(combine.getIngredients().getFirst().test(canopy), "Canopy usage is missing " + name);
            var input = CraftingInput.of(2, 1, List.of(canopy, blank));
            check(combine.matches(input, server.overworld()), "Real combination refused " + name);
            var module = combine.assemble(input, server.registryAccess());
            check(ItemStack.matches(CanopyModule.canopy(module), canopy) && ItemStack.matches(CanopyModule.blank(module), blank), "Combination lost components");
            var reverse = CraftingInput.of(1, 1, List.of(module));
            check(recover.matches(reverse, server.overworld()), "Real recovery refused");
            check(ItemStack.matches(recover.assemble(reverse, server.registryAccess()), blank) && ItemStack.matches(recover.getRemainingItems(reverse).getFirst(), canopy), "Recovery lost components");
            check(ItemStack.matches(input.getItem(0), canopy) && ItemStack.matches(input.getItem(1), blank), "Recipe mutated caller");
            checked++;
        }
        check(!recover.matches(CraftingInput.of(1, 1, List.of(new ItemStack(CanopyModule.item()))), server.overworld()), "Malformed module was consumed");
        check(!combine.matches(CraftingInput.of(2, 1, List.of(blank, new ItemStack(Items.DIRT))), server.overworld()), "Invalid ingredient accepted");
        for (var serializer : List.of(CanopyModule.COMBINE.get(), CanopyModule.DISMANTLE.get())) {
            var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), server.registryAccess());
            try {
                var before = serializer == CanopyModule.COMBINE.get() ? combine : recover;
                serializer.streamCodec().encode(buffer, (design.inherent.skyweavecompat.parachutist.CanopyModuleRecipe) before);
                var after = serializer.streamCodec().decode(buffer);
                check(after instanceof ShapelessRecipe && !after.getIngredients().isEmpty()
                        && ItemStack.matches(after.getResultItem(server.registryAccess()), before.getResultItem(server.registryAccess())), "Client recipe sync lost metadata");
            } finally { buffer.release(); }
        }
        out.addProperty("variants", checked); out.addProperty("nativeSyncCodecs", 2);
        CanopyCraftingProbe.runModules(server, out);
        CanopyAutomationProbe.run(server, out);
        out.addProperty("passed", true);
        out.addProperty("scope", "Actual server RecipeManager, all17 ingredient choices, dynamic assembly/recovery, negative inputs, original serializer network roundtrip; not a rendered EMI client/GUI check");
        return out;
    }
    private static CraftingRecipe recipe(MinecraftServer server, String name) { return (CraftingRecipe) server.getRecipeManager().byKey(ResourceLocation.parse("skyweave_compat:" + name)).orElseThrow().value(); }
    private static ItemStack item(String id) { var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); check(item != Items.AIR, "Missing ingredient " + id); return new ItemStack(item); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
