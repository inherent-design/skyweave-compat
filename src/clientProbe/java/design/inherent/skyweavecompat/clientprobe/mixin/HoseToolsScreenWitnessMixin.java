/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.HoseSpecialistReview;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="com.tiviacz.travelersbackpack.client.screens.ToolsScreen",remap=false)
abstract class HoseToolsScreenWitnessMixin {
    @Inject(method="selectHoseAction",at=@At("HEAD"),require=1)
    private void selected(Player player,int index,CallbackInfo ci){HoseSpecialistReview.selected(player,index);}
}
