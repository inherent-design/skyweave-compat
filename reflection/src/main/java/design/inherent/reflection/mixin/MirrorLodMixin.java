/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.mixin;

import design.inherent.reflection.client.MirrorScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A local mirror has no distant pass. DH otherwise sees its forward camera
 * as a global shader toggle and clears the primary terrain cache twice. */
@Pseudo
@Mixin(targets="com.seibel.distanthorizons.core.api.internal.ClientApi", remap=false)
public abstract class MirrorLodMixin {
    @Inject(method={"renderLodLayer(Z)V",
            "renderFadePass(Lcom/seibel/distanthorizons/api/enums/config/EDhApiMcRenderingFadeMode;)V"},
            at=@At("HEAD"), cancellable=true, require=2)
    private void reflection$localCamera(CallbackInfo callback) {
        if (MirrorScope.active()) callback.cancel();
    }
}
