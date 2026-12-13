package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.client.ClientResourceRevision;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.irisshaders.iris.Iris;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** One native shader/resource transition between clean station journeys; no new runtime or world. */
final class ConstructionShaderJourney {
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final String pack;
    private final boolean enabled, resourceReload;
    private final Object originalLevel, originalServer;
    private final JsonArray inventoryBefore;
    private final long beforeResourceRevision, beforeGameTime;
    private CompletableFuture<Void> reload;
    private int phase;

    ConstructionShaderJourney(Minecraft mc, ConstructionChiselJourney.AccessCheck access, JsonObject plan) throws Exception {
        this.mc = mc; this.access = access; access.check();
        pack = plan.get("shaderPack").getAsString(); enabled = plan.get("enableShaders").getAsBoolean();
        resourceReload = plan.has("resourceReload") && plan.get("resourceReload").getAsBoolean();
        if (!List.of("Complementary Unbound r5.10.1 + Euphoria 1.11.6 + Skyweave 0.4.3.zip",
                "Complementary Unbound r5.10.1 + Euphoria 1.11.7 + Skyweave 0.4.4.zip",
                "BSL_v10.1.9 + Clrwl_1.0.5 + Skyweave_0.3.2.zip",
                "Photon v1.4 + Skyweave 0.3.1.zip").contains(pack)) throw new IllegalArgumentException("Unreviewed shader transition pack");
        Path path = mc.gameDirectory.toPath().resolve("shaderpacks").resolve(pack);
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                || !HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))).equals(plan.get("shaderPackSha256").getAsString()))
            throw new IllegalStateException("Shader pack bytes differ from declared input");
        if (mc.screen != null || mc.getOverlay() != null || mc.level == null || mc.player == null || mc.getSingleplayerServer() == null)
            throw new IllegalStateException("Ready integrated construction world required for shader transition");
        originalLevel = mc.level; originalServer = mc.getSingleplayerServer(); inventoryBefore = inventory();
        beforeResourceRevision = ClientResourceRevision.revision(); beforeGameTime = mc.level.getGameTime();
        var config = Iris.getIrisConfig(); config.setShaderPackName(pack); config.setShadersEnabled(enabled); config.save(); Iris.reload();
        if (resourceReload) reload = mc.reloadResourcePacks();
        phase = 1;
    }

    int phase() { return phase; }

    JsonObject tick(JsonObject row) throws Exception {
        access.check();
        var observed = new JsonObject(); row.add("shaderTransition", observed);
        observed.addProperty("requestedPack", pack); observed.addProperty("enabled", enabled); observed.addProperty("resourceReloadRequested", resourceReload);
        observed.addProperty("actualPack", Iris.getCurrentPackName()); observed.addProperty("nativeIrisPipelineActive", Iris.isPackInUseQuick());
        observed.addProperty("packObjectPresent", Iris.getCurrentPack().isPresent());
        observed.addProperty("resourceRevisionBefore", beforeResourceRevision); observed.addProperty("resourceRevisionAfter", ClientResourceRevision.revision());
        observed.addProperty("gameTimeBefore", beforeGameTime); observed.addProperty("gameTimeAfter", mc.level == null ? -1 : mc.level.getGameTime());
        observed.add("inventoryBefore", inventoryBefore);
        if (reload != null && !reload.isDone()) return null;
        if (reload != null) reload.join();
        if (mc.getOverlay() != null || mc.screen != null) return null;
        if (mc.level != originalLevel || mc.getSingleplayerServer() != originalServer) throw new IllegalStateException("Shader transition replaced gameplay world/server");
        JsonArray after = inventory(); observed.add("inventoryAfter", after);
        if (!inventoryBefore.equals(after) || mc.level.getGameTime() < beforeGameTime) throw new IllegalStateException("Shader transition changed custody or regressed native time");
        if (Iris.isPackInUseQuick() != enabled || enabled && (!Iris.getCurrentPack().isPresent() || !pack.equals(Iris.getCurrentPackName()))) return null;
        if (resourceReload && ClientResourceRevision.revision() <= beforeResourceRevision) throw new IllegalStateException("Native resource reload listener was not observed");
        if (!net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer.instance().isTerrainRenderComplete()) return null;
        var config = Iris.getIrisConfig();
        if (config.areShadersEnabled() != enabled || !config.getShaderPackName().orElse("").equals(pack)) throw new IllegalStateException("Native shader settings do not match requested selection");
        observed.addProperty("nativeSettingsMatch", true); observed.addProperty("sodiumTerrainComplete", true);
        observed.addProperty("scope", "Native Iris config/reload plus optional original Minecraft resource reload, same level/server and inventory. Subsequent station frames qualify visual output separately.");
        var checks = new JsonObject(); for (String key : List.of("native_shader_selection_expected", "native_pipeline_expected", "world_and_inventory_preserved", "sodium_terrain_ready")) checks.addProperty(key, true);
        if (resourceReload) checks.addProperty("actual_resource_reload_observed", true);
        phase = 2; return checks;
    }

    private JsonArray inventory() throws Exception {
        var result = new JsonArray();
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty()) { var entry = new JsonObject(); entry.addProperty("slot", i); entry.addProperty("stack", stack.save(mc.level.registryAccess()).toString()); result.add(entry); }
        }
        if (!mc.player.containerMenu.getCarried().isEmpty()) throw new IllegalStateException("Shader transition has unexpected cursor custody");
        var uuid = mc.player.getUUID();
        boolean serverEmpty = mc.getSingleplayerServer().submit(() -> {
            try { access.check(); } catch (Exception e) { throw new IllegalStateException(e); }
            var actor = mc.getSingleplayerServer().getPlayerList().getPlayer(uuid);
            return actor != null && actor.getInventory().isEmpty() && actor.containerMenu.getCarried().isEmpty() && actor.isAlive() && actor.getHealth() == 20;
        }).get(5, java.util.concurrent.TimeUnit.SECONDS);
        if (!serverEmpty || !result.isEmpty()) throw new IllegalStateException("Shader transition requires exact empty healthy actor baseline");
        return result;
    }
}
