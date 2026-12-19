/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Native dependency controls in a marked disposable client; never bundled with the product. */
final class ClientDependencyUpdateProbe {
    private final String scene = System.getProperty("skyweave_compat.probe.dependencyUpdate");
    private boolean opened, seeded, done;
    private int ticks;
    private ClientDiegesisEmfProbe emf;
    private ClientProviderUpgradeProbe providers;
    private ClientShaderUpdateProbe shader;
    private ClientDirectSourceRenderProbe rendering;
    private ClientDirectSourceUiProbe ui;
    private ClientDirectSourceLandingProbe landing;
    private ClientCarryOnAttachmentProbe carryon;
    private JsonObject renderingProof, uiProof, landingProof;
    private JsonObject emfAbsence;
    private Boolean carryonPreviousPause;

    ClientDependencyUpdateProbe() {
        if (!Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve("sodium-qualification.json")))
            throw new IllegalStateException("Missing disposable dependency fixture marker");
        if (!scene.equals("veil") && !scene.equals("fluid") && !scene.equals("emf") && !scene.equals("shader") && !scene.equals("rendering") && !scene.equals("ui") && !scene.equals("landing") && !scene.equals("carryon") && !scene.equals("copycat-roster") && !scene.equals("providers")) throw new IllegalArgumentException("Unknown dependency fixture");
        if (scene.equals("carryon") && (!Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve("carryon-review-fixture.json")) || !Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve("saves/main-update-review/level.dat"))))
            throw new IllegalStateException("CarryOn review requires the marked existing owned world");
        if (scene.equals("carryon")) {
            try {
                var marker = FMLPaths.GAMEDIR.get().resolve("carryon-review-fixture.json");
                if (Files.size(marker) > 4096) throw new IllegalStateException("Oversized CarryOn fixture marker");
                var declared = com.google.gson.JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
                if (!declared.get("owner").getAsString().equals("ordered-main-20261212") || !declared.get("world").getAsString().equals("main-update-review"))
                    throw new IllegalStateException("CarryOn fixture owner or world differs");
            } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read owned CarryOn fixture", failure); }
        }
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (done || mc.getOverlay() != null) return;
        try {
            if (scene.equals("copycat-roster")) {
                if (!(mc.screen instanceof TitleScreen) || ++ticks < 30) return;
                finish(CopycatCoverageRoster.capture()); return;
            }
            if (scene.equals("emf")) {
                if (!(mc.screen instanceof TitleScreen) || ++ticks < 30) return;
                if (emf == null) emf = new ClientDiegesisEmfProbe();
                var proof = emf.tick();
                if (proof != null) finish(proof);
                if (ticks > 1200 && !done) throw new AssertionError("EMF refresh deadline");
                return;
            }
            if (scene.equals("veil")) {
                if (!(mc.screen instanceof TitleScreen) || ++ticks < 30) return;
                var proof = ClientSodiumMigrationProbe.observe();
                if (!proof.get("passed").getAsBoolean()) throw new AssertionError(proof);
                finish(proof);return;
            }
            if (!opened && mc.screen instanceof TitleScreen) {
                if (scene.equals("shader") && Boolean.getBoolean("skyweave_compat.probe.emfAbsentExpected")) {
                    if (net.neoforged.fml.ModList.get().isLoaded("entity_model_features")) throw new AssertionError("Expected actual EMF absence");
                    if (emf == null) emf = new ClientDiegesisEmfProbe();
                    emfAbsence = emf.tick();
                    if (emfAbsence == null) return;
                    ProbeStateFiles.write(FMLPaths.GAMEDIR.get().resolve("emf-absence-proof.json"), emfAbsence.toString());
                }
                if (scene.equals("carryon")) {
                    carryonPreviousPause = mc.options.pauseOnLostFocus;
                    mc.options.pauseOnLostFocus = false;
                }
                opened = true;
                if ((scene.equals("shader") || scene.equals("rendering") || scene.equals("ui") || scene.equals("landing") || scene.equals("carryon")) && Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve("saves/main-update-review/level.dat"))) {
                    mc.createWorldOpenFlows().openWorld("main-update-review", () -> finish(failed("Owned shader world did not reopen")));
                    return;
                }
                mc.createWorldOpenFlows().createFreshLevel(scene.equals("shader") ? "main-update-review" : scene.equals("providers") ? "provider-upgrade-review" : "dependency-review",
                        new LevelSettings("Dependency review", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null || ++ticks < 40) return;
            if (scene.equals("providers")) {
                if (providers == null) providers = new ClientProviderUpgradeProbe();
                var proof = providers.tick(); if (proof != null) finish(proof); return;
            }
            if (scene.equals("carryon")) {
                if (carryon == null) carryon = new ClientCarryOnAttachmentProbe();
                var proof = carryon.tick(); if (proof != null) finish(proof); return;
            }
            if (scene.equals("landing")) {
                if (landing == null) landing = new ClientDirectSourceLandingProbe();
                var proof = landing.tick();
                if (proof != null) finish(proof);
                return;
            }
            if (scene.equals("ui")) {
                if (ui == null) ui = new ClientDirectSourceUiProbe();
                var proof = ui.tick();
                if (proof != null) finish(proof);
                return;
            }
            if (scene.equals("rendering") && Boolean.getBoolean("skyweave_compat.probe.ssrdVisibility")) {
                if (rendering == null) rendering = new ClientDirectSourceRenderProbe();
                var proof = rendering.tick(); if (proof != null) finish(proof); return;
            }
            if (scene.equals("rendering")) {
                if (uiProof == null) {
                    if (ui == null) ui = new ClientDirectSourceUiProbe();
                    uiProof = ui.tick();
                } else if (landingProof == null) {
                    if (landing == null) landing = new ClientDirectSourceLandingProbe();
                    landingProof = landing.tick();
                } else {
                    if (rendering == null) rendering = new ClientDirectSourceRenderProbe();
                    renderingProof = rendering.tick();
                    if (renderingProof != null) { renderingProof.add("landing", landingProof); renderingProof.add("ui", uiProof); finish(renderingProof); }
                }
                return;
            }
            if (scene.equals("shader")) {
                if (shader == null) shader = new ClientShaderUpdateProbe();
                var proof = shader.tick();
                if (proof != null) finish(proof);
                return;
            }
            if (!seeded) { ClientSodiumFluidProbe.seed();seeded = true;return; }
            if (ticks < 160) return;
            var proof = ClientSodiumFluidProbe.snapshot();
            if (proof.get("passed").getAsBoolean()) finish(proof);
            else if (ticks > 1200) throw new AssertionError(proof);
        } catch (Throwable failure) {
            failure.printStackTrace();
            var proof = carryon == null ? failed(failure.toString()) : carryon.fail(failure);
            if (uiProof != null) proof.add("completedUi", uiProof);
            if (landingProof != null) proof.add("completedLanding", landingProof);
            finish(proof);
        }
    }

    private static JsonObject failed(String message) { var proof = new JsonObject();proof.addProperty("passed", false);proof.addProperty("error", message);return proof; }

    private void finish(JsonObject proof) {
        done = true;proof.addProperty("scene", scene);
        if (emfAbsence != null) proof.add("emfAbsence", emfAbsence);
        try { ProbeStateFiles.write(FMLPaths.GAMEDIR.get().resolve("dependency-update-proof.json"), proof.toString()); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        if (carryonPreviousPause != null) Minecraft.getInstance().options.pauseOnLostFocus = carryonPreviousPause;
        Minecraft.getInstance().stop();
    }
}
