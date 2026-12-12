/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import design.inherent.skyweavecompat.clientprobe.CampfireSmokeReview;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=CampfireBlock.class,remap=false)
abstract class CampfireMakeWitnessMixin {
    @Inject(method="makeParticles",at=@At("HEAD"),require=1)
    private static void make(Level level,BlockPos pos,boolean signal,boolean extra,CallbackInfo ci){CampfireSmokeReview.make(level,pos);}
}
