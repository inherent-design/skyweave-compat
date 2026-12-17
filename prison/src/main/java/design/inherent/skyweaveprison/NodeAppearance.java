package design.inherent.skyweaveprison;

import java.util.*;
import java.util.function.Consumer;
import design.inherent.skyweaveprison.state.PrisonData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Each receiver gets only their own awakened positions; no other player's progress is sent. */
public record NodeAppearance(Set<BlockPos> awakened) implements CustomPacketPayload {
    public static final Type<NodeAppearance> TYPE=new Type<>(PrisonContent.id("node_appearance"));
    public static Consumer<NodeAppearance> client=ignored->{};
    public NodeAppearance { awakened=Set.copyOf(awakened); if(awakened.size()>128)throw new IllegalArgumentException("Too many node appearances"); }
    public static final StreamCodec<RegistryFriendlyByteBuf,NodeAppearance> CODEC=new StreamCodec<>() {
        @Override public NodeAppearance decode(RegistryFriendlyByteBuf buffer) {
            int count=buffer.readVarInt();if(count<0||count>128)throw new IllegalArgumentException("Invalid node appearance count");
            var values=new HashSet<BlockPos>();for(int i=0;i<count;i++)values.add(buffer.readBlockPos());return new NodeAppearance(values);
        }
        @Override public void encode(RegistryFriendlyByteBuf buffer,NodeAppearance packet) {
            buffer.writeVarInt(packet.awakened.size());packet.awakened.forEach(buffer::writeBlockPos);
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE,CODEC,(packet,context)->context.enqueueWork(()->client.accept(packet)));
    }
    public static void send(ServerPlayer player) {
        if(!player.connection.hasChannel(TYPE))return;
        var ledger=PrisonData.get(player.server).ledger();var positions=new HashSet<BlockPos>();
        ledger.nodes().forEach((id,node)->{if(ledger.state(player.getUUID(),id).awakened())positions.add(new BlockPos(node.position().x(),node.position().y(),node.position().z()));});
        PacketDistributor.sendToPlayer(player,new NodeAppearance(positions));
    }
}
