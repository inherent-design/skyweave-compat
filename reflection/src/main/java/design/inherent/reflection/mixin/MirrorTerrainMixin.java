/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import design.inherent.reflection.client.MirrorScope;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.model.quad.properties.ModelQuadFacing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Veil separates section lists, but Sodium caches camera-dependent face commands
 * on the shared region. Each reflected draw consumes its commands synchronously. */
@Pseudo
@Mixin(targets="net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer", remap=false)
public abstract class MirrorTerrainMixin {
    @Unique private MultiDrawBatch reflection$scratch;

    @ModifyExpressionValue(method="render", at=@At(value="INVOKE", target=
            "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCachedBatch(" +
            "Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;)" +
            "Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;"), require=1)
    private MultiDrawBatch reflection$terrain(MultiDrawBatch cached) {
        if (!MirrorScope.active()) return cached;
        // Same capacity as RenderRegion.getCachedBatch in Sodium 0.8.15.
        if (reflection$scratch == null) reflection$scratch = new MultiDrawBatch(ModelQuadFacing.COUNT * 256 + 1);
        reflection$scratch.clear();
        return reflection$scratch;
    }

    @Inject(method="delete", at=@At("HEAD"), require=1)
    private void reflection$delete(CallbackInfo callback) {
        if (reflection$scratch != null) {
            reflection$scratch.delete();
            reflection$scratch = null;
        }
    }
}
