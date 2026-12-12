/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value=CampfireBlock.class,remap=false)
abstract class CampfireCookingBlockWitnessMixin {
    @WrapMethod(method="animateTick")
    private void animate(BlockState state,Level level,BlockPos pos,RandomSource random,Operation<Void> original){var token=CampfireCookingReview.begin(level,pos,"native-animate");try{original.call(state,level,pos,random);}finally{CampfireCookingReview.end(token);}}
    @WrapMethod(method="dowse")
    private static void dowse(Entity entity,LevelAccessor level,BlockPos pos,BlockState state,Operation<Void> original){var token=CampfireCookingReview.begin(level,pos,"native-douse");try{original.call(entity,level,pos,state);}finally{CampfireCookingReview.end(token);}}
    @WrapMethod(method="placeLiquid")
    private boolean liquid(LevelAccessor level,BlockPos pos,BlockState state,FluidState fluid,Operation<Boolean> original){boolean result=original.call(level,pos,state,fluid);CampfireCookingReview.liquid(level,pos,result);return result;}
}
