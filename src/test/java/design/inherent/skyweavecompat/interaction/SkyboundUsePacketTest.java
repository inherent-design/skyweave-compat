/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.interaction;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkyboundUsePacketTest {
    @Test void boundedPressMetadataRoundTripsAtTokenAndHandBoundaries(){
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try{
            for(long token:new long[]{1,Long.MAX_VALUE})for(byte hand:new byte[]{0,1})for(byte action:new byte[]{-1,1,2,3}){
                var packet=new SkyboundUsePacket(SkyboundUsePacket.COMPLETE,token,hand,action);assertTrue(packet.valid());
                buffer.clear();SkyboundUsePacket.CODEC.encode(buffer,packet);assertTrue(buffer.readableBytes()<=12);
                assertEquals(packet,SkyboundUsePacket.CODEC.decode(buffer));assertEquals(0,buffer.readableBytes());
            }
        }finally{buffer.release();}
    }
    @Test void onlyCompletionCanRequestNativeThrowActions(){
        for(byte kind:new byte[]{SkyboundUsePacket.BEGIN,SkyboundUsePacket.RELEASE}){
            assertTrue(new SkyboundUsePacket(kind,1,(byte)0,(byte)-1).valid());
            for(byte action:new byte[]{0,1,2,3,4})assertFalse(new SkyboundUsePacket(kind,1,(byte)0,action).valid());
        }
        for(byte action:new byte[]{Byte.MIN_VALUE,0,4,Byte.MAX_VALUE})
            assertFalse(new SkyboundUsePacket(SkyboundUsePacket.COMPLETE,1,(byte)0,action).valid());
    }
    @Test void invalidSourceAndTruncatedMetadataCannotBecomeARequest(){
        assertFalse(new SkyboundUsePacket((byte)-1,1,(byte)0,(byte)-1).valid());
        assertFalse(new SkyboundUsePacket((byte)3,1,(byte)0,(byte)-1).valid());
        for(long token:new long[]{0,-1,Long.MIN_VALUE})assertFalse(new SkyboundUsePacket((byte)0,token,(byte)0,(byte)-1).valid());
        for(byte hand:new byte[]{-1,2,Byte.MAX_VALUE})assertFalse(new SkyboundUsePacket((byte)0,1,hand,(byte)-1).valid());
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try{buffer.writeByte(0);buffer.writeVarLong(1);assertThrows(IndexOutOfBoundsException.class,()->SkyboundUsePacket.CODEC.decode(buffer));}
        finally{buffer.release();}
    }
}
