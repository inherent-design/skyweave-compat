package design.inherent.skyweavecompat.mixin.prison;

import design.inherent.skyweaveprison.PrisonContent;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="tschipp.carryon.common.carry.PickupHandler",remap=false)
abstract class CarryOnPrisonProtectionMixin {
    @Inject(method="canCarryGeneral(Lnet/minecraft/server/level/ServerPlayer;)Z",at=@At("HEAD"),cancellable=true,require=1)
    private static void skyweave$noPickup(ServerPlayer player,CallbackInfoReturnable<Boolean> result) {
        if(player.level().dimension().equals(PrisonContent.DIMENSION))result.setReturnValue(false);
    }
}
