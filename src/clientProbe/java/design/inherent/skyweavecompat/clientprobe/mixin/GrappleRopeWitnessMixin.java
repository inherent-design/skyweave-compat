/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.yyon.grapplinghook.content.entity.grapplinghook.GrapplinghookEntity;
import com.yyon.grapplinghook.util.Vec;
import design.inherent.skyweavecompat.clientprobe.GrappleRopeObservation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(targets="com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController",remap=false)
abstract class GrappleRopeWitnessMixin {
    @Inject(method="applyPlayerMovement",at=@At("HEAD"),require=1)
    private void beforeSwing(CallbackInfo callback){GrappleRopeObservation.swing(false,this);}
    @Inject(method="applyPlayerMovement",at=@At("RETURN"),require=1)
    private void afterSwing(CallbackInfo callback){GrappleRopeObservation.swing(true,this);}
    @Inject(method="calculateClimbingMotion",at=@At("HEAD"),require=1)
    private void beforeClimb(GrapplinghookEntity hook,double distance,double segment,Vec direction,CallbackInfoReturnable<Vec> callback){GrappleRopeObservation.climb(false,this,hook,distance,segment,null);}
    @Inject(method="calculateClimbingMotion",at=@At("RETURN"),require=1)
    private void afterClimb(GrapplinghookEntity hook,double distance,double segment,Vec direction,CallbackInfoReturnable<Vec> callback){GrappleRopeObservation.climb(true,this,hook,distance,segment,callback.getReturnValue());}
}
