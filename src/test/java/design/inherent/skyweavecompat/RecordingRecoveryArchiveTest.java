package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.flashback.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingRecoveryArchiveTest {
    @TempDir Path root;
    private static final Set<String> ACTIONS=Set.copyOf(RecordingChunkValidatorTest.NAMES);
    private RecordingRecoveryCandidate.Result prepare(boolean cached)throws Exception{
        Path source=Files.createDirectory(root.resolve("source"));byte[] snapshot;
        if(cached){
            var folder=Files.createDirectory(source.resolve("level_chunk_caches"));
            try(var out=new java.io.DataOutputStream(Files.newOutputStream(folder.resolve("0")))){out.writeInt(2);out.write(new byte[]{3,4});}
            snapshot=RecordingChunkValidatorTest.frame(1,(byte)0);
        }else{
            var opaque=new byte[100_003];new Random(7).nextBytes(opaque);snapshot=RecordingChunkValidatorTest.frame(2,opaque);
        }
        byte[] bytes=RecordingChunkValidatorTest.chunk(snapshot,RecordingChunkValidatorTest.frame(0));
        var retained=new RecordingRetainedOutput(source);retained.ownerMetadata(RecordingRecoveryCandidateTest.metadata());
        retained.capture(new RecordingRetainedOutput.Source(bytes.length,2,(offset,target,length)->System.arraycopy(bytes,offset,target,0,length)));
        var fault=new RecordingFailure("tick",source,new IllegalStateException("original failure"));fault.attachRetainedOutput(retained);fault.observe(true,0);
        return RecordingRecoveryCandidate.prepare(fault.status(),root.resolve("copy"),ACTIONS,()->false);
    }
    private Path partial()throws Exception{
        try(var files=Files.list(root)){return files.filter(p->p.getFileName().toString().startsWith(".skyweave-recovery-")).findFirst().orElse(null);}
    }
    @Test void nativeZipKeepsExactPreparedEntriesAndBothSourceCopies()throws Exception{
        var copy=prepare(true);var before=Files.readAllBytes(copy.directory().resolve("c0.flashback"));
        var result=RecordingRecoveryArchive.publish(copy,root.resolve("recovered.zip"),ACTIONS,()->false);
        assertEquals(1,result.completeTicks());assertFalse(result.nativePlaybackVerified());assertNull(result.retainedPartial());
        assertEquals("01234567-89ab-cdef-0123-456789abcdef",result.recordingId());
        try(var zip=new ZipFile(result.archive().toFile())){
            assertEquals(copy.fileSha256().keySet(),zip.stream().map(java.util.zip.ZipEntry::getName).collect(java.util.stream.Collectors.toSet()));
            for(String name:copy.fileSha256().keySet())assertArrayEquals(Files.readAllBytes(copy.directory().resolve(name)),zip.getInputStream(zip.getEntry(name)).readAllBytes());
        }
        assertArrayEquals(before,Files.readAllBytes(copy.directory().resolve("c0.flashback")));assertTrue(Files.isDirectory(root.resolve("source")));
        assertTrue(result.bytes()>0);assertNull(partial());
    }
    @Test void existingDestinationCannotBeOverwrittenOrLeaveNewStaging()throws Exception{
        var copy=prepare(false);Path target=root.resolve("recovered.zip");Files.writeString(target,"other owner");
        assertThrows(FileAlreadyExistsException.class,()->RecordingRecoveryArchive.publish(copy,target,ACTIONS,()->false));
        assertEquals("other owner",Files.readString(target));assertNull(partial());assertTrue(Files.isRegularFile(copy.directory().resolve("metadata.json")));
    }
    @Test void destinationCreatedAfterInitialCheckStillCannotBeOverwritten()throws Exception{
        var copy=prepare(false);Path target=root.resolve("recovered.zip");var created=new java.util.concurrent.atomic.AtomicBoolean();
        var failed=assertThrows(RecordingRecoveryArchive.PublicationFailed.class,()->RecordingRecoveryArchive.publish(copy,target,ACTIONS,()->{
            try{if(partial()!=null&&created.compareAndSet(false,true))Files.writeString(target,"concurrent owner",StandardOpenOption.CREATE_NEW);}
            catch(Exception error){throw new IllegalStateException(error);}return false;
        }));
        assertTrue(created.get());assertInstanceOf(FileAlreadyExistsException.class,failed.getCause());assertFalse(failed.destinationMayExist());
        assertEquals("concurrent owner",Files.readString(target));assertTrue(Files.isRegularFile(failed.partialArchive()));
        assertTrue(Files.isRegularFile(copy.directory().resolve("c0.flashback")));
    }
    @Test void cancellationDuringCompressionRetainsPartialAndPreparedCopy()throws Exception{
        var copy=prepare(false);Path target=root.resolve("recovered.zip");byte[] before=Files.readAllBytes(copy.directory().resolve("c0.flashback"));
        var failed=assertThrows(RecordingRecoveryArchive.PublicationFailed.class,()->RecordingRecoveryArchive.publish(copy,target,ACTIONS,()->{
            try{Path p=partial();return p!=null&&Files.size(p)>0;}catch(Exception error){throw new IllegalStateException(error);}
        }));
        assertEquals("CANCELLED",((RecordingChunkValidator.Refused)failed.getCause()).code());assertFalse(failed.destinationMayExist());
        assertFalse(Files.exists(target));assertTrue(Files.size(failed.partialArchive())>0);assertArrayEquals(before,Files.readAllBytes(copy.directory().resolve("c0.flashback")));
    }
    @Test void cachePayloadMutationAfterPreparationIsRefusedEvenWithValidFraming()throws Exception{
        var copy=prepare(true);Path cache=copy.directory().resolve("level_chunk_caches/0");byte[] bytes=Files.readAllBytes(cache);bytes[bytes.length-1]^=1;Files.write(cache,bytes);
        var failed=assertThrows(RecordingChunkValidator.Refused.class,()->RecordingRecoveryArchive.publish(copy,root.resolve("recovered.zip"),ACTIONS,()->false));
        assertEquals("SOURCE_CHANGED",failed.code());assertNull(partial());assertFalse(Files.exists(root.resolve("recovered.zip")));
        assertArrayEquals(new byte[]{0,0,0,2,3,4},Files.readAllBytes(root.resolve("source/level_chunk_caches/0")));
    }
}
