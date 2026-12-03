/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.HeldMeshTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.immediate.model.EntityRenderer", remap = false)
abstract class HeldReviewSodiumCuboidWitnessMixin {
    @WrapMethod(method = "renderCuboid", remap = false)
    private static void cuboid(PoseStack.Pose pose, @Coerce Object writer, @Coerce Object cuboid,
            int light, int overlay, int color, Operation<Void> original) {
        Object token = HeldMeshTrace.beginCuboid(pose, cuboid); boolean returned = false;
        try { original.call(pose, writer, cuboid, light, overlay, color); returned = true; }
        finally { HeldMeshTrace.endCuboid(token, pose, returned); }
    }
    @WrapMethod(method = "emitQuads", remap = false)
    private static int emitted(long address, @Coerce Object cuboid, int light, int overlay, Operation<Integer> original) {
        int count = original.call(address, cuboid, light, overlay);
        HeldMeshTrace.emitted(address, count); return count;
    }
}
