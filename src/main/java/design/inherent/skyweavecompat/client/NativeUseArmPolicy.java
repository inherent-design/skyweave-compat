/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client;

import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;

/** Select the actual using arm; other actions retain their existing pose owners. */
public final class NativeUseArmPolicy {
    private NativeUseArmPolicy() {}

    public static boolean activeUse(ArmPose pose, boolean using, HumanoidArm mainArm,
            InteractionHand usedHand, HumanoidArm evaluatedArm) {
        return using && usedHand != null && (pose == ArmPose.BLOCK || pose == ArmPose.TOOT_HORN)
                && evaluatedArm == (usedHand == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite());
    }
}
