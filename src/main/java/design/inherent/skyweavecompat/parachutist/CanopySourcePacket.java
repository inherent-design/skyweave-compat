/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.parachutist;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Server-to-client selected payload only; clients have no source-selection command. */
public record CanopySourcePacket(int entityId, UUID playerId, ResourceLocation dimension, ItemStack canopy) implements CustomPacketPayload {
    public static final Type<CanopySourcePacket> TYPE = new Type<>(ResourceLocation.parse("skyweave_compat:canopy_source"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CanopySourcePacket> CODEC = StreamCodec.of((buffer, packet) -> {
        buffer.writeVarInt(packet.entityId); buffer.writeUUID(packet.playerId); buffer.writeResourceLocation(packet.dimension);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, packet.canopy);
    }, buffer -> new CanopySourcePacket(buffer.readVarInt(), buffer.readUUID(), buffer.readResourceLocation(), ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer)));
    public CanopySourcePacket {
        if (entityId < 0 || playerId == null || dimension == null || canopy == null
                || !canopy.isEmpty() && (canopy.getCount() != 1 || !CanopyModule.isAssembly(canopy)))
            throw new IllegalArgumentException("Invalid canopy source payload");
        canopy = canopy.copy();
    }
    @Override public Type<CanopySourcePacket> type() { return TYPE; }
}
