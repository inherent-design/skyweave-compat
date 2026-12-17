package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonServer;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native direct teleport otherwise copies entities or dismounts players before the travel event. */
@Mixin({Entity.class,ServerPlayer.class})
abstract class TravelBoundaryMixin {
    @Inject(method="changeDimension",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$dimension(DimensionTransition transition,CallbackInfoReturnable<Entity> result) {
        if(PrisonServer.crossingDenied((Entity)(Object)this,transition.newLevel()))result.setReturnValue(null);
    }
    @Inject(method="teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z",at=@At("HEAD"),cancellable=true,require=1)
    private void prison$direct(ServerLevel target,double x,double y,double z,Set<RelativeMovement> relative,float yaw,float pitch,CallbackInfoReturnable<Boolean> result) {
        if(PrisonServer.crossingDenied((Entity)(Object)this,target))result.setReturnValue(false);
    }
}
