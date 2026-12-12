/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import design.inherent.skyweavecompat.clientprobe.DoughPackageReview;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(targets="com.simibubi.create.content.logistics.box.PackageItem",remap=false)
abstract class DoughPackageSpawnWitnessMixin {
    @WrapOperation(method="releaseUsing",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),require=1)
    private boolean added(Level level,Entity entity,Operation<Boolean> original){boolean result=original.call(level,entity);DoughPackageReview.packageAdded(level,entity,result);return result;}
}
