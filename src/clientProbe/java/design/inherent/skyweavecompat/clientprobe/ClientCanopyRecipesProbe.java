/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.parachutist.CanopyModule;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Observer of the installed EMI plugin, index, and screens, without replacing recipe registration. */
final class ClientCanopyRecipesProbe {
    private static final Class<?> API = type("dev.emi.emi.api.EmiApi");
    private static final Class<?> STACK = type("dev.emi.emi.api.stack.EmiStack");
    private static final Class<?> INGREDIENT = type("dev.emi.emi.api.stack.EmiIngredient");
    private static final Class<?> MANAGER = type("dev.emi.emi.api.recipe.EmiRecipeManager");
    private static final Class<?> RECIPE = type("dev.emi.emi.api.recipe.EmiRecipe");
    private static Screen preview;
    private static int rendered;
    private static java.util.concurrent.CompletableFuture<Void> dataReload, resourceReload;
    static {
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) -> {
            if (preview != null && Minecraft.getInstance().screen == preview) rendered++;
        });
    }
    private static Class<?> type(String name) {
        try { return Class.forName(name); }
        catch (ClassNotFoundException error) { throw new IllegalStateException("Explicit EMI fixture required", error); }
    }
    private static Object stack(ItemStack input) throws Exception { return STACK.getMethod("of", ItemStack.class).invoke(null, input); }
    private static ItemStack item(String id) {
        var key = ResourceLocation.parse(id);
        if (!BuiltInRegistries.ITEM.containsKey(key)) throw new IllegalStateException("Missing native recipe item " + id);
        return new ItemStack(BuiltInRegistries.ITEM.get(key));
    }
    private static JsonArray ids(List<?> recipes) throws Exception {
        var result = new JsonArray();
        for (var recipe : recipes) result.add(String.valueOf(RECIPE.getMethod("getId").invoke(recipe)));
        return result;
    }
    private static JsonObject queries(Object manager, ItemStack input) throws Exception {
        var result = new JsonObject();
        result.add("uses", ids((List<?>) MANAGER.getMethod("getRecipesByInput", STACK).invoke(manager, stack(input))));
        result.add("crafting", ids((List<?>) MANAGER.getMethod("getRecipesByOutput", STACK).invoke(manager, stack(input))));
        var mc = Minecraft.getInstance();
        result.addProperty("missingItemModel", mc.getItemRenderer().getModel(input, mc.level, mc.player, 0) == mc.getModelManager().getMissingModel());
        result.addProperty("modelResourcePresent", mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(
                BuiltInRegistries.ITEM.getKey(input.getItem()).getNamespace(), "models/item/" + BuiltInRegistries.ITEM.getKey(input.getItem()).getPath() + ".json")).isPresent());
        return result;
    }
    static JsonObject observe(Minecraft mc) throws Exception {
        if (mc.level == null || mc.getSingleplayerServer() == null) throw new IllegalStateException("Owned integrated recipe fixture required");
        var report = new JsonObject();
        report.addProperty("viewerEnabled", java.util.Arrays.stream(design.inherent.skyweavecompat.Feature.values())
                .filter(feature -> feature.key.equals("parachutist.recipe_viewer"))
                .anyMatch(design.inherent.skyweavecompat.OptionalIntegrations::enabled));
        boolean loaded = (boolean) type("dev.emi.emi.runtime.EmiReloadManager").getMethod("isLoaded").invoke(null);
        report.addProperty("loaded", loaded); if (!loaded) return report;
        var manager = API.getMethod("getRecipeManager").invoke(null);
        var nativeRecipe = mc.getConnection().getRecipeManager().byKey(ResourceLocation.parse("skyweave_compat:canopy_upgrade"));
        report.addProperty("clientRecipeIdentity", nativeRecipe.map(holder -> System.identityHashCode(holder.value())).orElse(0));
        report.addProperty("dataReloadComplete", completed(dataReload));
        report.addProperty("resourceReloadComplete", completed(resourceReload));
        report.addProperty("totalRecipes", ((List<?>) MANAGER.getMethod("getRecipes").invoke(manager)).size());
        var blank = item("travelersbackpack:blank_upgrade");
        var uses = new JsonObject(); report.add("assemblies", uses);
        for (String name : java.util.stream.Stream.concat(java.util.stream.Stream.of("parachute"),
                java.util.Arrays.stream(DyeColor.values()).map(color -> color.getName() + "_parachute")).toList()) {
            var canopy = item("parachutist:" + name); canopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained " + name));
            uses.add(name, queries(manager, canopy));
        }
        report.add("blank", queries(manager, blank));
        report.add("module", queries(manager, CanopyModule.create(item("parachutist:parachute"), blank)));
        var namedCanopy = item("parachutist:red_parachute"); namedCanopy.set(DataComponents.CUSTOM_NAME, Component.literal("Retained named canopy"));
        var namedBlank = blank.copy(); namedBlank.set(DataComponents.CUSTOM_NAME, Component.literal("Retained blank"));
        report.add("componentModule", queries(manager, CanopyModule.create(namedCanopy, namedBlank)));
        var declarations = new JsonArray(); report.add("declarations", declarations);
        var wrappers = new JsonArray(); report.add("jemiWrappers", wrappers); int foreignWrappers = 0;
        for (var raw : (List<?>) MANAGER.getMethod("getRecipes").invoke(manager)) {
            String id = String.valueOf(RECIPE.getMethod("getId").invoke(raw));
            if (id.equals("jei:/skyweave_compat/canopy_upgrade") || id.equals("jei:/skyweave_compat/canopy_upgrade_dismantle")) wrappers.add(id);
            else if (id.startsWith("jei:/")) foreignWrappers++;
            if (!id.startsWith("skyweave_compat:canopy_upgrade")) continue;
            var row = new JsonObject(); row.addProperty("id", id); row.addProperty("class", raw.getClass().getName());
            row.addProperty("inputs", ((List<?>) RECIPE.getMethod("getInputs").invoke(raw)).size());
            row.addProperty("outputs", ((List<?>) RECIPE.getMethod("getOutputs").invoke(raw)).size());
            var displayedInputs = new JsonArray(); row.add("displayedInputs", displayedInputs);
            for (var ingredient : (List<?>) RECIPE.getMethod("getInputs").invoke(raw))
                for (var choice : (List<?>) INGREDIENT.getMethod("getEmiStacks").invoke(ingredient)) {
                    var input = (ItemStack) STACK.getMethod("getItemStack").invoke(choice);
                    var remainder = STACK.getMethod("getRemainder").invoke(choice);
                    var returned = (ItemStack) STACK.getMethod("getItemStack").invoke(remainder);
                    var entry = new JsonObject(); entry.addProperty("item", BuiltInRegistries.ITEM.getKey(input.getItem()).toString());
                    entry.addProperty("count", input.getCount());
                    entry.addProperty("moduleContainsCanopy", input.is(CanopyModule.item()) && !CanopyModule.canopy(input).isEmpty());
                    entry.addProperty("remainder", returned.isEmpty() ? "empty" : BuiltInRegistries.ITEM.getKey(returned.getItem()).toString());
                    entry.addProperty("remainderCount", returned.getCount()); displayedInputs.add(entry);
                }
            declarations.add(row);
        }
        report.addProperty("foreignJemiRecipes", foreignWrappers);
        return report;
    }
    private static boolean completed(java.util.concurrent.CompletableFuture<Void> future) {
        if (future == null || !future.isDone()) return false;
        future.join(); return true;
    }
    static void reload(Minecraft mc, String kind) {
        var server = mc.getSingleplayerServer();
        if (server == null || !java.nio.file.Files.isRegularFile(mc.gameDirectory.toPath().resolve("misc-review-fixture.json")))
            throw new IllegalStateException("Owned integrated recipe fixture required");
        switch (kind) {
            case "data" -> dataReload = server.reloadResources(List.copyOf(server.getPackRepository().getSelectedIds()));
            case "resources" -> resourceReload = mc.reloadResourcePacks();
            default -> throw new IllegalArgumentException("Unknown recipe reload owner");
        }
    }
    static void show(String mode, String input) throws Exception {
        ItemStack selected = input.equals("module") ? CanopyModule.create(item("parachutist:parachute"), item("travelersbackpack:blank_upgrade")) : item(input);
        String method = switch (mode) { case "uses" -> "displayUses"; case "crafting" -> "displayRecipes"; default -> throw new IllegalArgumentException("Unknown recipe view"); };
        API.getMethod(method, INGREDIENT).invoke(null, stack(selected));
        preview = Minecraft.getInstance().screen; rendered = 0;
    }
    static JsonObject screen(Minecraft mc) throws Exception {
        var report = new JsonObject(); report.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        report.addProperty("renderedFrames", rendered);
        if (mc.screen != null && mc.screen.getClass().getName().equals("dev.emi.emi.screen.RecipeScreen")) {
            var field = mc.screen.getClass().getDeclaredField("recipes"); field.setAccessible(true);
            var recipes = (java.util.Map<?, ?>) field.get(mc.screen); var rows = new JsonArray();
            for (var values : recipes.values()) for (var value : (List<?>) values)
                rows.add(String.valueOf(RECIPE.getMethod("getId").invoke(value)));
            report.add("recipes", rows);
        }
        return report;
    }
}
