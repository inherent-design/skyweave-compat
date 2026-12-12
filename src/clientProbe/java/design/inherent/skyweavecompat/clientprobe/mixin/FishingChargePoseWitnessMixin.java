/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.FishingChargeReview;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Pseudo
@Mixin(targets="com.pockyl.handson_fishing.client.rod.CastMotion",remap=false)
abstract class FishingChargePoseWitnessMixin {
    @Inject(method="pose",at=@At("RETURN"),require=1)
    private static void returned(Player actor,float partial,CallbackInfoReturnable<Object> ci){FishingChargeReview.pose(actor,partial,ci.getReturnValue());}
}
