/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.mixin;

import design.inherent.reflection.client.MirrorScope;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Avoid sharing the mirror program cache entry with other Veil cameras. */
@Pseudo
@Mixin(targets="net.irisshaders.iris.pipeline.PipelineManager", remap=false, priority=1100)
public abstract class IrisMirrorKeyMixin {
    @ModifyVariable(method="preparePipeline", at=@At("HEAD"), argsOnly=true, index=1, require=0)
    private NamespacedId reflection$mirrorKey(NamespacedId dimension) {
        if (!MirrorScope.active()) return dimension;
        return new NamespacedId("reflection", dimension.getName());
    }
}
