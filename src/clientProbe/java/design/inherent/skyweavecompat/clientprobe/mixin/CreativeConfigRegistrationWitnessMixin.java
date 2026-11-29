/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.CreativeConfigTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="team.creative.creativecore.common.config.holder.ConfigHolderDynamic",remap=false)
abstract class CreativeConfigRegistrationWitnessMixin {
    @Inject(method="registerValue(Ljava/lang/String;Ljava/lang/Object;Lteam/creative/creativecore/common/config/sync/ConfigSynchronization;ZZ)Lteam/creative/creativecore/common/config/holder/ConfigHolderDynamic;",at=@At("HEAD"),require=1)
    private void before(String name,Object value,@Coerce Object synchronization,boolean restart,boolean hidden,CallbackInfoReturnable<Object> callback){CreativeConfigTrace.registration("registration-begin",this,name,value);}
    @Inject(method="registerValue(Ljava/lang/String;Ljava/lang/Object;Lteam/creative/creativecore/common/config/sync/ConfigSynchronization;ZZ)Lteam/creative/creativecore/common/config/holder/ConfigHolderDynamic;",at=@At("RETURN"),require=1)
    private void after(String name,Object value,@Coerce Object synchronization,boolean restart,boolean hidden,CallbackInfoReturnable<Object> callback){CreativeConfigTrace.registration("registration-return",this,name,value);}
}
