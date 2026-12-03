/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexConsumer;
import design.inherent.skyweavecompat.client.fwa.CauldronRipples;
import design.inherent.skyweavecompat.client.fwa.CauldronSurface;
import design.inherent.skyweavecompat.client.fwa.RippleClip;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(targets = "einstein.subtle_effects.particle.FlatPlaneParticle", remap = false)
abstract class SubtleCauldronRippleMixin extends TextureSheetParticle implements CauldronRipples.Access {
    @Unique private CauldronRipples.Source skyweave$ripple;
    @Unique private CauldronSurface skyweave$surface;
    @Unique private Vec3 skyweave$camera;
    protected SubtleCauldronRippleMixin(ClientLevel level, double x, double y, double z) { super(level, x, y, z); }
    @Unique public CauldronRipples.Source skyweave$rippleSource() { return skyweave$ripple; }
    @Unique public void skyweave$rippleSource(CauldronRipples.Source source) { skyweave$ripple = source; }

    @WrapMethod(method = "renderQuad(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;FLorg/joml/Quaternionf;)V")
    private void skyweave$frame(VertexConsumer consumer, Camera camera, float partialTick, Quaternionf rotation,
            Operation<Void> original) {
        if (skyweave$ripple == null) { original.call(consumer, camera, partialTick, rotation); return; }
        var previousSurface = skyweave$surface; var previousCamera = skyweave$camera;
        try {
            skyweave$surface = CauldronRipples.surface(skyweave$ripple);
            skyweave$camera = camera.getPosition();
            original.call(consumer, camera, partialTick, rotation);
        }
        finally { skyweave$surface = previousSurface; skyweave$camera = previousCamera; }
    }

    @WrapOperation(method = "renderQuad(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lorg/joml/Quaternionf;FFFFZ)V",
            at = @At(value = "INVOKE", target = "Leinstein/subtle_effects/particle/FlatPlaneParticle;renderVertex(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lorg/joml/Quaternionf;FFFFFFFFI)V"),
            require = 4, allow = 4)
    private void skyweave$clip(@Coerce Object self, VertexConsumer consumer, Quaternionf rotation,
            float x, float y, float z, float xo, float yo, float size, float u, float v, int light, Operation<Void> original) {
        var surface = skyweave$surface; var camera = skyweave$camera;
        if (surface != null && camera != null) {
            var crop = RippleClip.crop(surface.bounds(), rotation, x + camera.x, z + camera.z, size,
                    xo, yo, u, v, getU0(), getU1(), getV0(), getV1());
            if (crop.isPresent()) {
                var corner = crop.get();
                var offset = new Vector3f(corner.xOffset(), corner.yOffset(), 0).rotate(rotation).mul(size);
                original.call(self, consumer, rotation, x, (float) (surface.y() + .01 - camera.y - offset.y), z,
                        corner.xOffset(), corner.yOffset(), size, corner.u(), corner.v(), light);
                return;
            }
        }
        original.call(self, consumer, rotation, x, y, z, xo, yo, size, u, v, light);
    }
}
