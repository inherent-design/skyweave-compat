/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.mixin;

import design.inherent.reflection.client.MirrorScope;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The primary pipeline owns the format and lighting of shared chunk meshes. */
@Pseudo
@Mixin(targets="net.irisshaders.iris.shaderpack.materialmap.WorldRenderingSettings", remap=false)
public abstract class IrisMirrorSettingsMixin {
    @Inject(method={"setVertexFormat","setAmbientOcclusionLevel","setUseSeparateAo","setDisableDirectionalShading",
            "setVoxelizeLightBlocks","setSeparateEntityDraws","setBlockStateIds","setBlockTypeIds","setEntityIds","setItemIds"},
            at=@At("HEAD"), cancellable=true, require=0)
    private void reflection$preserveMainSettings(CallbackInfo callback) {
        if (MirrorScope.active()) callback.cancel();
    }
}
