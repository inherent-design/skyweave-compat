package design.inherent.skyweavecompat.client.flashback;

import java.nio.file.Path;

/** Observations and bounded drain of the actual native saver, never an output-validity claim. */
public interface RecordingSaverState {
    Path skyweave$recordingFolder();
    boolean skyweave$workerRetired();
    int skyweave$pendingTasks();
    void skyweave$requestFailedStop();
    RecordingRetainedOutput skyweave$retainedOutput();
    void skyweave$drainFailedRecording();
    RecordingFailure.CapturePoint skyweave$failedTaskPoint();
}
