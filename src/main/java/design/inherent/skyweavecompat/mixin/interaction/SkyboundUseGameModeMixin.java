/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.interaction;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.interaction.SkyboundUseServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayerGameMode.class)
abstract class SkyboundUseGameModeMixin {
    @WrapMethod(method="useItemOn")
    private InteractionResult skyweave$block(ServerPlayer player,Level level,ItemStack stack,InteractionHand hand,BlockHitResult hit,Operation<InteractionResult> original){
        var result=original.call(player,level,stack,hand,hit);SkyboundUseServer.result(player,result);return result;
    }
    @WrapMethod(method="useItem")
    private InteractionResult skyweave$item(ServerPlayer player,Level level,ItemStack stack,InteractionHand hand,Operation<InteractionResult> original){
        var result=original.call(player,level,stack,hand);SkyboundUseServer.result(player,result);return result;
    }
}
