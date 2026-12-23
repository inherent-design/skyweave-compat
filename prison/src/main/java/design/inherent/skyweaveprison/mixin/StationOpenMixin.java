/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweaveprison.world.StationUse;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayerGameMode.class)
abstract class StationOpenMixin {
    @WrapMethod(method="useItemOn")
    private InteractionResult prison$open(ServerPlayer actor,Level level,ItemStack stack,InteractionHand hand,
                                          BlockHitResult hit,Operation<InteractionResult> original) {
        var station=StationUse.capture(actor,level,hit.getBlockPos());
        return StationUse.open(station,actor,hand,()->original.call(actor,level,stack,hand,hit));
    }
}
