package design.inherent.skyweavecompat;

import com.google.gson.JsonParser;
import design.inherent.skyweavecompat.client.flashback.RecordingFailure;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecordingFailureTest {
    @Test void nativeProgressIsImmutableAndNeverAdvertisedAsARecoveredRange(@TempDir Path folder) throws Exception {
        var worker=new RecordingFailure.CapturePoint("native_action","flashback:action/game_packet",null,"native-worker",9L,2,null);
        var point=worker.clientObservation(12);
        var failure=new RecordingFailure("tick",folder,new IllegalStateException("codec"),point);
        failure.observe(false,3);var initial=failure.status();failure.observe(true,0);
        assertEquals(point,initial.capturePoint());assertEquals(point,failure.status().capturePoint());
        assertEquals(9L,point.completedWorkerTicks());assertEquals(12,point.lastClientQueuedTicks());
        assertNull(worker.lastClientQueuedTicks());
        assertEquals("native_replay_ticks_20hz",initial.timeBasis());assertEquals("REQUIRES_RANGE_VALIDATION",failure.status().recoveryRangeStatus());
        assertFalse(failure.status().recoveredRecording());
        var json=JsonParser.parseString(Files.readString(failure.reportFile())).getAsJsonObject();
        assertEquals("flashback:action/game_packet",json.getAsJsonObject("capturePoint").get("nativeAction").getAsString());
        assertEquals(9,json.getAsJsonObject("capturePoint").get("completedWorkerTicks").getAsInt());
        assertEquals("REQUIRES_RANGE_VALIDATION",json.get("recoveryRangeStatus").getAsString());
        var io=worker.outputChannel("native_chunk_or_metadata","c1.flashback");
        assertEquals("c1.flashback",io.nativeOutput());assertEquals(9L,io.completedWorkerTicks());
        assertEquals("native_action",worker.channel());
    }
    @Test void unavailableProgressStaysUnknownRatherThanBecomingTickZero(@TempDir Path folder) {
        var failure=new RecordingFailure("custom_task",folder,new IllegalStateException("before snapshot"));failure.observe(true,0);
        assertEquals("unavailable",failure.status().capturePoint().channel());
        assertNull(failure.status().capturePoint().completedWorkerTicks());assertNull(failure.status().capturePoint().lastClientQueuedTicks());
        assertEquals("REQUIRES_RANGE_VALIDATION",failure.status().recoveryRangeStatus());
        assertThrows(IllegalArgumentException.class,()->new RecordingFailure.CapturePoint("native_task",null,null,null,-1L,0,null));
        assertThrows(IllegalArgumentException.class,()->new RecordingFailure.CapturePoint("native_task",null,null,null,null,0,-1));
    }
    @Test void reportsRetirementWithoutAdvertisingARecoveredReplay(@TempDir Path folder) throws Exception {
        var original = new IllegalArgumentException("codec failed");
        var failure = new RecordingFailure("tick", folder, new IllegalStateException("worker failed", original));
        failure.observe(false, 17);
        var pendingFile = failure.reportFile();
        assertEquals("RECORDING_FAILED_PENDING", failure.status().code());
        assertFalse(failure.status().recoveredRecording());
        assertEquals(17, failure.status().pendingTasks());
        failure.observe(true, 17);
        assertEquals("RECORDING_FAILED_STOPPED", failure.status().code());
        assertFalse(failure.status().recoveredRecording());
        assertEquals("codec failed", failure.status().causeMessage());
        assertNotEquals(pendingFile, failure.reportFile());
        assertTrue(Files.exists(pendingFile));
        var saved = JsonParser.parseString(Files.readString(failure.reportFile())).getAsJsonObject();
        assertEquals(failure.status().code(), saved.get("code").getAsString());
        assertTrue(saved.get("workerRetired").getAsBoolean());
        assertFalse(saved.get("recoveredRecording").getAsBoolean());
        assertNull(failure.reportFailure());
        assertSame(original, failure.getCause().getCause());
    }
    @Test void preservesNativeMetadataAndExistingFiles(@TempDir Path folder) throws Exception {
        var metadata=folder.resolve("metadata.json");Files.writeString(metadata,"native metadata");
        var existing=folder.resolve("skyweave-recording-failure-existing.json");Files.writeString(existing,"previous report");
        var failure=new RecordingFailure("finish",folder,new IllegalStateException("disk error"));failure.observe(true,0);
        assertEquals("native metadata",Files.readString(metadata));assertEquals("previous report",Files.readString(existing));
        assertTrue(Files.isRegularFile(failure.reportFile()));assertTrue(failure.status().outputFolderPresent());
    }
    @Test void unavailableOutputStillHasAnHonestInMemoryFailure(@TempDir Path folder) {
        var missing=folder.resolve("missing");var failure=new RecordingFailure("finish",missing,new IllegalStateException("output lost"));
        assertDoesNotThrow(()->failure.observe(false,2));
        assertFalse(failure.status().outputFolderPresent());assertNotNull(failure.reportFailure());
        assertEquals("RECORDING_FAILED_PENDING",failure.status().code());assertFalse(Files.exists(missing));
    }
    @Test void refusesToWriteThroughAnOutputFolderSymlink(@TempDir Path folder) throws Exception {
        var target=Files.createDirectory(folder.resolve("target"));var link=Files.createSymbolicLink(folder.resolve("link"),target);
        var failure=new RecordingFailure("tick",link,new IllegalStateException("failed"));failure.observe(true,0);
        assertFalse(failure.status().outputFolderPresent());assertNotNull(failure.reportFailure());
        try(var files=Files.list(target)){assertEquals(0,files.count());}
    }
    @Test void diagnosticTextIsBoundedWhileTheOriginalFailureIsRetained(@TempDir Path folder) {
        var cause=new IllegalStateException("x".repeat(10000));var failure=new RecordingFailure("tick",folder,cause);failure.observe(true,0);
        assertEquals(4096,failure.status().causeMessage().length());assertSame(cause,failure.getCause());assertEquals(10000,cause.getMessage().length());
        assertEquals(160,failure.summary().length());assertTrue(failure.summary().endsWith("..."));
    }
    @Test void fileFailureSummaryDoesNotRepeatTheOutputPath(@TempDir Path folder) {
        var cause=new java.nio.file.FileSystemException(folder.resolve("c1.flashback").toString(),null,"Is a directory");
        var failure=new RecordingFailure("finish",folder,new IllegalStateException("worker failed",cause));failure.observe(true,0);
        assertEquals("Is a directory",failure.summary());assertTrue(failure.status().causeMessage().contains("c1.flashback"));assertSame(cause,failure.getCause().getCause());
    }
}
