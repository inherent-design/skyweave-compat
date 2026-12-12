/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The catcher was already credited before the native online-member sharing loop. */
@Pseudo
@Mixin(targets = "com.wdiscute.starcatcher.compat.FTBTeamsCompat", remap = false)
public abstract class StarcatcherTeamCatchMixin {
    @ModifyExpressionValue(method = "awardToTeam", at = @At(value = "INVOKE",
            target = "Ljava/util/UUID;equals(Ljava/lang/Object;)Z"), require = 1, allow = 1)
    private static boolean skyweave$otherMember(boolean sameCatcher) {
        return !sameCatcher;
    }
}
