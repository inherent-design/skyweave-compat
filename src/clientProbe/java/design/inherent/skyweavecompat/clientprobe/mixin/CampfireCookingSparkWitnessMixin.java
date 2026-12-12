/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(targets="einstein.subtle_effects.ticking.SparkProviderManager",remap=false)
abstract class CampfireCookingSparkWitnessMixin {
    @WrapMethod(method="tick")
    private static void spark(Level level,RandomSource random,Block block,BlockState state,BlockPos pos,Operation<Void> original){var token=CampfireCookingReview.begin(level,pos,"subtle-sparks");try{original.call(level,random,block,state,pos);}finally{CampfireCookingReview.end(token);}}
}
