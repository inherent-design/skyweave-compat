/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HexFormat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Read actual selected server data, recipes, advancements, and tags without gameplay mutation. */
final class ParachutistDataProbe {
    private MinecraftServer pending;

    ParachutistDataProbe() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> pending = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> {
            if (pending != event.getServer()) return;
            var server = pending; pending = null; run(server);
        });
    }

    static JsonObject run(MinecraftServer server) {
        var result = new JsonObject();
        var root = FMLPaths.GAMEDIR.get();
        try {
            var marker = JsonParser.parseString(Files.readString(root.resolve("owned-startup-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("startup_probe.py"), "Unowned data fixture");
            var archive = ModList.get().getModFileById("skyweave_compat").getFile().getFilePath();
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(archive)));
            check(hash.equals(marker.get("artifactSha256").getAsString()), "Loaded data-policy artifact differs");
            result.addProperty("runtimeSha256", hash);
            result.addProperty("worldGenerator", server.overworld().getChunkSource().getGenerator().getClass().getName());
            String expectation = System.getProperty("neighbors.probe.parachutistData");
            check(java.util.Set.of("matching", "native").contains(expectation), "Explicit data admission expectation required");
            boolean matching = expectation.equals("matching");
            boolean provider = ModList.get().isLoaded("parachutist");
            boolean wingsuit = OptionalIntegrations.enabled(Feature.PARACHUTIST_EQUIPMENT);
            boolean drink = OptionalIntegrations.enabled(Feature.PARACHUTIST_RED_BULL);
            var admission = new JsonArray();
            if (wingsuit) for (String name : java.util.List.of("com.diggydwarff.parachutist.WingsuitState",
                    "com.diggydwarff.parachutist.ParachuteState", "net.neoforged.neoforge.common.CommonHooks")) {
                Class.forName(name); admission.add(name);
            }
            result.add("explicitAdmissionClassLoads", admission);
            result.addProperty("expectation", expectation); result.addProperty("providerPresent", provider);
            result.addProperty("runtimeEquipmentPolicy", wingsuit); result.addProperty("runtimeDrinkRemoval", drink);
            result.addProperty("effectiveEquipmentData", matching && wingsuit);
            result.addProperty("effectiveDrinkData", matching && drink);
            var selected = server.getPackRepository().getSelectedIds();
            result.add("selectedPacks", strings(selected));
            check(selected.contains("skyweave_compat/parachutist-equipment") == (matching && wingsuit)
                    && selected.contains("skyweave_compat/parachutist-red-bull-removal") == (matching && drink),
                    "Selected native policy pack IDs differ");
            var families = new JsonArray();
            var canopies = new java.util.ArrayList<String>(); canopies.add("parachute");
            for (var color : DyeColor.values()) canopies.add(color.getName() + "_parachute");
            for (String name : canopies) families.add(assembly(server, name, provider, matching && wingsuit));
            result.add("canopies", families);
            result.add("drink", retirement(server, "red_bull", provider, matching && drink, false));
            var wings = new JsonArray();
            for (String name : canopies) {
                String wing = name.replace("parachute", "wingsuit");
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("parachutist", wing));
                check((item != Items.AIR) == provider, "Native wing registration differs");
                check(item.getDefaultInstance().is(TagKey.create(Registries.ITEM, ResourceLocation.parse("curios:body"))) == provider,
                        "Native Body wing tag changed");
                wings.add(wing);
            }
            result.add("nativeWingsuitIds", wings);
            var goggles = BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachutist_goggles"));
            check((goggles != Items.AIR) == provider && goggles.getDefaultInstance()
                    .is(TagKey.create(Registries.ITEM, ResourceLocation.parse("curios:head"))) == provider, "Native goggles registration/Head tag changed");
            result.addProperty("nativeGogglesHeadPreserved", true);
            if (ModList.get().isLoaded("skyweave_foreign_back_fixture")) {
                check(Items.STICK.getDefaultInstance().is(TagKey.create(Registries.ITEM, ResourceLocation.parse("curios:back"))),
                        "Policy replaced another contributor's Back tag entry");
                result.addProperty("foreignBackEntryPreserved", true);
            }
            result.add("providerRecipes", strings(server.getRecipeManager().getRecipeIds()
                    .filter(id -> id.getNamespace().equals("parachutist")).map(Object::toString).sorted().toList()));
            result.add("providerAdvancements", strings(server.getAdvancements().getAllAdvancements().stream()
                    .map(holder -> holder.id()).filter(id -> id.getNamespace().equals("parachutist"))
                    .map(Object::toString).sorted().toList()));
            result.addProperty("scope", "Actual server-data source IDs, recipe/advancement loaders and registry tags; read-only native control, not GUI, equipment transfer, saved migration, recipe-viewer rendering or elapsed gameplay");
            if (Boolean.getBoolean("neighbors.probe.parachutistProgression")) {
                var progression = ParachutistProgressionProbe.run(server); result.add("questDefinitions", progression);
                check(progression.get("passed").getAsBoolean(), "Native authored quest definitions/matching failed");
            }
            result.addProperty("passed", true);
        } catch (Throwable failure) { failure.printStackTrace(); result.addProperty("passed", false); result.addProperty("error", failure.toString()); }
        try { Files.writeString(root.resolve("parachutist-data-proof.json"), result.toString()); }
        catch (Exception failure) { throw new IllegalStateException("Cannot retain data qualification", failure); }
        return result;
    }

    private static JsonObject assembly(MinecraftServer server, String name, boolean provider, boolean policy) {
        var id = ResourceLocation.fromNamespaceAndPath("parachutist", name);
        var stack = BuiltInRegistries.ITEM.get(id).getDefaultInstance();
        boolean recipe = server.getRecipeManager().byKey(id).isPresent();
        boolean advancement = server.getAdvancements().get(ResourceLocation.parse("parachutist:recipes/tools/" + name)) != null;
        boolean expected = provider && (!policy || (name.equals("parachute") && ModList.get().isLoaded("simulated")));
        check(!stack.isEmpty() == provider && recipe == expected && advancement == expected,
                "Native assembly recipe/advancement differs: " + id);
        boolean back = stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse("curios:back")));
        check(back == (provider && !policy), "Native crafting-only assembly Back tag differs: " + id);
        check(!stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:hidden_from_recipe_viewers"))),
                "Assembly remains hidden by obsolete canopy-retirement data: " + id);
        String source = server.getResourceManager().getResource(ResourceLocation.parse("parachutist:recipe/" + name + ".json"))
                .map(resource -> resource.sourcePackId()).orElse("absent");
        check(source.equals("skyweave_compat/parachutist-equipment") == policy, "Assembly winning source differs: " + id);
        var row = new JsonObject(); row.addProperty("id", id.toString()); row.addProperty("recipe", recipe);
        row.addProperty("advancement", advancement); row.addProperty("back", back); row.addProperty("recipeSource", source);
        return row;
    }

    private static JsonObject retirement(MinecraftServer server, String name, boolean provider, boolean retired, boolean canopy) {
        var id = ResourceLocation.fromNamespaceAndPath("parachutist", name);
        var item = BuiltInRegistries.ITEM.get(id);
        boolean recipe = server.getRecipeManager().byKey(id).isPresent();
        boolean advancement = server.getAdvancements().get(ResourceLocation.parse("parachutist:recipes/tools/" + name)) != null;
        boolean hidden = item.getDefaultInstance().is(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:hidden_from_recipe_viewers")));
        check((item != Items.AIR) == provider && recipe == (provider && !retired)
                && advancement == (provider && !retired) && hidden == retired, "Native retirement/data differs for " + id);
        String pack = server.getResourceManager().getResource(ResourceLocation.parse("parachutist:recipe/" + name + ".json"))
                .map(resource -> resource.sourcePackId()).orElse("absent");
        String own = "skyweave_compat/" + (canopy ? "parachutist-wingsuit-only" : "parachutist-red-bull-removal");
        check(pack.equals(own) == retired, "Actual winning recipe source differs for " + id);
        var row = new JsonObject(); row.addProperty("id", id.toString()); row.addProperty("recipe", recipe);
        row.addProperty("advancement", advancement); row.addProperty("hidden", hidden); row.addProperty("recipeSource", pack);
        if (canopy) {
            boolean back = item.getDefaultInstance().is(TagKey.create(Registries.ITEM, ResourceLocation.parse("curios:back")));
            check(back == (provider && !retired), "Native canopy Back tag differs"); row.addProperty("back", back);
        }
        return row;
    }

    private static JsonArray strings(java.util.Collection<String> values) {
        var result = new JsonArray(); values.forEach(result::add); return result;
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
