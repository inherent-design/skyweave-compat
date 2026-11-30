package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.flashback.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingChunkValidatorTest {
    @TempDir Path root;
    static final List<String> NAMES=List.of("flashback:action/next_tick","flashback:action/level_chunk_cached","test:opaque");
    static void varint(DataOutputStream out,int n)throws IOException{while((n&~127)!=0){out.writeByte((n&127)|128);n>>>=7;}out.writeByte(n);}
    static byte[] frame(int id,byte...body)throws IOException{var b=new ByteArrayOutputStream();var o=new DataOutputStream(b);varint(o,id);o.writeInt(body.length);o.write(body);return b.toByteArray();}
    static byte[] chunk(byte[] snapshot,byte[]...actions)throws IOException{
        var b=new ByteArrayOutputStream();var o=new DataOutputStream(b);o.writeInt(RecordingChunkValidator.MAGIC);varint(o,NAMES.size());
        for(String name:NAMES){byte[] bytes=name.getBytes(java.nio.charset.StandardCharsets.UTF_8);varint(o,bytes.length);o.write(bytes);}
        o.writeInt(snapshot.length);o.write(snapshot);for(var action:actions)o.write(action);return b.toByteArray();
    }
    Path write(byte[] bytes)throws IOException{Path p=root.resolve(UUID.randomUUID()+".bin");Files.write(p,bytes);return p;}
    @Test void completeTicksAndCacheRequirementsComeFromEncodedData()throws Exception{
        var p=write(chunk(frame(1,(byte)0),frame(2,(byte)4),frame(0),frame(1,(byte)1),frame(0)));
        var r=RecordingChunkValidator.validate(p,Set.copyOf(NAMES),i->i<2,()->false);
        assertEquals(2,r.completeTicks());assertEquals(Files.size(p),r.prefixBytes());assertEquals(Map.of(0,1),r.cacheMaxOrdinals());assertEquals("COMPLETE",r.stopCode());
    }
    @Test void incompleteTailCannotWidenTickRangeOrCacheCopy()throws Exception{
        var first=chunk(frame(1,(byte)0),frame(0));var tail=frame(1,(byte)3);
        var p=write(chunk(frame(1,(byte)0),frame(0),tail,new byte[]{2,0,0,0,5,1}));
        var r=RecordingChunkValidator.validate(p,Set.copyOf(NAMES),i->true,()->false);
        assertEquals(1,r.completeTicks());assertEquals(first.length,r.prefixBytes());assertEquals(Map.of(0,0),r.cacheMaxOrdinals());assertEquals("INCOMPLETE_ACTION",r.stopCode());
    }
    @Test void missingCacheInSnapshotRefusesRecoveryButMissingCacheInLaterTickKeepsCompletePrefix()throws Exception{
        var bad=write(chunk(frame(1,(byte)9),frame(0)));
        assertEquals("MISSING_CACHE_REFERENCE",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingChunkValidator.validate(bad,Set.copyOf(NAMES),i->false,()->false)).code());
        var p=write(chunk(frame(2,(byte)1),frame(0),frame(1,(byte)9),frame(0)));
        var r=RecordingChunkValidator.validate(p,Set.copyOf(NAMES),i->false,()->false);assertEquals(1,r.completeTicks());assertEquals("MISSING_CACHE_REFERENCE",r.stopCode());
    }
    @Test void unfinishedSnapshotAndNoCompletedTickAreDifferentRefusals()throws Exception{
        var bytes=chunk(frame(2,(byte)3),frame(0));bytes=Arrays.copyOf(bytes,bytes.length-7);var p=write(bytes);
        assertThrows(RecordingChunkValidator.Refused.class,()->RecordingChunkValidator.validate(p,Set.copyOf(NAMES),i->true,()->false));
        var noTick=write(chunk(frame(2,(byte)1),frame(2,(byte)2)));
        assertEquals("NO_COMPLETE_TICK",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingChunkValidator.validate(noTick,Set.copyOf(NAMES),i->true,()->false)).code());
    }
    @Test void cancellationAndUnavailableActionsNeverReturnAnApparentlyUsablePrefix()throws Exception{
        var p=write(chunk(frame(2,(byte)1),frame(0)));
        assertEquals("CANCELLED",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingChunkValidator.validate(p,Set.copyOf(NAMES),i->true,()->true)).code());
        assertEquals("ACTIONS_UNAVAILABLE",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingChunkValidator.validate(p,Set.of(NAMES.getFirst()),i->true,()->false)).code());
    }
    @Test void cachePrefixExcludesTruncatedUnreferencedTailWithoutRenumbering()throws Exception{
        var folder=Files.createDirectory(root.resolve("level_chunk_caches"));
        try(var out=new DataOutputStream(Files.newOutputStream(folder.resolve("0")))){out.writeInt(2);out.write(new byte[]{7,8});out.writeInt(9);out.writeByte(1);}
        var index=new RecordingCacheIndex(root,()->false);assertTrue(index.contains(0));assertFalse(index.contains(1));assertEquals(6,index.prefixBytes(0,0));
        assertThrows(RecordingChunkValidator.Refused.class,()->index.prefixBytes(0,1));
    }
    @Test void nativeTickCannotBeHiddenInsideSnapshot()throws Exception{
        var p=write(chunk(frame(0),frame(0)));
        assertEquals("INVALID_SNAPSHOT",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingChunkValidator.validate(p,Set.copyOf(NAMES),i->true,()->false)).code());
    }

}
