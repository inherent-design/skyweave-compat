/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.FishingMotionTrace;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/** Read native state before/after its original step; never supplies a clock or simulation value. */
@Pseudo
@Mixin(targets = "com.pockyl.handson_fishing.client.rod.CatchSwing", remap = false)
abstract class FishingSwingWitnessMixin {
    @Shadow @Final private static Map<Integer, ?> SWINGS;

    @WrapMethod(method = "hang")
    private static Vec3 hang(int id, Vec3 seed, Vec3 anchor, Operation<Vec3> original) {
        Object token = FishingMotionTrace.swingBefore(id, seed, anchor, SWINGS.get(id));
        Vec3 result = original.call(id, seed, anchor);
        FishingMotionTrace.swingAfter(token, SWINGS.get(id), result); return result;
    }
}
