/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.zip.ZipFile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observe the native loaded graph; no replacement recipes, world inputs, or machine simulation. */
final class PackRecipeGraphProbe {
    private MinecraftServer pending;

    PackRecipeGraphProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (pending != event.getServer()) return;
            var server = pending; pending = null;
            var report = new JsonObject();
            try { inspect(server, report); report.addProperty("passed", true); }
            catch (Throwable failure) { report.addProperty("passed", false); report.addProperty("error", failure.toString()); failure.printStackTrace(); }
            try { Files.writeString(FMLPaths.GAMEDIR.get().resolve("pack-recipes-proof.json"), report.toString()); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
        });
    }

    private static void inspect(MinecraftServer server, JsonObject report) throws Exception {
        var root = FMLPaths.GAMEDIR.get();
        var marker = JsonParser.parseString(Files.readString(root.resolve("owned-startup-fixture.json"))).getAsJsonObject();
        check(marker.get("owner").getAsString().equals("startup_probe.py"), "Owned startup fixture required");
        check(hash(archive("skyweave_compat")).equals(marker.get("artifactSha256").getAsString()), "Loaded runtime differs");
        String mode = System.getProperty("neighbors.probe.packRecipes");
        check(List.of("native", "curated").contains(mode), "Explicit graph mode required");
        boolean curated = mode.equals("curated");
        check(ModList.get().isLoaded("skyweave_resource_patches") == curated, "Resource owner differs from graph mode");
        if (curated) check(hash(archive("skyweave_resource_patches")).equals(marker.get("resourceSha256").getAsString()), "Loaded resource archive differs");
        report.addProperty("mode", mode);
        report.addProperty("runtimeSha256", hash(archive("skyweave_compat")));
        var providers = new JsonObject();
        for (String id : List.of("create", "createpropulsion", "sable", "veil", "createdeco", "create_connected", "kaleidoscope_cookery")) {
            check(ModList.get().isLoaded(id), "Missing provider: " + id);
            var provider = new JsonObject(); provider.addProperty("version", ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString());
            provider.addProperty("sha256", hash(archive(id))); provider.addProperty("archive", archive(id).toString()); providers.add(id, provider);
        }
        report.add("providers", providers);
        check(providers.getAsJsonObject("kaleidoscope_cookery").get("version").getAsString().startsWith("1.7.0"), "Cookery 1.7 graph required");
        check(providers.getAsJsonObject("createpropulsion").get("version").getAsString().equals("2.0"), "Propulsion 2.0 graph required");

        var platinum = new JsonArray(); report.add("platinum", platinum); int differences = 0;
        for (String name : List.of("platinum_ore", "raw_platinum", "raw_platinum_block")) {
            if (!curated && !name.equals("raw_platinum")) {
                String id = "create:crushing/" + name;
                check(server.getRecipeManager().byKey(ResourceLocation.parse(id)).isEmpty(), "Native Propulsion no longer disables " + id);
                var row = new JsonObject(); row.addProperty("id", id); row.addProperty("present", false);
                row.addProperty("matchesCreatePolicy", false); platinum.add(row); differences++; continue;
            }
            var holder = require(server, "create:crushing/" + name); var recipe = processing(holder);
            check(BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString().equals("create:crushing"), "Wrong platinum serializer");
            var row = row(server, holder); platinum.add(row);
            boolean same = recipe.getProcessingDuration() == 400 && expectedPlatinum(name).equals(row.getAsJsonArray("outputs"));
            row.addProperty("matchesCreatePolicy", same); if (!same) differences++;
            if (curated) {
                check(same, "Create platinum yields/XP/work changed: " + name);
                row.add("nativeSelections", checkSelections(server, holder));
            }
        }
        report.addProperty("platinumDifferencesFromCreate", differences);
        if (!curated) check(differences > 0, "Native control no longer distinguishes the selected platinum policy");
        var competing = new JsonArray(); report.add("propulsionCrushing", competing);
        for (String name : List.of("platinum_ore", "deepslate_platinum_ore", "raw_platinum_block")) {
            check(server.getRecipeManager().byKey(ResourceLocation.parse("createpropulsion:crushing/" + name)).isPresent() != curated,
                    "Competing Propulsion recipe differs: " + name);
            if (!curated) competing.add(row(server, require(server, "createpropulsion:crushing/" + name)));
        }
        check(server.getRecipeManager().byKey(ResourceLocation.parse("createpropulsion:cutting/copycat_wing")).isEmpty(), "Retired wing cutting recipe remains");

        var millstones = new JsonArray(); report.add("nativeCookeryMillstones", millstones);
        try (var zip = new ZipFile(archive("kaleidoscope_cookery").toFile())) {
            for (var entry : zip.stream().filter(e -> e.getName().startsWith("data/kaleidoscope_cookery/recipe/") && e.getName().endsWith(".json")).toList()) {
                JsonObject value;
                try (var input = zip.getInputStream(entry)) { value = JsonParser.parseString(new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject(); }
                if (!value.has("type") || !value.get("type").getAsString().equals("kaleidoscope_cookery:millstone")) continue;
                String id = "kaleidoscope_cookery:" + entry.getName().substring("data/kaleidoscope_cookery/recipe/".length(), entry.getName().length() - 5);
                boolean present = server.getRecipeManager().byKey(ResourceLocation.parse(id)).isPresent();
                var row = new JsonObject(); row.addProperty("id", id); row.addProperty("present", present); millstones.add(row);
                check(present != curated, "Cookery millstone graph differs: " + id);
            }
        }
        check(millstones.size() == 85, "Cookery source recipe census changed");
        if (curated) {
            var oil = require(server, "create_skyweave:milling/oil_from_seeds");
            var rice = require(server, "create_skyweave:milling/rice_from_rice_panicle");
            var selections = new JsonObject(); report.add("curatedMillingSelections", selections);
            selections.add(oil.id().toString(), checkMilling(server, oil, new ItemStack(Items.WHEAT_SEEDS), "kaleidoscope_cookery:oil", 1));
            selections.add(rice.id().toString(), checkMilling(server, rice, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("kaleidoscope_cookery:rice_panicle"))), "kaleidoscope_cookery:rice", 3));
        } else for (String name : List.of("oil_from_seeds", "rice_from_rice_panicle"))
            check(server.getRecipeManager().byKey(ResourceLocation.parse("create_skyweave:milling/" + name)).isEmpty(), "Curated recipe leaked into native control");
        var milling = new JsonArray(); var unregisteredTypes = new JsonArray();
        for (var holder : server.getRecipeManager().getRecipes().stream().sorted(java.util.Comparator.comparing(h -> h.id().toString())).toList()) {
            var type = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            if (type == null) {
                var unknown = new JsonObject(); unknown.addProperty("id", holder.id().toString());
                unknown.addProperty("recipeClass", holder.value().getClass().getName());
                unknown.addProperty("typeClass", holder.value().getType().getClass().getName());
                unknown.addProperty("serializer", String.valueOf(BuiltInRegistries.RECIPE_SERIALIZER.getKey(holder.value().getSerializer())));
                unregisteredTypes.add(unknown);
            }
            if (ResourceLocation.parse("create:milling").equals(type)) milling.add(row(server, holder));
        }
        report.add("createMilling", milling);
        report.add("unregisteredRecipeTypes", unregisteredTypes);
        check(!milling.isEmpty(), "No native Create milling recipes observed");
        if (System.getProperty("neighbors.probe.cookeryFurnitureTags") != null)
            CookeryFurnitureTagProbe.inspect(report);
        if (Boolean.getBoolean("neighbors.probe.propulsionDrops")) PropulsionDropsProbe.inspect(server, report);
        if (Boolean.getBoolean("neighbors.probe.cookeryStations")) CookeryStationsProbe.start(server);
        if (Boolean.getBoolean("neighbors.probe.backpackWorkstations")) BackpackWorkstationsProbe.run(server, report);
        if (System.getProperty("neighbors.probe.backpackCold") != null) BackpackColdProbe.run(server, report);
        if (System.getProperty("neighbors.probe.cookeryFlex") != null)
            CookeryStationsProbe.inspectFlex(server, report, System.getProperty("neighbors.probe.cookeryFlex"));
        report.addProperty("scope", "Recipe graph: actual RecipeManager, resolved ingredients, serializers, yields/chances/work and native recipe selection. Explicit optional native fixture kernels report their own action and persistence scopes separately; no complete progression or full-pack claim");
    }

    private static JsonArray expectedPlatinum(String name) {
        var values = new JsonArray(); int count = name.equals("raw_platinum_block") ? 9 : 1;
        values.add(output("create:crushed_raw_platinum", count, 1));
        if (name.equals("platinum_ore")) values.add(output("create:crushed_raw_platinum", 1, .75f));
        values.add(output("create:experience_nugget", count, .75f)); return values;
    }
    private static JsonObject output(String id, int count, float chance) {
        var row = new JsonObject(); row.addProperty("id", id); row.addProperty("count", count); row.addProperty("chance", chance); return row;
    }
    private static JsonObject row(MinecraftServer server, RecipeHolder<?> holder) {
        var recipe = processing(holder); var row = new JsonObject(); row.addProperty("id", holder.id().toString());
        row.addProperty("type", BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString());
        row.addProperty("work", recipe.getProcessingDuration()); var outputs = new JsonArray();
        for (var result : recipe.getRollableResults()) outputs.add(output(BuiltInRegistries.ITEM.getKey(result.getStack().getItem()).toString(), result.getStack().getCount(), result.getChance()));
        row.add("outputs", outputs); var inputs = new JsonArray();
        for (var ingredient : recipe.getIngredients()) {
            var choices = new JsonArray(); for (var stack : ingredient.getItems()) choices.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()); inputs.add(choices);
        }
        row.add("inputs", inputs);
        row.addProperty("sourcePack", server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(holder.id().getNamespace(), "recipe/" + holder.id().getPath() + ".json")).map(resource -> resource.sourcePackId()).orElse("runtime-generated"));
        return row;
    }
    private static JsonArray checkMilling(MinecraftServer server, RecipeHolder<?> holder, ItemStack input, String result, int count) {
        var recipe = processing(holder); check(!input.isEmpty(), "Missing native milling input");
        check(BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer()).toString().equals("create:milling"), "Wrong milling serializer");
        check(recipe.getProcessingDuration() == 150 && recipe.getRollableResults().size() == 1, "Milling work/output count changed");
        var output = recipe.getRollableResults().getFirst();
        check(output.getChance() == 1 && output.getStack().getCount() == count && BuiltInRegistries.ITEM.getKey(output.getStack().getItem()).toString().equals(result), "Milling result differs");
        check(selected(server, holder, input).id().equals(holder.id()), "Another recipe owns the curated milling input");
        check(!recipe.getIngredients().getFirst().test(new ItemStack(Items.DIAMOND)), "Unrelated item accepted by curated milling");
        return checkSelections(server, holder);
    }
    private static JsonArray checkSelections(MinecraftServer server, RecipeHolder<?> holder) {
        var candidates = processing(holder).getIngredients().getFirst().getItems();
        check(candidates.length > 0, "Empty resolved recipe input: " + holder.id());
        var selections = new JsonArray();
        for (var input : candidates) {
            var selected = selected(server, holder, input);
            var row = new JsonObject(); row.addProperty("input", BuiltInRegistries.ITEM.getKey(input.getItem()).toString());
            row.addProperty("selected", selected.id().toString()); selections.add(row);
            check(selected.id().equals(holder.id()), "Another processing recipe owns input " + input + " for " + holder.id());
        }
        return selections;
    }
    @SuppressWarnings("unchecked")
    private static RecipeHolder<?> selected(MinecraftServer server, RecipeHolder<?> holder, ItemStack stack) {
        var type = (RecipeType<Recipe<SingleRecipeInput>>) (RecipeType<?>) holder.value().getType();
        return server.getRecipeManager().getRecipeFor(type, new SingleRecipeInput(stack), server.overworld()).orElseThrow();
    }
    private static ProcessingRecipe<?, ?> processing(RecipeHolder<?> holder) {
        check(holder.value() instanceof ProcessingRecipe<?, ?>, "Not a native Create processing recipe: " + holder.id());
        return (ProcessingRecipe<?, ?>) holder.value();
    }
    private static RecipeHolder<?> require(MinecraftServer server, String id) { return server.getRecipeManager().byKey(ResourceLocation.parse(id)).orElseThrow(); }
    private static Path archive(String id) { return ModList.get().getModFileById(id).getFile().getFilePath(); }
    private static String hash(Path path) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
