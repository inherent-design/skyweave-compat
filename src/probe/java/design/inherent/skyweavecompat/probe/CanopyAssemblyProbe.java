/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.diggydwarff.parachutist.*;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

/** Original recipe/capability/source kernels on an owned server, not input/flight/transport proof. */
final class CanopyAssemblyProbe {
    static JsonObject run(MinecraftServer server) {
        check(server.isSameThread(), "Assembly kernel left its server owner");
        check(OptionalIntegrations.enabled(Feature.PARACHUTIST_EQUIPMENT), "Actual equipment policy inactive");
        var out = new JsonObject(); var cases = new JsonArray();
        out.add("entityTagBindings", CuriosEntityProbe.run(server));
        var player = FakePlayerFactory.getMinecraft(server.overworld());
        var inventory = CuriosApi.getCuriosInventory(player).orElseThrow();
        var body = inventory.getStacksHandler("body").orElseThrow().getStacks();
        var back = inventory.getStacksHandler("back").orElseThrow().getStacks();
        body.setStackInSlot(0, ItemStack.EMPTY); back.setStackInSlot(0, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        ItemStack lastRig = ItemStack.EMPTY;
        var variants = new ArrayList<String>(); variants.add("");
        for (var color : DyeColor.values()) variants.add(color.getName() + "_");
        for (var variant : variants) {
            var suit = nativeItem(variant + "wingsuit");
            suit.setDamageValue(37); suit.set(DataComponents.CUSTOM_NAME, Component.literal("Retained suit " + variant));
            var canopy = nativeItem(variant + "parachute");
            canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained canopy " + variant));
            var paintedWing = craft(server, CraftingInput.of(3, 1, List.of(suit, new ItemStack(Items.RED_DYE), new ItemStack(Items.BLUE_DYE))));
            var paintedCanopy = craft(server, CraftingInput.of(3, 1, List.of(canopy, new ItemStack(Items.YELLOW_DYE), new ItemStack(Items.GREEN_DYE))));
            check(FabricData.painted(paintedWing) && FabricData.painted(paintedCanopy), "Native pattern not retained");
            var shownName = paintedCanopy.getItem().getName(paintedCanopy);
            check(shownName.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents name
                    && name.getKey().equals("item.skyweave_compat.patterned_canopy_assembly"), "Patterned assembly keeps an obsolete flat-color name");
            var nativeFabricLines = new ArrayList<Component>(); FabricData.tooltip(paintedCanopy, nativeFabricLines);
            var actualLines = new ArrayList<Component>(); var sentinel = Component.literal("Retained caller line"); actualLines.add(sentinel);
            paintedCanopy.getItem().appendHoverText(paintedCanopy, Item.TooltipContext.EMPTY, actualLines, TooltipFlag.NORMAL);
            check(actualLines.size() == nativeFabricLines.size() + 2 && actualLines.getFirst().equals(sentinel)
                    && actualLines.subList(1, 1 + nativeFabricLines.size()).equals(nativeFabricLines), "Assembly tooltip changed original fabric values or kept obsolete native actions");
            var hint = actualLines.getLast().getContents();
            String expectedHint = OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK)
                    ? "skyweave_compat.parachutist.assembly_routes" : "skyweave_compat.parachutist.assembly_rig";
            check(hint instanceof net.minecraft.network.chat.contents.TranslatableContents text && text.getKey().equals(expectedHint), "Assembly tooltip gives unavailable or direct-Use instructions");
            var rigInput = CraftingInput.of(2, 1, List.of(paintedWing, paintedCanopy));
            var rig = craft(server, rigInput);
            check(rig.getDamageValue() == 37 && rig.getHoverName().equals(suit.getHoverName()), "Rig altered suit custody");
            check(ItemStack.matches(WingsuitRig.parachute(rig), paintedCanopy), "Rig lost actual canopy components");
            var recolored = craft(server, CraftingInput.of(2, 1, List.of(rig, new ItemStack(Items.PURPLE_DYE))));
            check(ItemStack.matches(WingsuitRig.parachute(recolored), paintedCanopy), "Rig dye changed nested canopy");
            check(recolored.getDamageValue() == 37 && recolored.getHoverName().equals(suit.getHoverName()), "Rig dye changed wear/name");
            var recoverInput = CraftingInput.of(1, 1, List.of(rig));
            var recipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, recoverInput, server.overworld()).orElseThrow();
            var recovered = craft(server, recoverInput);
            var remainder = recipe.value().getRemainingItems(recoverInput);
            check(ItemStack.matches(recovered, paintedWing) && ItemStack.matches(remainder.get(0), paintedCanopy), "Dismantling lost or changed source components");
            check(!canopy.canEquip(EquipmentSlot.CHEST, player), "Standalone vanilla canopy admission remains");
            check(!canopy.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    ResourceLocation.parse("curios:back"))), "Loaded server-data tag still admits standalone canopy");
            if (!variant.isEmpty()) check(server.getRecipeManager().byKey(ResourceLocation.parse("parachutist:" + variant + "parachute")).isEmpty(),
                    "Old static color recipe still shadows native fabric dyeing");
            var curio = CuriosApi.getCurio(canopy).orElseThrow();
            check(!curio.canEquip(new SlotContext("back", player, 0, false, true))
                    && !curio.canEquipFromUse(null), "Standalone accessory/Use canopy admission remains");
            body.setStackInSlot(0, paintedWing.copy()); player.setItemInHand(InteractionHand.MAIN_HAND, canopy.copy());
            var beforeHand = player.getMainHandItem().copy();
            check(canopy.getItem().use(server.overworld(), player, InteractionHand.MAIN_HAND).getResult() == InteractionResult.PASS,
                    "Crafting ingredient steals ordinary Use");
            check(ItemStack.matches(player.getMainHandItem(), beforeHand) && !WingsuitRig.loaded(body.getStackInSlot(0)), "Direct ingredient Use attached or debited");
            body.setStackInSlot(0, rig.copy()); player.setItemSlot(EquipmentSlot.CHEST, canopy.copy()); back.setStackInSlot(0, canopy.copy());
            check(ItemStack.matches(ParachuteState.equipped(player), paintedCanopy), "Standalone stack outranked attached source");
            var exhausted = rig.copy(); exhausted.setDamageValue(exhausted.getMaxDamage() - 1); body.setStackInSlot(0, exhausted);
            check(!WingsuitState.usable(player) && ItemStack.matches(ParachuteState.equipped(player), paintedCanopy), "Exhausted suit lost its canopy source");
            body.setStackInSlot(0, ItemStack.EMPTY);
            check(ParachuteState.equipped(player).isEmpty(), "Standalone Chest/Back canopy remained effective");
            var row = new JsonObject(); row.addProperty("variant", variant.isEmpty() ? "neutral" : variant); row.addProperty("passed", true); cases.add(row);
            lastRig = rig;
        }
        body.setStackInSlot(0, lastRig); player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY); back.setStackInSlot(0, ItemStack.EMPTY);
        var coupling = BuiltInRegistries.ITEM.get(ResourceLocation.parse("simulated:rope_coupling"));
        if (coupling != Items.AIR) {
            var assembly = craft(server, CraftingInput.of(3, 3, List.of(new ItemStack(Items.RED_WOOL), new ItemStack(Items.WHITE_WOOL), new ItemStack(Items.BLUE_WOOL),
                    new ItemStack(Items.CHAIN), new ItemStack(Items.LEATHER), new ItemStack(Items.CHAIN),
                    new ItemStack(coupling), ItemStack.EMPTY, new ItemStack(coupling))));
            check(assembly.is(nativeItem("parachute").getItem()) && assembly.getCount() == 1 && !FabricData.painted(assembly), "Assembly recipe not neutral or exact");
            out.addProperty("assemblyAcquisition", true);
        } else out.addProperty("assemblyAcquisition", "Not exercised: Simulated absent from this minimum cohort");
        if (OptionalIntegrations.enabled(Feature.PARACHUTIST_BACKPACK)) {
            out.add("backpack", CanopyBackpackProbe.run(server));
            out.add("sourcePolicy", CanopySourceProbe.run(server));
        }
        else {
            check(design.inherent.skyweavecompat.parachutist.CanopyModule.item().getClass() == Item.class, "Inactive module schema resolved active provider");
            if(Boolean.getBoolean("neighbors.probe.canopyCustodyRead")) {
                var custody=new JsonObject();
                try {custody.add("nativePlayerData",CanopyCustodyProbe.run(server));}
                catch(Exception failure){throw new IllegalStateException("Inactive native canopy custody failed",failure);}
                out.add("backpack",custody);
            }
        }
        out.add("variants", cases); out.addProperty("passed", true);
        out.addProperty("scope", "Original native recipes/matches/assemble/remainders, capability admission, direct Item.use and source queries; no menu debit, connected input, actual flight/damage or remote rendering claim");
        return out;
    }
    private static ItemStack craft(MinecraftServer server, CraftingInput input) {
        var before = new ArrayList<ItemStack>(); for (int i=0;i<input.size();i++) before.add(input.getItem(i).copy());
        var recipe = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, server.overworld()).orElseThrow();
        check(recipe.value().matches(input, server.overworld()), "Selected recipe refused input");
        var output = recipe.value().assemble(input, server.registryAccess()); check(!output.isEmpty(), "Empty assembly output");
        for (int i=0;i<input.size();i++) check(ItemStack.matches(before.get(i), input.getItem(i)), "Recipe query mutated source");
        return output;
    }
    private static ItemStack nativeItem(String name) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("parachutist", name));
        check(item != Items.AIR, "Missing native item " + name); return item.getDefaultInstance();
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
