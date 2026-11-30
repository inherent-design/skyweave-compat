package design.inherent.skyweavecompat;

import design.inherent.skyweavecompat.client.flashback.RecordingRetainedOutput;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingRetainedOutputTest {
    @TempDir Path root;
    private static RecordingRetainedOutput.Source source(byte[] bytes, int state) {
        return new RecordingRetainedOutput.Source(bytes.length, state, (offset, target, count) -> System.arraycopy(bytes, offset, target, 0, count));
    }
    @Test void currentNativeBytesAreCopiedInBoundedPiecesWithoutChangingOriginalFiles() throws Exception {
        var original = root.resolve("metadata.json");Files.writeString(original,"original");
        var data = new byte[100_003];new Random(4).nextBytes(data);var calls = new ArrayList<Integer>();
        var retained = new RecordingRetainedOutput(root);retained.ownerMetadata("{\"producerCounter\":90}");
        retained.capture(new RecordingRetainedOutput.Source(data.length,2,(offset,target,count)->{calls.add(count);assertTrue(count<=32768);System.arraycopy(data,offset,target,0,count);}));
        var status = retained.status();assertEquals("RAW_FILES_RETAINED_UNVERIFIED",status.code());assertFalse(status.recoveredRecording());
        assertTrue(calls.size()>1);assertEquals(1,status.captures().size());var row=status.captures().getFirst();
        assertArrayEquals(data,Files.readAllBytes(Path.of(row.path())));assertEquals(2,row.writerState());assertTrue(row.completeFile());assertFalse(row.memorySourceRetained());
        assertEquals("original",Files.readString(original));assertEquals(retained.rawOwnerMetadata(),Files.readString(Path.of(status.ownerMetadataPath())));
    }
    @Test void poppedChunkSurvivesNativeFileWriteFailureAndHeaderReset() throws Exception {
        var blocked=root.resolve("c1.flashback");Files.createDirectory(blocked);
        var popped=new byte[]{1,2,3,4,5};var resetHeader=new byte[]{8,9};
        var retained=new RecordingRetainedOutput(root);retained.beginChunk("c1.flashback","{\"chunks\":{\"c1.flashback\":{\"duration\":4}}}");retained.popped(popped,2);
        retained.capture(source(resetHeader,0));var rows=retained.status().captures();assertEquals(2,rows.size());
        assertEquals("POPPED_CHUNK",rows.getFirst().kind());assertEquals("c1.flashback",rows.getFirst().nativeChunk());
        assertArrayEquals(popped,Files.readAllBytes(Path.of(rows.getFirst().path())));assertTrue(rows.getFirst().metadataComplete());
        assertEquals(retained.rawChunkMetadata(),Files.readString(Path.of(rows.getFirst().metadataPath())));
        assertArrayEquals(resetHeader,Files.readAllBytes(Path.of(rows.getLast().path())));assertTrue(Files.isDirectory(blocked));
    }
    @Test void successfulChunkDoesNotLeaveStalePoppedDataForAnotherFailure() throws Exception {
        var retained=new RecordingRetainedOutput(root);retained.beginChunk("c0.flashback","{}");retained.popped(new byte[]{1},2);retained.committedChunk();
        retained.capture(source(new byte[]{2,3},1));assertEquals(1,retained.status().captures().size());
        assertEquals("CURRENT_WRITER",retained.status().captures().getFirst().kind());assertEquals(1,retained.status().captures().getFirst().writerState());
        assertThrows(IllegalStateException.class,()->retained.capture(source(new byte[0],0)));
    }
    @Test void unavailableOutputPreservesMemoryAndReportsFailureWithoutCreatingAParent() {
        var missing=root.resolve("missing");var retained=new RecordingRetainedOutput(missing);retained.ownerMetadata("native metadata");retained.capture(source(new byte[]{7,8},2));
        var status=retained.status();assertEquals("RAW_RETENTION_INCOMPLETE",status.code());assertFalse(Files.exists(missing));
        var row=status.captures().getFirst();assertFalse(row.completeFile());assertTrue(row.memorySourceRetained());assertNotNull(row.writeFailure());assertNull(row.path());
        assertNotNull(status.ownerMetadataFailure());assertTrue(status.ownerMetadataInMemory());assertEquals("native metadata",retained.rawOwnerMetadata());
    }
    @Test void symlinkOutputIsRefusedWithoutWritingIntoItsTarget() throws Exception {
        var target=Files.createDirectory(root.resolve("target"));var link=Files.createSymbolicLink(root.resolve("link"),target);var retained=new RecordingRetainedOutput(link);retained.capture(source(new byte[]{4},2));
        assertEquals("RAW_RETENTION_INCOMPLETE",retained.status().code());assertTrue(retained.status().captures().getFirst().memorySourceRetained());
        try(var files=Files.list(target)){assertEquals(0,files.count());}
    }
    @Test void partialCopyNeverClaimsACompleteFileOrDropsItsOriginalSource() throws Exception {
        var retained=new RecordingRetainedOutput(root);
        retained.capture(new RecordingRetainedOutput.Source(70_000,2,(offset,target,count)->{
            if(offset>0)throw new IllegalStateException("readback failed");Arrays.fill(target,(byte)17);
        }));
        var row=retained.status().captures().getFirst();assertFalse(row.completeFile());assertTrue(row.memorySourceRetained());
        assertEquals(32768,Files.size(Path.of(row.path())));assertTrue(row.writeFailure().contains("readback failed"));
        assertEquals("RAW_RETENTION_INCOMPLETE",retained.status().code());
    }
    @Test void failureKeepsUnsavedReferencesDistinctFromPersistedUnverifiedData() {
        var missing=new RecordingRetainedOutput(root.resolve("absent"));missing.capture(source(new byte[]{3},2));
        var cause=new IllegalStateException("original");var fault=new design.inherent.skyweavecompat.client.flashback.RecordingFailure("tick",root,cause);
        fault.attachRetainedOutput(missing);assertTrue(fault.hasUnsavedRetainedData());assertSame(cause,fault.getCause());
        var saved=new RecordingRetainedOutput(root);saved.capture(source(new byte[]{4},2));
        var persisted=new design.inherent.skyweavecompat.client.flashback.RecordingFailure("tick",root,cause);persisted.attachRetainedOutput(saved);
        assertFalse(persisted.hasUnsavedRetainedData());assertFalse(saved.status().recoveredRecording());
    }

}
