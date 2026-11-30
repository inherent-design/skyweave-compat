package design.inherent.skyweavecompat.client.flashback;

public interface RecordingFailureState {
    RecordingFailure skyweave$recordingFailure();
    RecordingFailure skyweave$failRecording(String operation, RuntimeException cause);
}
