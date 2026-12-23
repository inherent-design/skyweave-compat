/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.PrisonChalkWalk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe the actual integrated-server handler after the native decision. */
@Mixin(targets = "io.github.mortuusars.chalk.network.packet.serverbound.DestroyMarkServerboundPacket", remap = false)
abstract class PrisonChalkPacketWitnessMixin {
    @Shadow public abstract BlockPos pos();
    @Shadow public abstract Direction face();

    @Inject(method = "handle(Lnet/minecraft/network/protocol/PacketFlow;Lnet/minecraft/world/entity/player/Player;)Z",
            at = @At("RETURN"), require = 1)
    private void prison$observe(PacketFlow flow, Player player, CallbackInfoReturnable<Boolean> result) {
        PrisonChalkWalk.received(player, flow, pos(), face(), result.getReturnValueZ());
    }
}
