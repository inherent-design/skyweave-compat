package design.inherent.skyweaveprison;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Negotiated presence only. Travel requires a client that understands Prison content. */
public record PrisonChannel() implements CustomPacketPayload {
    public static final Type<PrisonChannel> TYPE=new Type<>(PrisonContent.id("travel"));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        StreamCodec<RegistryFriendlyByteBuf,PrisonChannel> codec=StreamCodec.unit(new PrisonChannel());
        event.registrar("1").optional().playToClient(TYPE,codec,(packet,context)->{});
    }
}
