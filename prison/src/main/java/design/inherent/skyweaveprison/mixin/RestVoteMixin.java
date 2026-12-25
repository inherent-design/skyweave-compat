/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonRest;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class RestVoteMixin {
    // A level starts with zero votes. Keep that count at zero even for one
    // player and a 0% gamerule (SleepStatus.sleepersNeeded has a minimum of one).
    @Inject(method="updateSleepingPlayerList",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$ignoreRest(CallbackInfo callback) {
        if(PrisonRest.active((ServerLevel)(Object)this)) callback.cancel();
    }
}
