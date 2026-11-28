/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.interaction;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import design.inherent.skyweavecompat.interaction.SkyboundUseServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets="net.minecraft.server.network.ServerGamePacketListenerImpl$1")
abstract class SkyboundUseEntityResultMixin {
    @Shadow @Final private ServerGamePacketListenerImpl this$0;
    @ModifyExpressionValue(method="performInteraction",at=@At(value="INVOKE",target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl$EntityInteraction;run(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$result(InteractionResult result){SkyboundUseServer.result(this$0.player,result);return result;}
}
