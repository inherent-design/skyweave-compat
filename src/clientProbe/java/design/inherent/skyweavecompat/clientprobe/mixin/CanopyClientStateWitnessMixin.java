/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.diggydwarff.parachutist.ParachuteState;
import design.inherent.skyweavecompat.clientprobe.ClientCanopyLanding;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ParachuteState.class,remap=false)
abstract class CanopyClientStateWitnessMixin {
    @Inject(method="applyClientState",at=@At("HEAD"),require=1,allow=1)
    private static void before(Player player,boolean open,int age,CallbackInfo ci) {ClientCanopyLanding.nativeState(player,open,age,false);}
    @Inject(method="applyClientState",at=@At("RETURN"),require=1,allow=1)
    private static void after(Player player,boolean open,int age,CallbackInfo ci) {ClientCanopyLanding.nativeState(player,open,age,true);}
}
