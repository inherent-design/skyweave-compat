package design.inherent.skyweavecompat.recovery;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Names the native inventory snapshot immediately preceding this notice in one bundle. */
public record GraveInventoryNotice(UUID player, int stateId) implements CustomPacketPayload {
    public static final Type<GraveInventoryNotice> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("skyweave_compat", "grave_inventory_restored"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GraveInventoryNotice> CODEC = StreamCodec.of(
            (buffer, value) -> { buffer.writeUUID(value.player); buffer.writeVarInt(value.stateId); },
            buffer -> new GraveInventoryNotice(buffer.readUUID(), buffer.readVarInt()));

    public GraveInventoryNotice {
        if (player == null || stateId < 0 || stateId > 32767)
            throw new IllegalArgumentException("Invalid grave inventory snapshot identity");
    }

    @Override public Type<GraveInventoryNotice> type() { return TYPE; }
}
