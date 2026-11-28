/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Bounded press metadata; native interaction packets and results retain gameplay authority. */
public record SkyboundUsePacket(byte kind,long token,byte hand,byte action) implements CustomPacketPayload {
    public static final byte BEGIN=0,COMPLETE=1,RELEASE=2,NONE=-1;
    public static final Type<SkyboundUsePacket> TYPE=new Type<>(ResourceLocation.parse("skyweave_compat:skybound_use"));
    public static final StreamCodec<RegistryFriendlyByteBuf,SkyboundUsePacket> CODEC=StreamCodec.of(
            (buffer,packet)->{buffer.writeByte(packet.kind);buffer.writeVarLong(packet.token);buffer.writeByte(packet.hand);buffer.writeByte(packet.action);},
            buffer->new SkyboundUsePacket(buffer.readByte(),buffer.readVarLong(),buffer.readByte(),buffer.readByte()));
    public boolean valid(){return kind>=BEGIN && kind<=RELEASE && token>0 && hand>=0 && hand<=1
            && (action==NONE || kind==COMPLETE && action>=1 && action<=3);}
    @Override public Type<SkyboundUsePacket> type(){return TYPE;}
}
