/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.CampfireSmokeReview;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value=CampfireBlockEntity.class,remap=false)
abstract class CampfireTickWitnessMixin {
    @WrapMethod(method="particleTick")
    private static void tick(Level level,BlockPos pos,BlockState state,CampfireBlockEntity tile,Operation<Void> original){boolean token=CampfireSmokeReview.begin(level,pos);var cooking=CampfireCookingReview.begin(level,pos,"native-food-particle-tick");try{original.call(level,pos,state,tile);}finally{CampfireCookingReview.end(cooking);CampfireSmokeReview.end(token);}}
    @WrapOperation(method="cookTick",at=@At(value="INVOKE",target="Lnet/minecraft/world/Containers;dropItemStack(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V"),require=1)
    private static void cooked(Level level,double x,double y,double z,ItemStack stack,Operation<Void> original){CampfireCookingReview.cookDrop(level,x,y,z,stack);original.call(level,x,y,z,stack);}
}
