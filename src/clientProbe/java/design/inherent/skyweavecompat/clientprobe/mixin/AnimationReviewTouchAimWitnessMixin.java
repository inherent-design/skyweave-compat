/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.clientprobe.ClientAnimationReviewProbe;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Observe the actual selected/support native receivers without changing native IK or clocks. */
@Pseudo
@Mixin(targets = "strm.touchnmotion.blockuse.BlockUse", remap = false)
abstract class AnimationReviewTouchAimWitnessMixin {
    @WrapOperation(method = "aimArm(Ljava/util/UUID;Ljava/util/function/Function;)V",
            at = @At(value = "INVOKE", target = "Lstrm/emfcompat/core/ik/OneBoneIK;turnTowards(Lnet/minecraft/client/model/geom/ModelPart;Lorg/joml/Vector3fc;FZ)V"),
            require = 2, allow = 2)
    private static void observe(ModelPart part, Vector3fc grip, float weight, boolean zeroRoll,
            Operation<Void> original, @Local(argsOnly = true) UUID actorId) {
        var row = ClientAnimationReviewProbe.beginNativeArmAim(actorId, part, grip, weight, zeroRoll);
        boolean returned = false;
        try { original.call(part, grip, weight, zeroRoll); returned = true; }
        finally { ClientAnimationReviewProbe.endNativeArmAim(row, part, returned); }
    }
}
