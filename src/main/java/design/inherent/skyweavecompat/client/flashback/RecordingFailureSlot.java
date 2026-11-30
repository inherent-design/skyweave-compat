package design.inherent.skyweavecompat.client.flashback;

import java.util.Objects;
import java.util.function.Supplier;

/** One failed-recorder identity, one scheduled callback, and one owner-side handling pass. */
public final class RecordingFailureSlot {
    private volatile RecordingFailure failure;
    private boolean scheduled, handled;
    public RecordingFailure get() { return failure; }
    public synchronized RecordingFailure record(Supplier<RecordingFailure> factory) {
        if (failure == null) failure = Objects.requireNonNull(factory.get());
        return failure;
    }
    public synchronized boolean schedule(RecordingFailure candidate) {
        if (candidate == null || candidate != failure || scheduled || handled) return false;
        scheduled = true;
        return true;
    }
    public synchronized boolean beginHandling(RecordingFailure candidate) {
        if (candidate == null || candidate != failure || handled) return false;
        handled = true;
        return true;
    }
}
