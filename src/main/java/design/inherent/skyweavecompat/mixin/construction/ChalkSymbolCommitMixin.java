/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.construction;

import design.inherent.skyweavecompat.construction.ChalkSymbolCommit;
import io.github.mortuusars.chalk.world.chalk.MarkDrawingContext;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "io.github.mortuusars.chalk.network.packet.serverbound.DrawMarkServerboundPacket", remap = false)
abstract class ChalkSymbolCommitMixin {
    @Shadow @Final private MarkDrawingContext drawingContext;

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$validateCommit(PacketFlow flow, Player player, CallbackInfoReturnable<Boolean> cir) {
        if (!ChalkSymbolCommit.admit(flow, player, drawingContext)) cir.setReturnValue(false);
    }
}
