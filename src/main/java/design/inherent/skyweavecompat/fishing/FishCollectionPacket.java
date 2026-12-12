package design.inherent.skyweavecompat.fishing;

import io.netty.handler.codec.DecoderException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Bounded read-only records query/page. Client requests contain no specimen or award fields. */
public record FishCollectionPacket(int offset, CompoundTag page) implements CustomPacketPayload {
    public static final Type<FishCollectionPacket> TYPE = new Type<>(ResourceLocation.parse("skyweave_compat:fish_collection"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FishCollectionPacket> CODEC = StreamCodec.of(
            (buffer, packet) -> { buffer.writeVarInt(packet.offset); buffer.writeBoolean(packet.page != null); if (packet.page != null) buffer.writeNbt(packet.page); },
            buffer -> {
                if (buffer.readableBytes() > 65536) throw new DecoderException("Fishing collection payload exceeds 64 KiB");
                return new FishCollectionPacket(buffer.readVarInt(), buffer.readBoolean() ? buffer.readNbt() : null);
            });
    public FishCollectionPacket {
        if (offset < 0 || offset > FishRecords.MAX_RECORDS || offset % 20 != 0)
            throw new IllegalArgumentException("Invalid fishing collection page offset");
        if (page != null) {
            if (page.getInt("schema") != 1 || !page.hasUUID("owner") || page.getInt("offset") != offset
                    || page.getInt("total") < 0 || page.getInt("total") > FishRecords.MAX_RECORDS
                    || page.getList("records", Tag.TAG_COMPOUND).size() > 20)
                throw new IllegalArgumentException("Invalid fishing collection page");
            page = page.copy();
        }
    }
    @Override public CompoundTag page() { return page == null ? null : page.copy(); }
    @Override public Type<FishCollectionPacket> type() { return TYPE; }
}
