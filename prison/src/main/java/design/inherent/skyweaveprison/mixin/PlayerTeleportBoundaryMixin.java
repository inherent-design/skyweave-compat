package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class PlayerTeleportBoundaryMixin {
    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$beforeDismount(ServerLevel target,double x,double y,double z,float yaw,float pitch,CallbackInfo result) {
        if(PrisonServer.crossingDenied((ServerPlayer)(Object)this,target))result.cancel();
    }
}
