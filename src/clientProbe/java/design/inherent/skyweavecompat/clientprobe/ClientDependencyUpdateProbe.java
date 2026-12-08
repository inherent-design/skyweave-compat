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

    ClientDependencyUpdateProbe() {
        if (!Files.isRegularFile(FMLPaths.GAMEDIR.get().resolve("sodium-qualification.json")))
            throw new IllegalStateException("Missing disposable dependency fixture marker");
        if (!scene.equals("veil") && !scene.equals("fluid")) throw new IllegalArgumentException("Unknown dependency fixture");
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (done || mc.getOverlay() != null) return;
        try {
            if (scene.equals("veil")) {
                if (!(mc.screen instanceof TitleScreen) || ++ticks < 30) return;
                var proof = ClientSodiumMigrationProbe.observe();
                if (!proof.get("passed").getAsBoolean()) throw new AssertionError(proof);
                finish(proof);return;
            }
            if (!opened && mc.screen instanceof TitleScreen) {
                opened = true;
                mc.createWorldOpenFlows().createFreshLevel("dependency-review",
                        new LevelSettings("Dependency review", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null || ++ticks < 40) return;
            if (!seeded) { ClientSodiumFluidProbe.seed();seeded = true;return; }
            if (ticks < 160) return;
            var proof = ClientSodiumFluidProbe.snapshot();
            if (proof.get("passed").getAsBoolean()) finish(proof);
            else if (ticks > 1200) throw new AssertionError(proof);
        } catch (Throwable failure) {
            failure.printStackTrace();
            var proof = new JsonObject();proof.addProperty("passed", false);proof.addProperty("error", failure.toString());finish(proof);
        }
    }

    private void finish(JsonObject proof) {
        done = true;proof.addProperty("scene", scene);
        try { ProbeStateFiles.write(FMLPaths.GAMEDIR.get().resolve("dependency-update-proof.json"), proof.toString()); }
        catch (Exception failure) { throw new IllegalStateException(failure); }
        Minecraft.getInstance().stop();
    }
}
