package design.inherent.skyweavecompat.client.flashback;

/** Implemented only by the admitted native recording writer. */
public interface RecordingActionState {
    void skyweave$beginRecordingTask();
    boolean skyweave$hasIncompleteAction();
    RecordingFailure.CapturePoint skyweave$recordingProgress();
    boolean skyweave$abortRecordingAction();
    RecordingRetainedOutput.Source skyweave$retainedWriterSource();
}
