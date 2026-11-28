package design.inherent.skyweavecompat.dh;

/** Per-wrapper retry admission: no shared world map, sleeping caller, or terminal deadline. */
public final class InitializationAdmission {
    private static final long RETRY_NANOS = 1_000_000_000L;
    private boolean running, failedThisAttempt, failed;
    private long lastFailure;

    public synchronized boolean begin(long now) {
        if (running || failed && now - lastFailure < RETRY_NANOS) return false;
        running = true; failedThisAttempt = false; return true;
    }
    public synchronized void failed(long now) {
        if (!running) throw new IllegalStateException("No owned initialization attempt");
        failed = true; failedThisAttempt = true; lastFailure = now;
    }
    public synchronized void finish() {
        if (!failedThisAttempt) failed = false;
        running = false;
    }
}
