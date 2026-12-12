/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(targets="einstein.subtle_effects.init.ModBlockTickers",remap=false)
abstract class CampfireCookingSubtleWitnessMixin {
    @WrapMethod(method="lambda$init$24")
    private static void sizzle(BlockState state,Level level,BlockPos pos,RandomSource random,Operation<Void> original){var token=CampfireCookingReview.begin(level,pos,"subtle-cooking-sizzle");try{original.call(state,level,pos,random);}finally{CampfireCookingReview.end(token);}}
}
