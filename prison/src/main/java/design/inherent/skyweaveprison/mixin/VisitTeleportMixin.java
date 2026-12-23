package design.inherent.skyweaveprison.mixin;

import design.inherent.skyweaveprison.PrisonServer;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class VisitTeleportMixin {
    @Shadow public ServerPlayer player;
    @Inject(method="teleport(DDDFFLjava/util/Set;)V",at=@At("HEAD"),require=1)
    private void prison$interruptSweep(double x,double y,double z,float yaw,float pitch,
                                        Set<RelativeMovement> relative,CallbackInfo callback) {
        PrisonServer.interruptSweep(player);
    }
}
