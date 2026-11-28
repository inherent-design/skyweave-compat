/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.wingsuit;

import design.inherent.skyweavecompat.probe.WingsuitSessionProbe;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class WingsuitPacketTraceMixin {
    @Shadow public ServerPlayer player;
    @Inject(method = "handleMovePlayer", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$movementHead(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        WingsuitSessionProbe.movement(player, packet, false);
    }
    @Inject(method = "handleMovePlayer", at = @At("RETURN"), require = 1)
    private void skyweave$movementReturn(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
        WingsuitSessionProbe.movement(player, packet, true);
    }
    @Inject(method = "handlePlayerCommand", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$commandHead(ServerboundPlayerCommandPacket packet, CallbackInfo callback) {
        WingsuitSessionProbe.command(player, packet, false);
    }
    @Inject(method = "handlePlayerCommand", at = @At("RETURN"), require = 1)
    private void skyweave$commandReturn(ServerboundPlayerCommandPacket packet, CallbackInfo callback) {
        WingsuitSessionProbe.command(player, packet, true);
    }
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$nativeCorrection(double x, double y, double z, float yaw, float pitch,
            java.util.Set<net.minecraft.world.entity.RelativeMovement> relative, CallbackInfo callback) {
        WingsuitSessionProbe.correction(player, x, y, z);
    }
    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("RETURN"), require = 1)
    private void skyweave$nativeCorrectionReturn(double x, double y, double z, float yaw, float pitch,
            java.util.Set<net.minecraft.world.entity.RelativeMovement> relative, CallbackInfo callback) {
        WingsuitSessionProbe.correctionReturned(player);
    }
}
