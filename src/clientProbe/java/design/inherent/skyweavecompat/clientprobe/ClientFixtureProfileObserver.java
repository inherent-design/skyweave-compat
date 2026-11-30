/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Passive opt-in census, composable with a separately frozen recording observer. */
@EventBusSubscriber(modid = "skyweave_client_probe", value = Dist.CLIENT)
public final class ClientFixtureProfileObserver {
    private static int worldFrames;
    private static boolean attempted;

    private ClientFixtureProfileObserver() { }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) {
        if (!Boolean.getBoolean("skyweave_compat.probe.passiveProfile") || attempted) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || ++worldFrames < 3) return;
        attempted = true;
        var root = FMLPaths.GAMEDIR.get();
        if (!Files.isRegularFile(root.resolve("rendering-review-fixture.json")))
            throw new IllegalStateException("Missing owned fixture marker");
        JsonObject report;
        try {
            report = ClientFixtureProfile.capture();
            report.addProperty("complete", true);
        } catch (Throwable failure) {
            report = new JsonObject();
            report.addProperty("complete", false);
            report.addProperty("error", failure.toString());
        }
        report.addProperty("nativeWorldRenderFrames", worldFrames);
        report.addProperty("nativeDimension", mc.level.dimension().location().toString());
        try {
            Files.writeString(root.resolve("native-fixture-profile.json"),
                    new GsonBuilder().setPrettyPrinting().create().toJson(report));
        } catch (Exception failure) {
            throw new IllegalStateException("Cannot write native fixture profile", failure);
        }
    }
}
