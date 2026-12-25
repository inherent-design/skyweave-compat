/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.mixin;

import design.inherent.reflection.client.MirrorScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** MC2 keeps exactly one shader owner. A secondary view must not evict the
 * main camera's programs just to draw optional swaying foliage. */
@Pseudo
@Mixin(targets="net.karto.mc2.mc2_interactivefoliage.gpu.IrisFoliageShaders", remap=false)
public abstract class MirrorFoliageMixin {
    @Inject(method="ready()Z", at=@At("HEAD"), cancellable=true, require=0)
    private static void reflection$keepMainPrograms(CallbackInfoReturnable<Boolean> result) {
        if (MirrorScope.active()) result.setReturnValue(false);
    }
}
