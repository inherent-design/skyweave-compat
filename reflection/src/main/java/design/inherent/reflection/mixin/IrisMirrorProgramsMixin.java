/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.mixin;

import design.inherent.reflection.client.MirrorScope;
import net.irisshaders.iris.pipeline.VanillaRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Iris's deferred final pass would overwrite geometry already in Veil's target.
 * Keep the main shader pack and give only our off-screen camera a forward pass. */
@Pseudo
@Mixin(targets="net.irisshaders.iris.Iris", remap=false)
public abstract class IrisMirrorProgramsMixin {
    @Inject(method="createPipeline", at=@At("HEAD"), cancellable=true, require=1)
    private static void reflection$mirrorPrograms(NamespacedId dimension, CallbackInfoReturnable<WorldRenderingPipeline> result) {
        if (MirrorScope.active() && dimension.getNamespace().equals("reflection"))
            result.setReturnValue(new VanillaRenderingPipeline());
    }
}
