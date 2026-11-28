/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.evandev.reliable_gliders.api.GlidingState;
import com.evandev.reliable_gliders.registry.ModTags;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.SkyboundSharedUse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Match the native server's per-hand glider policy before prediction or packet emission. */
@Mixin(Minecraft.class)
abstract class SkyboundGliderUseMixin {
    private static boolean skyweave$unavailable(Player player,InteractionHand hand){
        return SkyboundSharedUse.sharesHookUse() && GlidingState.isGliding(player) && !player.getItemInHand(hand).is(ModTags.Items.GLIDER_USABLE_ITEMS);
    }
    @WrapOperation(method="startUseItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$block(MultiPlayerGameMode mode,LocalPlayer player,InteractionHand hand,BlockHitResult hit,Operation<InteractionResult> original){
        return skyweave$unavailable(player,hand)?InteractionResult.PASS:original.call(mode,player,hand,hit);
    }
    @WrapOperation(method="startUseItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$item(MultiPlayerGameMode mode,Player player,InteractionHand hand,Operation<InteractionResult> original){
        return skyweave$unavailable(player,hand)?InteractionResult.PASS:original.call(mode,player,hand);
    }
}
