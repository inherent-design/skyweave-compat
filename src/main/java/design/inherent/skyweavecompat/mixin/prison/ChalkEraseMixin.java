/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.prison;

import design.inherent.skyweavecompat.prison.PrisonChalk;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A face removal is a separate provider action from mining a mark block. */
@Mixin(targets = "io.github.mortuusars.chalk.network.packet.serverbound.DestroyMarkServerboundPacket", remap = false)
abstract class ChalkEraseMixin {
    @Inject(method = "handle(Lnet/minecraft/network/protocol/PacketFlow;Lnet/minecraft/world/entity/player/Player;)Z",
            at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$validateErasure(PacketFlow flow, Player player, CallbackInfoReturnable<Boolean> result) {
        if (!PrisonChalk.allowErasure(this, flow, player)) result.setReturnValue(false);
    }
}
