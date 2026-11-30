package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.flashback.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingRecoveryJobTest {
    @TempDir Path root;
    private static RecordingRetainedOutput.Source source(byte[] data){
        return new RecordingRetainedOutput.Source(data.length,2,(offset,target,count)->System.arraycopy(data,offset,target,0,count));
    }
    private static RecordingFailure failure(Path folder,RecordingRetainedOutput retained,boolean retired){
        var fault=new RecordingFailure("tick",folder,new IllegalStateException("original failure"));
        fault.attachRetainedOutput(retained);fault.observe(retired,0);return fault;
    }
    private static RecordingRecoveryJob.Status settle(RecordingRecoveryJob job)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while(!job.workerRetired()&&System.nanoTime()<deadline)Thread.sleep(1);
        assertTrue(job.workerRetired(),"Actual recovery worker must terminate");return job.status();
    }
    @Test void missingFolderRetryRetainsMemoryThenRestoredFolderSavesAndPreparesNativeCopy()throws Exception{
        Path folder=root.resolve("source");var retained=new RecordingRetainedOutput(folder);
        byte[] bytes=RecordingChunkValidatorTest.chunk(RecordingChunkValidatorTest.frame(2,(byte)4),RecordingChunkValidatorTest.frame(0));
        retained.ownerMetadata(RecordingRecoveryCandidateTest.metadata());retained.capture(source(bytes));
        var fault=failure(folder,retained,true);assertTrue(fault.hasUnsavedRetainedData());String id=fault.failureId();
        assertEquals("RECOVERY_RETRY_INCOMPLETE",settle(RecordingRecoveryJob.retry(fault)).code());
        assertFalse(Files.exists(folder));assertTrue(fault.hasUnsavedRetainedData());
        Files.createDirectory(folder);Files.writeString(folder.resolve("keep"),"original");
        assertEquals("RECOVERY_FILES_SAVED_UNVERIFIED",settle(RecordingRecoveryJob.retry(fault)).code());
        assertFalse(fault.hasUnsavedRetainedData());fault.observe(true,0);
        var row=fault.status().retainedOutput().captures().getFirst();assertTrue(row.completeFile());
        assertArrayEquals(bytes,Files.readAllBytes(Path.of(row.path())));assertEquals("original",Files.readString(folder.resolve("keep")));
        assertEquals(id,fault.status().failureId());assertFalse(fault.status().recoveredRecording());
        var copy=RecordingRecoveryJob.prepare(fault,root.resolve("candidate"),Set.copyOf(RecordingChunkValidatorTest.NAMES));
        assertEquals("RECOVERY_COPY_PREPARED_UNVERIFIED",settle(copy).code());assertEquals(1,copy.prepared().completeTicks());
        assertFalse(copy.prepared().nativePlaybackVerified());assertEquals("original",Files.readString(folder.resolve("keep")));
        var archive=RecordingRecoveryJob.publish(fault,copy.prepared(),root.resolve("recovered.zip"),Set.copyOf(RecordingChunkValidatorTest.NAMES));
        assertEquals("RECOVERY_ARCHIVE_SAVED_UNVERIFIED",settle(archive).code());assertNotNull(archive.archive());
        assertEquals("ARCHIVE_SAVED_UNVERIFIED",archive.status().publicationState());assertTrue(Files.isRegularFile(copy.prepared().directory().resolve("metadata.json")));
    }
    @Test void cancelWhileReadingRetainsPartialFileAndSourcesForAnotherRetry()throws Exception{
        Path folder=root.resolve("source");var retained=new RecordingRetainedOutput(folder);byte[] bytes=new byte[70_000];new Random(5).nextBytes(bytes);
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        retained.capture(new RecordingRetainedOutput.Source(bytes.length,2,(offset,target,count)->{
            entered.countDown();try{if(!release.await(3,TimeUnit.SECONDS))throw new IllegalStateException("Owned read not released");}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IllegalStateException(interrupted);}
            System.arraycopy(bytes,offset,target,0,count);
        }));
        var fault=failure(folder,retained,true);Files.createDirectory(folder);
        var job=RecordingRecoveryJob.retry(fault);
        try{
            assertTrue(entered.await(3,TimeUnit.SECONDS));assertFalse(job.status().workerRetired());
            assertFalse(job.cancel(UUID.randomUUID().toString()));assertFalse(job.status().cancellationRequested());
            assertTrue(job.cancel(job.id()));assertEquals("RECOVERY_CANCEL_REQUESTED",job.status().code());
            assertTrue(fault.hasUnsavedRetainedData());assertFalse(job.workerRetired());
        }finally{release.countDown();}
        assertEquals("RECOVERY_CANCELLED",settle(job).code());assertEquals("CANCELLED",job.status().failureCode());
        var partial=retained.status().captures().getFirst();assertFalse(partial.completeFile());assertTrue(partial.memorySourceRetained());
        assertEquals(32768,Files.size(Path.of(partial.path())));byte[] before=Files.readAllBytes(Path.of(partial.path()));
        assertEquals("RECOVERY_FILES_SAVED_UNVERIFIED",settle(RecordingRecoveryJob.retry(fault)).code());
        var complete=retained.status().captures().getFirst();assertNotEquals(partial.path(),complete.path());assertArrayEquals(bytes,Files.readAllBytes(Path.of(complete.path())));
        assertArrayEquals(before,Files.readAllBytes(Path.of(partial.path())));assertFalse(fault.hasUnsavedRetainedData());
    }
    @Test void explicitCurrentFailureIdReleasesOnlyUnsavedMemoryAndKeepsEveryFile()throws Exception{
        Path folder=root.resolve("source");var retained=new RecordingRetainedOutput(folder);byte[] bytes={3,4,5};
        retained.ownerMetadata("unsaved metadata");retained.capture(source(bytes));var fault=failure(folder,retained,true);
        Files.createDirectory(folder);Files.writeString(folder.resolve("keep"),"original");
        assertEquals("CONFIRMATION_MISMATCH",assertThrows(RecordingChunkValidator.Refused.class,()->fault.discardUnsavedMemory(UUID.randomUUID().toString())).code());
        assertTrue(fault.hasUnsavedRetainedData());
        var result=fault.discardUnsavedMemory(fault.failureId());assertEquals(3,result.rawBytes());assertEquals(1,result.metadataDocuments());
        fault.observe(true,0);assertFalse(fault.hasUnsavedRetainedData());assertEquals("UNSAVED_MEMORY_DISCARDED",fault.status().retainedOutput().code());
        assertFalse(fault.status().retainedOutput().captures().getFirst().completeFile());assertFalse(fault.status().recoveredRecording());
        assertEquals("original",Files.readString(folder.resolve("keep")));assertEquals("original failure",fault.getCause().getMessage());
        assertEquals("RECOVERY_NOTHING_TO_SAVE",settle(RecordingRecoveryJob.retry(fault)).code());
    }
    @Test void pendingNativeWorkerRefusesRetryCopyAndDiscardBeforeAnyEffects()throws Exception{
        Path folder=root.resolve("source");var retained=new RecordingRetainedOutput(folder);retained.capture(source(new byte[]{9}));
        var fault=failure(folder,retained,false);
        assertEquals("WORKER_PENDING",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingRecoveryJob.retry(fault)).code());
        assertEquals("WORKER_PENDING",assertThrows(RecordingChunkValidator.Refused.class,()->RecordingRecoveryJob.prepare(fault,root.resolve("copy"),Set.of())).code());
        assertEquals("WORKER_PENDING",assertThrows(RecordingChunkValidator.Refused.class,()->fault.discardUnsavedMemory(fault.failureId())).code());
        assertFalse(Files.exists(folder));assertFalse(Files.exists(root.resolve("copy")));assertTrue(fault.hasUnsavedRetainedData());
    }
    @Test void metadataOnlyRetryLeavesPreviouslySavedRawFileUnchanged()throws Exception{
        Path folder=Files.createDirectory(root.resolve("source"));var retained=new RecordingRetainedOutput(folder);retained.capture(source(new byte[]{7,8}));
        Path raw=Path.of(retained.status().captures().getFirst().path()),moved=root.resolve("withdrawn");
        Files.move(folder,moved);retained.ownerMetadata("owner metadata");Files.move(moved,folder);
        var fault=failure(folder,retained,true);assertTrue(fault.hasUnsavedRetainedData());
        assertEquals("RECOVERY_FILES_SAVED_UNVERIFIED",settle(RecordingRecoveryJob.retry(fault)).code());
        assertEquals(raw.toString(),retained.status().captures().getFirst().path());assertArrayEquals(new byte[]{7,8},Files.readAllBytes(raw));
        assertEquals("owner metadata",Files.readString(Path.of(retained.status().ownerMetadataPath())));assertFalse(fault.hasUnsavedRetainedData());
    }
}
