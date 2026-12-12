/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import design.inherent.skyweavecompat.clientprobe.HoseSpecialistReview;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(targets="com.tiviacz.travelersbackpack.common.ServerActions",remap=false)
abstract class HoseServerActionWitnessMixin {
    @WrapMethod(method="switchHoseMode")
    private static void mode(Player player,int mode,Operation<Void> original){original.call(player,mode);HoseSpecialistReview.switched(player,"mode",mode);}
    @WrapMethod(method="toggleHoseTank")
    private static void tank(Player player,int tank,Operation<Void> original){original.call(player,tank);HoseSpecialistReview.switched(player,"tank",tank);}
    @WrapOperation(method="throwPotion",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),require=1)
    private static boolean added(Level level,Entity entity,Operation<Boolean> original){boolean result=original.call(level,entity);HoseSpecialistReview.projectile(level,entity,result);return result;}
}
