/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.CampfireCookingReview;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
@Mixin(value=BucketItem.class,remap=false)
abstract class CampfireCookingBucketWitnessMixin {
    @WrapMethod(method="playEmptySound")
    private void empty(Player player,LevelAccessor level,BlockPos pos,Operation<Void> original){var token=CampfireCookingReview.begin(level,pos,"native-bucket-empty");try{original.call(player,level,pos);}finally{CampfireCookingReview.end(token);}}
}
