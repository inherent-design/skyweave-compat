package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.wdiscute.starcatcher.data.network.CBFishCaughtNotifsPayload;
import com.wdiscute.starcatcher.fish.FishApi;
import design.inherent.skyweavecompat.fishing.FishCatchNotice;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import design.inherent.skyweavecompat.fishing.PhysicalMeasurements;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Replace only a known prospective HOF catch's display payload; retain every native award and fallback. */
@Mixin(targets = "com.wdiscute.starcatcher.data.FishCaughtCounter", remap = false)
abstract class StarcatcherCatchNoticeMixin {
    @WrapOperation(method = "awardFishCaughtCounter", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/network/PacketDistributor;sendToPlayer(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"), require = 1, allow = 1)
    private static void skyweave$actualCatch(ServerPlayer player, CustomPacketPayload payload, CustomPacketPayload[] extras,
            Operation<Void> original) {
        var fish = PhysicalMeasurements.landingFish();
        if (fish != null && payload instanceof CBFishCaughtNotifsPayload notice
                && player.connection != null && player.connection.hasChannel(FishCatchNotice.TYPE)) {
            var specimen = FishSpecimens.read(fish);
            var key = FishApi.getKey(player.level(), notice.fp());
            if (specimen.isPresent() && key != null) {
                original.call(player, new FishCatchNotice(fish.getHoverName(), specimen.get().golden(specimen.get().golden() || notice.golden()),
                        key, notice.displayToast(), notice.golden()), extras);
                return;
            }
        }
        original.call(player, payload, extras);
    }
}
