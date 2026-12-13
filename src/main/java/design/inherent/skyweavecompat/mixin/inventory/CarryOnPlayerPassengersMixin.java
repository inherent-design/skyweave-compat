/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Publish the original authoritative passenger snapshot to the player acting as its vehicle. */
@Mixin(ServerEntity.class)
abstract class CarryOnPlayerPassengersMixin {
    @Shadow @Final private Entity entity;
    @Shadow private void broadcastAndSend(Packet<?> packet) { throw new AssertionError("Native shadow must replace its stub"); }
    @WrapOperation(method = "sendChanges", at = @At(value = "INVOKE", target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"),
            slice = @Slice(from = @At(value = "NEW", target = "net/minecraft/network/protocol/game/ClientboundSetPassengersPacket"),
                    to = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ServerEntity;lastPassengers:Ljava/util/List;", opcode = 181)), require = 1, allow = 1)
    private void skyweave$includeVehiclePlayer(Consumer<Packet<?>> recipients, Object value, Operation<Void> original) {
        if (entity instanceof ServerPlayer && value instanceof ClientboundSetPassengersPacket packet)
            broadcastAndSend(packet);
        else original.call(recipients, value);
    }
}
