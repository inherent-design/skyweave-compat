/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.input.SkyboundSharedUse;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class SkyboundSharedUseMixin {
    @Shadow public ClientLevel level;
    @WrapMethod(method="tick")
    private void skyweave$tick(Operation<Void> original){SkyboundSharedUse.tick(()->original.call());}
    @WrapMethod(method="startUseItem")
    private void skyweave$use(Operation<Void> original){SkyboundSharedUse.use(()->original.call());}
    @ModifyExpressionValue(method="startUseItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$block(InteractionResult result){return SkyboundSharedUse.result(result);}
    @ModifyExpressionValue(method="startUseItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$item(InteractionResult result){return SkyboundSharedUse.result(result);}
    @ModifyExpressionValue(method="startUseItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$entity(InteractionResult result){return SkyboundSharedUse.result(result);}
    @ModifyExpressionValue(method="startUseItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;interactAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/EntityHitResult;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),require=1,allow=1)
    private InteractionResult skyweave$entityAt(InteractionResult result){return SkyboundSharedUse.result(result);}
    @Inject(method="setLevel",at=@At("HEAD"),require=1,allow=1)
    private void skyweave$world(ClientLevel next,ReceivingLevelScreen.Reason reason,CallbackInfo callback){if(level!=next)SkyboundSharedUse.retire();}
}
