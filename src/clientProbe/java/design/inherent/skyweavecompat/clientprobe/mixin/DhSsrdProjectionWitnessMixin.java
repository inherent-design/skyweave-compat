package design.inherent.skyweavecompat.clientprobe.mixin;

import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.core.util.math.DhMat4f;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.ranold.ssrd.SSRDState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Read actual native projection calls; do not manufacture a renderer invocation or camera. */
@Mixin(targets = "com.seibel.distanthorizons.core.util.RenderUtil", remap = false)
abstract class DhSsrdProjectionWitnessMixin {
    @Unique private static long skyweave$calls, skyweave$cameraCalls, skyweave$mismatches;

    @WrapMethod(method = "setDhProjectionMatrix")
    private static void skyweave$observe(DhApiMat4f target, DhApiMat4f original,
            AbstractDhApiRenderDefinition definition, Operation<Void> originalCall) throws java.io.IOException {
        originalCall.call(target, original, definition);
        skyweave$calls++;
        var camera = SSRDState.LEVEL_PROJ_MATRIX;
        if (camera != null) {
            skyweave$cameraCalls++;
            var actual = DhMat4f.createJomlMatrix(target);
            // Camera X/Y/W rows must survive the adapter's depth-only conversion.
            var a = actual.get(new float[16]); var b = camera.get(new float[16]);
            for (int column = 0; column < 4; column++) for (int row : new int[]{0, 1, 3})
                if (Float.floatToIntBits(a[column * 4 + row]) != Float.floatToIntBits(b[column * 4 + row])) skyweave$mismatches++;
        }
        if (skyweave$calls % 10 == 1) {
            var report = new JsonObject();
            report.addProperty("nativeCalls", skyweave$calls);
            report.addProperty("withActualSsrdCamera", skyweave$cameraCalls);
            report.addProperty("cameraRowMismatches", skyweave$mismatches);
            report.addProperty("renderDefinition", definition.getName());
            report.addProperty("depthDirection", definition.getDepthDirection().name());
            report.addProperty("depthRange", definition.getDepthRange().name());
            report.addProperty("scope", "Actual projection call/camera/depth identity; no sublevel geometry, occlusion, shaders or fullpack claim");
            Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("ssrd-projection-proof.json"), report.toString());
        }
    }
}
