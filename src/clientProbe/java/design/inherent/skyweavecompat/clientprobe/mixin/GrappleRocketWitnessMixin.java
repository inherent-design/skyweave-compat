/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.yyon.grapplinghook.client.physics.controller.GrapplingHookPhysicsController;
import com.yyon.grapplinghook.util.Vec;
import design.inherent.skyweavecompat.clientprobe.GrapplePoweredObservation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=GrapplingHookPhysicsController.class,remap=false)
abstract class GrappleRocketWitnessMixin {
    @Inject(method="rocket",at=@At("HEAD"),require=1)
    private void before(Entity actor,CallbackInfoReturnable<Vec> callback){GrapplePoweredObservation.rocket(false,(GrapplingHookPhysicsController)(Object)this,null);}
    @Inject(method="rocket",at=@At("RETURN"),require=1)
    private void after(Entity actor,CallbackInfoReturnable<Vec> callback){GrapplePoweredObservation.rocket(true,(GrapplingHookPhysicsController)(Object)this,callback.getReturnValue());}
}
