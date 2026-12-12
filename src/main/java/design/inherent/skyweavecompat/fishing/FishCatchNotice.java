package design.inherent.skyweavecompat.fishing;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client display facts from the delivered specimen, with no award or client write route. */
public record FishCatchNotice(Component name, FishSpecimen specimen, ResourceLocation profile, boolean discovery, boolean goldenEvent) implements CustomPacketPayload {
    public FishCatchNotice(Component name, FishSpecimen specimen, ResourceLocation profile, boolean discovery) {
        this(name, specimen, profile, discovery, specimen.golden());
    }
    public static final Type<FishCatchNotice> TYPE = new Type<>(ResourceLocation.parse("skyweave_compat:fish_catch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FishCatchNotice> CODEC = StreamCodec.of(
            (buffer, packet) -> {
                ComponentSerialization.STREAM_CODEC.encode(buffer, packet.name);
                buffer.writeNbt(FishSpecimens.encode(packet.specimen));
                buffer.writeResourceLocation(packet.profile); buffer.writeBoolean(packet.discovery); buffer.writeBoolean(packet.goldenEvent);
            }, buffer -> {
                if (buffer.readableBytes() > 65536) throw new DecoderException("Fish catch notice exceeds 64 KiB");
                var name = ComponentSerialization.STREAM_CODEC.decode(buffer);
                var tag = buffer.readNbt();
                if (tag == null) throw new DecoderException("Missing fish catch specimen");
                return new FishCatchNotice(name, FishSpecimens.read(tag)
                        .orElseThrow(() -> new DecoderException("Unsupported fish catch specimen")),
                        buffer.readResourceLocation(), buffer.readBoolean(), buffer.readBoolean());
            });
    public FishCatchNotice {
        java.util.Objects.requireNonNull(specimen);
        java.util.Objects.requireNonNull(profile);
        name = java.util.Objects.requireNonNull(name).copy();
    }
    @Override public Component name() { return name.copy(); }
    @Override public Type<FishCatchNotice> type() { return TYPE; }
}
