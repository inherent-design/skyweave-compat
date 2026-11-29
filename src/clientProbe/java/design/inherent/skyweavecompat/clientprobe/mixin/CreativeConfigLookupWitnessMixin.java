/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.CreativeConfigTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="team.creative.creativecore.common.config.holder.ConfigHolder",remap=false)
abstract class CreativeConfigLookupWitnessMixin {
    @Inject(method="getField(Ljava/lang/String;)Lteam/creative/creativecore/common/config/key/ConfigKey;",at=@At("HEAD"),require=1)
    private void before(String name,CallbackInfoReturnable<Object> callback){CreativeConfigTrace.lookup("lookup-begin",this,name,null);}
    @Inject(method="getField(Ljava/lang/String;)Lteam/creative/creativecore/common/config/key/ConfigKey;",at=@At("RETURN"),require=1)
    private void after(String name,CallbackInfoReturnable<Object> callback){CreativeConfigTrace.lookup("lookup-return",this,name,callback.getReturnValue());}
}
