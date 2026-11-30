package design.inherent.skyweavecompat.client.flashback;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.time.Instant;
import java.util.Objects;

/** A failed recording stays failed even after its worker retires. Raw output is retained. */
public final class RecordingFailure extends IllegalStateException {
    /** Observed native progress only; neither counter verifies files or packet semantics. */
    public record CapturePoint(String channel, String nativeAction, String nativeOutput, String thread,
                               Long completedWorkerTicks, Integer writerState, Integer lastClientQueuedTicks) {
        public CapturePoint {
            channel = bounded(Objects.requireNonNull(channel));
            nativeAction = bounded(nativeAction);nativeOutput = bounded(nativeOutput);thread = bounded(thread);
            if (completedWorkerTicks != null && completedWorkerTicks < 0 || lastClientQueuedTicks != null && lastClientQueuedTicks < 0)
                throw new IllegalArgumentException("Observed recording ticks must be nonnegative");
        }
        public CapturePoint clientObservation(Integer queuedTicks) {
            return new CapturePoint(channel,nativeAction,nativeOutput,thread,completedWorkerTicks,writerState,queuedTicks);
        }
        public CapturePoint outputChannel(String channel,String output) {
            return new CapturePoint(channel,nativeAction,output,thread,completedWorkerTicks,writerState,lastClientQueuedTicks);
        }
    }
    public record Status(String code, String operation, String outputFolder, String causeType,
                         String causeMessage, boolean workerRetired, int pendingTasks, boolean outputFolderPresent,
                         boolean recoveredRecording, String observedAt, RecordingRetainedOutput.Status retainedOutput, String failureId,
                         CapturePoint capturePoint, String timeBasis, String recoveryRangeStatus) { }
    private final String failureId=java.util.UUID.randomUUID().toString();
    private final String operation;
    private final Path folder;
    private final CapturePoint capturePoint;
    private volatile Status status;
    private volatile RecordingRetainedOutput retainedOutput;
    public void attachRetainedOutput(RecordingRetainedOutput value) { retainedOutput = Objects.requireNonNull(value); }
    private volatile Path reportFile;
    private volatile Exception reportFailure;

    public RecordingFailure(String operation, Path folder, RuntimeException cause) {
        this(operation,folder,cause,new CapturePoint("unavailable",null,null,Thread.currentThread().getName(),null,null,null));
    }
    public RecordingFailure(String operation, Path folder, RuntimeException cause, CapturePoint capturePoint) {
        super("Recording failed during " + Objects.requireNonNull(operation) + "; captured output is retained", Objects.requireNonNull(cause));
        this.operation = operation;
        this.folder = Objects.requireNonNull(folder).toAbsolutePath().normalize();
        this.capturePoint = Objects.requireNonNull(capturePoint);
    }
    public synchronized void observe(boolean retired, int pendingTasks) {
        if (pendingTasks < 0) throw new IllegalArgumentException("Pending task count must be nonnegative");
        Throwable root = getCause();
        for (int i = 0; i < 16 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
        boolean folderPresent;
        try { folderPresent = Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS); }
        catch (RuntimeException unavailable) { folderPresent = false; }
        status = new Status(retired ? "RECORDING_FAILED_STOPPED" : "RECORDING_FAILED_PENDING", operation,
                folder.toString(), root.getClass().getName(), bounded(root.getMessage()), retired, pendingTasks,
                folderPresent, false, Instant.now().toString(), retainedOutput == null ? null : retainedOutput.status(),failureId,
                capturePoint,"native_replay_ticks_20hz","REQUIRES_RANGE_VALIDATION");
        reportFile = null;
        reportFailure = null;
        // Every observation gets a fresh diagnostic file. Never replace native
        // metadata or a pre-existing file, and never claim this is a replay.
        try {
            if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Recording output is not an existing directory");
            reportFile = Files.createTempFile(folder, "skyweave-recording-failure-", ".json");
            Files.writeString(reportFile, new GsonBuilder().setPrettyPrinting().create().toJson(status) + "\n", StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException failure) { reportFailure = failure; }
    }
    public boolean hasUnsavedRetainedData() {
        var retained = retainedOutput;
        if (retained == null) return false;
        return retained.hasUnsavedData();
    }
    public String failureId(){return failureId;}
    public RecordingRetainedOutput.Status retryRetainedFiles(java.util.function.BooleanSupplier cancelled)throws IOException{
        requireRetired();return retainedOutput.retryFiles(cancelled);
    }
    public RecordingRetainedOutput.Discarded discardUnsavedMemory(String confirmation)throws IOException{
        if(!failureId.equals(confirmation))throw new RecordingChunkValidator.Refused("CONFIRMATION_MISMATCH","Use the current failure ID to confirm discarding unsaved memory");
        requireRetired();return retainedOutput.discardMemory();
    }
    private void requireRetired()throws IOException{
        if(status==null||!status.workerRetired())throw new RecordingChunkValidator.Refused("WORKER_PENDING","The recording worker has not retired");
        if(retainedOutput==null)throw new RecordingChunkValidator.Refused("RAW_DATA_UNAVAILABLE","No retained recording source is available");
    }
    public Status status() { return status; }
    public Path reportFile() { return reportFile; }
    public Exception reportFailure() { return reportFailure; }
    public String summary() {
        Throwable root = getCause();
        for (int i = 0; i < 16 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
        String message = root instanceof java.nio.file.FileSystemException file && file.getReason() != null
                ? file.getReason() : root.getMessage();
        if (message == null || message.isBlank()) message = root.getClass().getSimpleName();
        return message.length() <= 160 ? message : message.substring(0, 157) + "...";
    }
    private static String bounded(String message) { return message == null || message.length() <= 4096 ? message : message.substring(0, 4096); }
}
