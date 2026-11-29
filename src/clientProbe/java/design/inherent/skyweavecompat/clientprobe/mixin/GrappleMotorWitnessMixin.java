/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController;
import com.yyon.grapplinghook.util.Vec;
import design.inherent.skyweavecompat.clientprobe.GrapplePoweredObservation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="com.yyon.grapplinghook.client.physics.controller.MotorBehavior",remap=false)
abstract class GrappleMotorWitnessMixin {
    @Inject(method="apply",at=@At("HEAD"),require=1)
    private static void before(GrapplingHookPhysicsController controller,Vec position,Vec look,Entity actor,Vec pull,boolean contact,CallbackInfo callback){GrapplePoweredObservation.motor(false,controller);}
    @Inject(method="apply",at=@At("RETURN"),require=1)
    private static void after(GrapplingHookPhysicsController controller,Vec position,Vec look,Entity actor,Vec pull,boolean contact,CallbackInfo callback){GrapplePoweredObservation.motor(true,controller);}
}
