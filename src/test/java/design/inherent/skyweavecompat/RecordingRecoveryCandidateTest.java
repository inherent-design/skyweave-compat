package design.inherent.skyweavecompat;

import com.google.gson.*;
import design.inherent.skyweavecompat.client.flashback.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingRecoveryCandidateTest {
    @TempDir Path root;
    RecordingFailure.Status failed(Path source,byte[] bytes,String metadata)throws Exception{
        var retained=new RecordingRetainedOutput(source);retained.ownerMetadata(metadata);retained.capture(new RecordingRetainedOutput.Source(bytes.length,2,(offset,target,n)->System.arraycopy(bytes,offset,target,0,n)));
        var failure=new RecordingFailure("tick",source,new IllegalStateException("original"));failure.attachRetainedOutput(retained);failure.observe(true,0);return failure.status();
    }
    static String metadata(){return "{\"uuid\":\"01234567-89ab-cdef-0123-456789abcdef\",\"name\":\"Original\",\"chunks\":{}}";}
    @Test void zeroProducerCounterDoesNotHideCompletedNativeTickAndOriginalsRemainUnchanged()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));var bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)6),RecordingChunkValidatorTest.frame(0),new byte[]{2,0,0});
        var status=failed(source,bytes,metadata());Path raw=Path.of(status.retainedOutput().captures().getFirst().path());byte[] before=Files.readAllBytes(raw);
        var result=RecordingRecoveryCandidate.prepare(status,root.resolve("candidate"),Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false);
        assertEquals(1,result.completeTicks());assertFalse(result.nativePlaybackVerified());assertEquals(1,result.chunks().size());
        assertArrayEquals(before,Files.readAllBytes(raw));var meta=JsonParser.parseString(Files.readString(result.directory().resolve("metadata.json"))).getAsJsonObject();
        assertEquals(1,meta.get("total_ticks").getAsInt());assertEquals(1,meta.getAsJsonObject("chunks").getAsJsonObject("c0.flashback").get("duration").getAsInt());
        assertEquals(JsonParser.parseString(metadata()).getAsJsonObject().get("uuid"),meta.get("uuid"));assertFalse(Files.exists(source.resolve("metadata.json")));
        assertEquals(bytes.length-3,Files.size(result.directory().resolve("c0.flashback")));
    }
    @Test void existingDestinationAndMissingSnapshotDoNotOverwriteAnything()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));var bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)1),RecordingChunkValidatorTest.frame(0));
        var status=failed(source,bytes,metadata());var target=Files.createDirectory(root.resolve("candidate"));Files.writeString(target.resolve("keep"),"original");
        assertThrows(FileAlreadyExistsException.class,()->RecordingRecoveryCandidate.prepare(status,target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false));assertEquals("original",Files.readString(target.resolve("keep")));
        var empty=failed(source,RecordingChunkValidatorTest.chunk(new byte[0],RecordingChunkValidatorTest.frame(0)),metadata());
        assertEquals("INITIAL_SNAPSHOT_UNAVAILABLE",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingRecoveryCandidate.prepare(empty,root.resolve("empty"),Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false)).code());assertFalse(Files.exists(root.resolve("empty")));
    }
    @Test void changedSourceDuringCopyPreservesPartialOutputAndRefusesSuccess()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));var bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)1),RecordingChunkValidatorTest.frame(0));
        var status=failed(source,bytes,metadata());Path raw=Path.of(status.retainedOutput().captures().getFirst().path()),target=root.resolve("candidate");
        var rejected=assertThrows(RecordingRecoveryCandidate.CopyFailed.class,()->RecordingRecoveryCandidate.prepare(status,target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->{
            if(Files.isDirectory(target))try{byte[] changed=Files.readAllBytes(raw);changed[changed.length-6]^=1;Files.write(raw,changed);}catch(Exception e){throw new IllegalStateException(e);}return false;
        }));
        assertEquals(target.toRealPath(),rejected.partialDirectory());assertEquals("SOURCE_CHANGED",((RecordingChunkValidator.Refused)rejected.getCause()).code());assertFalse(Files.exists(target.resolve("metadata.json")));
    }
    @Test void poppedDeltaExtendsDurablePrefixUsingRealTicksWhileResetHeaderIsIgnored()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));
        byte[] first=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)6),RecordingChunkValidatorTest.frame(0));
        Files.write(source.resolve("c0.flashback"),first);
        String old=metadata().replace("\"chunks\":{}","\"chunks\":{\"c0.flashback\":{\"duration\":1}}");
        Files.writeString(source.resolve("metadata.json"),old);Files.createDirectory(source.resolve("c1.flashback"));
        String ahead=metadata().replace("\"chunks\":{}","\"total_ticks\":100,\"chunks\":{\"c0.flashback\":{\"duration\":1},\"c1.flashback\":{\"duration\":99}}");
        byte[] next=RecordingChunkValidatorTest.chunk(new byte[0],RecordingChunkValidatorTest.frame(0));
        var retained=new RecordingRetainedOutput(source);retained.ownerMetadata(ahead);retained.beginChunk("c1.flashback",ahead);retained.popped(next,2);retained.capture(new RecordingRetainedOutput.Source(1,0,(offset,target,n)->target[0]=1));
        var fault=new RecordingFailure("finish",source,new IllegalStateException("I/O"));fault.attachRetainedOutput(retained);fault.observe(true,0);
        var result=RecordingRecoveryCandidate.prepare(fault.status(),root.resolve("candidate"),Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false);
        assertEquals(2,result.completeTicks());assertEquals(2,result.chunks().size());
        var json=JsonParser.parseString(Files.readString(result.directory().resolve("metadata.json"))).getAsJsonObject();
        assertEquals(2,json.get("total_ticks").getAsInt());assertEquals(1,json.getAsJsonObject("chunks").getAsJsonObject("c1.flashback").get("duration").getAsInt());
        assertEquals(old,Files.readString(source.resolve("metadata.json")));assertArrayEquals(first,Files.readAllBytes(source.resolve("c0.flashback")));assertTrue(Files.isDirectory(source.resolve("c1.flashback")));
    }

    @Test void liveWorkerOrForeignDurableIdentityCannotCreateCandidate()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));
        var bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)1),RecordingChunkValidatorTest.frame(0));
        var retained=new RecordingRetainedOutput(source);retained.ownerMetadata(metadata());retained.capture(new RecordingRetainedOutput.Source(bytes.length,2,(offset,target,n)->System.arraycopy(bytes,offset,target,0,n)));
        var fault=new RecordingFailure("tick",source,new IllegalStateException("original"));fault.attachRetainedOutput(retained);fault.observe(false,1);
        var target=root.resolve("candidate");
        assertEquals("WORKER_PENDING",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingRecoveryCandidate.prepare(fault.status(),target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false)).code());
        assertFalse(Files.exists(target));fault.observe(true,0);
        String foreign=metadata().replace("01234567-89ab-cdef-0123-456789abcdef","aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        Files.writeString(source.resolve("metadata.json"),foreign);
        assertEquals("IDENTITY_MISMATCH",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingRecoveryCandidate.prepare(fault.status(),target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false)).code());
        assertEquals(foreign,Files.readString(source.resolve("metadata.json")));assertFalse(Files.exists(target));
    }

    @Test void cancellationAfterDestinationCreationKeepsPartialResultWithoutMetadata()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));
        var bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)1),RecordingChunkValidatorTest.frame(0));
        var status=failed(source,bytes,metadata());Path target=root.resolve("candidate");
        var failure=assertThrows(RecordingRecoveryCandidate.CopyFailed.class,()->RecordingRecoveryCandidate.prepare(status,target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->Files.isDirectory(target)));
        assertEquals("RECOVERY_COPY_CANCELLED",failure.code());assertEquals(target.toRealPath(),failure.partialDirectory());
        assertFalse(Files.exists(target.resolve("metadata.json")));assertArrayEquals(bytes,Files.readAllBytes(Path.of(status.retainedOutput().captures().getFirst().path())));
        assertThrows(FileAlreadyExistsException.class,()->RecordingRecoveryCandidate.prepare(status,target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->false));
    }

    @Test void sourceChangedBetweenParsingAndHashingCannotPublishInvalidMetadata()throws Exception{
        var source=Files.createDirectory(root.resolve("source"));
        var bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)1),RecordingChunkValidatorTest.frame(0));
        var status=failed(source,bytes,metadata());Path raw=Path.of(status.retainedOutput().captures().getFirst().path()),target=root.resolve("candidate");
        var checks=new java.util.concurrent.atomic.AtomicInteger();
        RecordingChunkValidator.validate(raw,Set.copyOf(RecordingChunkValidatorTest.NAMES),i->true,()->{checks.incrementAndGet();return false;});
        // One outer chunk-loop check precedes validation; the next check starts hashing.
        int beforeHash=checks.get()+2;checks.set(0);
        var rejected=assertThrows(RecordingRecoveryCandidate.CopyFailed.class,()->RecordingRecoveryCandidate.prepare(status,target,Set.copyOf(RecordingChunkValidatorTest.NAMES),()->{
            if(checks.incrementAndGet()==beforeHash)try{var changed=bytes.clone();changed[0]^=1;Files.write(raw,changed);}catch(Exception failure){throw new IllegalStateException(failure);}return false;
        }));
        assertEquals("INVALID_HEADER",((RecordingChunkValidator.Refused)rejected.getCause()).code());
        assertFalse(Files.exists(target.resolve("metadata.json")));assertTrue(Files.isRegularFile(target.resolve("c0.flashback")));
    }

}
