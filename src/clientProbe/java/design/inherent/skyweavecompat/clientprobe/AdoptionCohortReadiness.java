package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Read-only native configuration/resource census; not lantern physics qualification. */
final class AdoptionCohortReadiness {
    private AdoptionCohortReadiness() {}

    static JsonObject capture(Minecraft mc) throws Exception {
        var row = new JsonObject();
        var versions = new JsonObject();
        for (String id : List.of("amendments", "moonlight", "swinginglanterns", "fwa", "entity_model_features", "entity_texture_features",
                "handson_fishing", "handson_furniture", "diegesis", "refurbished_furniture", "framework")) {
            var mod = net.neoforged.fml.ModList.get().getModContainerById(id)
                    .orElseThrow(() -> new IllegalStateException("Missing selected cohort provider: " + id));
            versions.addProperty(id, mod.getModInfo().getVersion().toString());
        }
        row.add("versions", versions);
        if (net.neoforged.fml.ModList.get().isLoaded("hoofprint")) {
            var storage = Class.forName("garden.hestia.hoofprint.HoofprintMapStorage");
            var field = storage.getDeclaredField("INSTANCES"); field.setAccessible(true);
            Object registry = field.get(null);
            row.addProperty("hoofprintStorageClass", registry.getClass().getName());
            row.addProperty("hoofprintStorageSynchronized", registry.getClass().getName().equals("java.util.Collections$SynchronizedMap"));
        }
        var hookClasses = new com.google.gson.JsonArray();
        for (String name : List.of("compat.CatchPool", "compat.LandedCatch", "compat.Starcatcher",
                "compat.starcatcher.StarcatcherBridge", "compat.tide.TideBridge", "tackle.Catch",
                "tackle.CatchRoll", "tackle.CatchRoll$Pools", "tackle.LavaRoll", "client.FishLook")) {
            Class.forName("com.pockyl.handson_fishing." + name);
            hookClasses.add(name);
        }
        row.add("loadedFishingHookClasses", hookClasses);
        row.addProperty("hookClassScope", "Original loader/Mixin class application only; no catch, probability, landing or visible handoff acceptance");
        var common = Class.forName("net.mehvahdjukaar.amendments.configs.CommonConfigs");
        var client = Class.forName("net.mehvahdjukaar.amendments.configs.ClientConfigs");
        row.addProperty("surfaceSwimming", (Boolean) ((Supplier<?>) common.getField("SURFACE_SWIMMING").get(null)).get());
        row.addProperty("surfaceAutoFloat", (Boolean) ((Supplier<?>) common.getField("SURFACE_AUTO_FLOAT").get(null)).get());
        row.addProperty("passengerProtection", (Boolean) ((Supplier<?>) common.getField("PASSENGER_NO_SUFFOCATION").get(null)).get());
        row.addProperty("solidOverheadSmokeSuppression", (Boolean) ((Supplier<?>) client.getField("CAMPFIRE_SMOKE").get(null)).get());
        row.addProperty("heldLantern", (Boolean) ((Supplier<?>) client.getField("LANTERN_HOLDING").get(null)).get());
        row.addProperty("heldLanternUp", (Boolean) ((Supplier<?>) client.getField("LANTERN_HOLDING_UP").get(null)).get());
        var swinging = Class.forName("dev.rilith.swinginglanterns.SwingingLanterns").getField("CONFIG").get(null);
        for (String field : List.of("physicsEnabled", "playerPassThroughLanternColliders", "physicsRemotePlayerHits", "windSwingChains"))
            row.addProperty(field, swinging.getClass().getField(field).getBoolean(swinging));
        var fwa = Class.forName("fr.madu59.fwa.config.SettingsManager");
        for (String field : List.of("LANTERN_STATE", "CHAIN_STATE", "SHULKERBOX_STATE", "CHEST_EASING")) {
            Object option = fwa.getField(field).get(null);
            row.addProperty("fwa_" + field, option.getClass().getMethod("getValue").invoke(option).toString());
        }
        row.addProperty("fwaObjectsDetected", (Boolean) Class.forName("fr.madu59.fwa.compat.ModCompat").getMethod("isFAObjectsLoaded").invoke(null));
        var resources = new JsonObject();
        for (String path : List.of("models/block/lantern.json", "models/block/soul_lantern.json", "models/block/chain.json",
                "textures/block/lantern.png", "textures/block/soul_lantern.png", "emf/cem/chest.jem")) {
            var resource = mc.getResourceManager().getResource(ResourceLocation.withDefaultNamespace(path))
                    .orElseThrow(() -> new IllegalStateException("Missing selected resource: " + path));
            resources.addProperty(path, resource.sourcePackId());
        }
        row.add("resourceOwners", resources);
        return row;
    }
}
