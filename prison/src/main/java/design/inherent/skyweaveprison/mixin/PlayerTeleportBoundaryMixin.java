package design.inherent.skyweaveprison.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import design.inherent.skyweaveprison.PrisonServer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class PlayerTeleportBoundaryMixin {
    // NeoForge posts the travel event after the command event. Validate
    // once all priorities have returned and before native removal or respawn.
    @ModifyExpressionValue(method="changeDimension",at=@At(value="INVOKE",
            target="Lnet/neoforged/neoforge/common/CommonHooks;onTravelToDimension(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/resources/ResourceKey;)Z",
            remap=false),require=1,allow=1)
    private boolean prison$afterTravel(boolean allowed,DimensionTransition transition) {
        return PrisonServer.afterTravel((ServerPlayer)(Object)this,transition,allowed);
    }

    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$beforeDismount(ServerLevel target,double x,double y,double z,float yaw,float pitch,CallbackInfo result) {
        if(PrisonServer.crossingDenied((ServerPlayer)(Object)this,target))result.cancel();
    }
}
