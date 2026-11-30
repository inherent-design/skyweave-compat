package design.inherent.skyweavecompat.client.flashback;

import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Admission and retirement of one native saver queue. Closing retains admitted tasks. */
public final class RecordingAdmission<T> {
    public static final long WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
    public static final long FINISH_NANOS = TimeUnit.SECONDS.toNanos(5);
    public enum Reason { FULL, BUSY, INTERRUPTED, CLOSED, STOPPED, FAILED, DRAIN_PENDING }
    public static final class Refused extends IllegalStateException {
        private final Reason reason;
        private Refused(Reason reason, Throwable cause) {
            super(switch (reason) {
                case FULL -> "Recording queue did not free space before the admission deadline";
                case BUSY -> "Recording admission remained busy until its deadline";
                case INTERRUPTED -> "Recording submission was interrupted";
                case CLOSED -> "Recording admission is closed";
                case STOPPED -> "Recording worker has stopped";
                case FAILED -> "Recording worker failed";
                case DRAIN_PENDING -> "Recording worker has not stopped before the finalization deadline; output remains pending";
            }, cause);
            this.reason = reason;
        }
        public Reason reason() { return reason; }
    }

    /** A producer that raced normal recorder closure did not fail the recording. */
    public static boolean isNormalCloseRefusal(boolean recorderClosed, RuntimeException failure) {
        return recorderClosed && failure instanceof Refused refusal && refusal.getCause() == null
                && (refusal.reason() == Reason.CLOSED || refusal.reason() == Reason.STOPPED);
    }

    private final BlockingQueue<T> queue;
    private final BooleanSupplier nativeStopped;
    private final Supplier<Throwable> nativeFailure;
    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition changed = lock.newCondition();
    private final CountDownLatch terminal = new CountDownLatch(1);
    private volatile Thread worker;
    private boolean closed,stopped;
    private Throwable failure;

    public RecordingAdmission(BlockingQueue<T> queue, BooleanSupplier nativeStopped, Supplier<Throwable> nativeFailure) {
        this.queue = Objects.requireNonNull(queue);
        this.nativeStopped = Objects.requireNonNull(nativeStopped);
        this.nativeFailure = Objects.requireNonNull(nativeFailure);
    }

    public void submit(T task, long waitNanos) {
        Objects.requireNonNull(task);
        if (waitNanos < 0) throw new IllegalArgumentException("Admission wait must be nonnegative");
        if (Thread.currentThread().isInterrupted()) throw refused(Reason.INTERRUPTED);
        long start = System.nanoTime();
        try {
            if (!lock.tryLock(waitNanos, TimeUnit.NANOSECONDS)) throw refused(Reason.BUSY);
            try {
                for (;;) {
                    Throwable error = failure != null ? failure : nativeFailure.get();
                    if (error != null) throw new Refused(Reason.FAILED, error);
                    if (stopped || nativeStopped.getAsBoolean()) throw refused(Reason.STOPPED);
                    if (closed) throw refused(Reason.CLOSED);
                    if (queue.offer(task)) return;
                    long remaining = waitNanos - (System.nanoTime() - start);
                    if (remaining <= 0) throw refused(Reason.FULL);
                    // Await releases the admission lock. The worker can take
                    // another task, and close can withdraw waiting producers.
                    changed.awaitNanos(remaining);
                }
            } finally { lock.unlock(); }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new Refused(Reason.INTERRUPTED, interrupted);
        }
    }

    public void close() {
        close(WAIT_NANOS);
    }
    private void close(long waitNanos) {
        if (Thread.currentThread().isInterrupted()) throw refused(Reason.INTERRUPTED);
        try {
            if (!lock.tryLock(waitNanos, TimeUnit.NANOSECONDS)) throw refused(Reason.BUSY);
            try { closed = true; changed.signalAll(); }
            finally { lock.unlock(); }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new Refused(Reason.INTERRUPTED, interrupted);
        }
    }
    public void taskTaken() { lock.lock(); try { changed.signalAll(); } finally { lock.unlock(); } }
    public void failed(Throwable cause) {
        Objects.requireNonNull(cause);
        lock.lock();try { if (failure == null) failure = cause; closed = true; changed.signalAll(); }finally { lock.unlock(); }
    }
    public void workerStarted() {
        lock.lock();
        try {
            if (worker != null) throw new IllegalStateException("Recording worker was already bound");
            worker = Thread.currentThread();
        } finally { lock.unlock(); }
    }
    public void stopped() {
        lock.lock();
        try { stopped = true; closed = true; changed.signalAll(); }
        finally { lock.unlock(); terminal.countDown(); }
    }
    /** Requests native drain, then waits for the actual worker thread, without forcing it. */
    public void finish(Runnable requestStop, long waitNanos) {
        Objects.requireNonNull(requestStop);
        if (waitNanos < 0) throw new IllegalArgumentException("Finalization wait must be nonnegative");
        if (Thread.currentThread() == worker) throw new IllegalStateException("Recording worker cannot finalize itself");
        long start = System.nanoTime();
        close(Math.min(WAIT_NANOS, remaining(start, waitNanos)));
        requestStop.run();
        try {
            if (!terminal.await(remaining(start, waitNanos), TimeUnit.NANOSECONDS)) throw refused(Reason.DRAIN_PENDING);
            var observed = worker;
            if (observed == null) throw new IllegalStateException("Stopped recording worker was never bound");
            while (observed.isAlive()) {
                long remaining = remaining(start, waitNanos);
                if (remaining == 0) throw refused(Reason.DRAIN_PENDING);
                TimeUnit.NANOSECONDS.timedJoin(observed, remaining);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new Refused(Reason.INTERRUPTED, interrupted);
        }
        lock.lock();
        try {
            Throwable error = failure != null ? failure : nativeFailure.get();
            if (error != null) throw new Refused(Reason.FAILED, error);
        } finally { lock.unlock(); }
    }
    private static long remaining(long start, long budget) {
        return Math.max(0, budget - (System.nanoTime() - start));
    }
    public boolean workerRetired() { var observed = worker; return terminal.getCount() == 0 && observed != null && !observed.isAlive(); }
    private static Refused refused(Reason reason) { return new Refused(reason, null); }
}
