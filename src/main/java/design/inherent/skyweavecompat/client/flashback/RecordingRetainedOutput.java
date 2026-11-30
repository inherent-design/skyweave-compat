package design.inherent.skyweavecompat.client.flashback;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Exact failed-writer data, not an archive or a claim of a playable range. */
public final class RecordingRetainedOutput {
    @FunctionalInterface public interface Read { void copy(int offset, byte[] target, int length); }
    public record Source(int bytes, int writerState, Read read) {
        public Source { if (bytes < 0) throw new IllegalArgumentException("Negative retained byte count");Objects.requireNonNull(read); }
    }
    public record Capture(String kind, String nativeChunk, int writerState, int bytes, String path,
                          boolean completeFile, boolean memorySourceRetained, String writeFailure, String metadataPath, boolean metadataComplete, String metadataFailure) { }
    public record Status(String code, List<Capture> captures, String ownerMetadataPath,
                         String ownerMetadataFailure, boolean ownerMetadataInMemory, String captureFailure, boolean recoveredRecording) { }
    public record Discarded(long rawBytes, int metadataDocuments) { }
    private record Pending(String name, String metadata, Source source) { }
    private record Saved(String path, boolean complete, String failure) { }
    private final Path folder;
    private volatile boolean requested;
    private volatile List<Capture> captures = List.of();
    private volatile String captureCode = "NOT_CAPTURED";
    private volatile Saved ownerMetadata = new Saved(null, false, null);
    private volatile String rawOwnerMetadata;
    // The native worker owns capture. Explicit retry/discard owns these sources
    // only after actual native worker retirement; status reads never join I/O.
    private Pending pending;
    private final Map<Capture,Source> memorySources = new HashMap<>();
    private boolean captured;
    private volatile String rawChunkMetadata;
    private volatile String captureFailure;
    private volatile boolean memoryDiscarded;

    public RecordingRetainedOutput(Path folder) { this.folder = Objects.requireNonNull(folder).toAbsolutePath().normalize(); }
    public void request() { requested = true; }
    public boolean requested() { return requested; }
    public void beginChunk(String name, String metadata) {
        if (pending != null) throw new IllegalStateException("Previous native chunk write remains unsettled");
        pending = new Pending(Objects.requireNonNull(name), Objects.requireNonNull(metadata), null);
    }
    public void popped(byte[] bytes, int state) {
        Objects.requireNonNull(bytes);
        if (pending == null || pending.source != null) throw new IllegalStateException("No single native chunk write owns popped bytes");
        pending = new Pending(pending.name, pending.metadata, new Source(bytes.length, state,
                (offset, target, length) -> System.arraycopy(bytes, offset, target, 0, length)));
    }
    public void committedChunk() { pending = null; }

    /** Client-owner metadata is retained verbatim; its counters are not committed-range authority. */
    public void ownerMetadata(String metadata) {
        rawOwnerMetadata = Objects.requireNonNull(metadata);
        ownerMetadata = saveText("skyweave-retained-owner-metadata-", metadata);
    }
    public String rawOwnerMetadata() { return rawOwnerMetadata; }
    public String rawChunkMetadata() { return rawChunkMetadata; }
    public void ownerMetadataFailure(RuntimeException failure) { ownerMetadata = new Saved(null, false, describe(failure)); }
    public void captureFailure(RuntimeException failure) { captureFailure = describe(failure);captureCode = "RAW_CAPTURE_FAILED"; }

    /** Called once by the native writer's owner before its retirement is published. */
    public void capture(Source current) {
        if (captured) throw new IllegalStateException("Native failed-writer data was already captured");
        captured = true;
        var rows = new ArrayList<Capture>();
        if (pending != null && pending.source != null) {
            rawChunkMetadata = pending.metadata;
            var metadata = saveText("skyweave-retained-chunk-metadata-", pending.metadata);
            var row=save("POPPED_CHUNK", pending.name, pending.source, metadata,()->false);
            remember(row,pending.source);rows.add(row);
        }
        var row=save("CURRENT_WRITER", null, Objects.requireNonNull(current), null,()->false);
        remember(row,current);rows.add(row);
        captures = List.copyOf(rows);
        pending = null;
        updateCode();
    }
    public Status status() {
        var metadata = ownerMetadata;
        return new Status(memoryDiscarded ? "UNSAVED_MEMORY_DISCARDED" : metadata.failure == null ? captureCode : "RAW_RETENTION_INCOMPLETE", captures, metadata.path, metadata.failure, rawOwnerMetadata != null, captureFailure, false);
    }
    public boolean hasUnsavedData() {
        var rows=captures;var metadata=ownerMetadata;
        return rows.stream().anyMatch(row->row.memorySourceRetained || (!row.metadataComplete && rawChunkMetadata!=null))
                || (metadata.failure!=null && rawOwnerMetadata!=null);
    }
    /** Caller must establish native retirement and serialize recovery operations. */
    synchronized Status retryFiles(BooleanSupplier cancelled)throws IOException {
        var rows=new ArrayList<>(captures);
        for(int i=0;i<rows.size();i++){
            RecordingChunkValidator.checkCancel(cancelled);
            var old=rows.get(i);var source=memorySources.get(old);
            Saved metadata=old.kind.equals("POPPED_CHUNK") ? new Saved(old.metadataPath,old.metadataComplete,old.metadataFailure) : null;
            if(metadata!=null&&!metadata.complete&&rawChunkMetadata!=null)metadata=saveText("skyweave-retained-chunk-metadata-",rawChunkMetadata,cancelled);
            Capture row;
            if(source!=null)row=save(old.kind,old.nativeChunk,source,metadata,cancelled);
            else row=new Capture(old.kind,old.nativeChunk,old.writerState,old.bytes,old.path,old.completeFile,old.memorySourceRetained,old.writeFailure,
                    metadata==null?old.metadataPath:metadata.path,metadata==null?old.metadataComplete:metadata.complete,metadata==null?old.metadataFailure:metadata.failure);
            memorySources.remove(old);if(source!=null)remember(row,source);
            rows.set(i,row);captures=List.copyOf(rows);updateCode();
            RecordingChunkValidator.checkCancel(cancelled);
        }
        if(!ownerMetadata.complete&&rawOwnerMetadata!=null)ownerMetadata=saveText("skyweave-retained-owner-metadata-",rawOwnerMetadata,cancelled);
        RecordingChunkValidator.checkCancel(cancelled);updateCode();return status();
    }
    /** Explicit release of unsaved references only; never deletes or replaces a file. */
    synchronized Discarded discardMemory() {
        if(!hasUnsavedData())return new Discarded(0,0);
        long bytes=memorySources.values().stream().mapToLong(Source::bytes).sum();
        int documents=(!ownerMetadata.complete&&rawOwnerMetadata!=null?1:0)
                +(captures.stream().anyMatch(row->!row.metadataComplete)&&rawChunkMetadata!=null?1:0);
        memorySources.clear();rawOwnerMetadata=null;rawChunkMetadata=null;
        captures=captures.stream().map(row->new Capture(row.kind,row.nativeChunk,row.writerState,row.bytes,row.path,row.completeFile,false,row.writeFailure,row.metadataPath,row.metadataComplete,row.metadataFailure)).toList();
        memoryDiscarded=true;return new Discarded(bytes,documents);
    }
    private void remember(Capture row,Source source){if(row.memorySourceRetained)memorySources.put(row,source);}
    private void updateCode(){captureCode=captureFailure!=null?"RAW_CAPTURE_FAILED":captures.stream().allMatch(row->row.completeFile&&row.metadataComplete)?"RAW_FILES_RETAINED_UNVERIFIED":"RAW_RETENTION_INCOMPLETE";}
    private Capture save(String kind, String nativeChunk, Source source, Saved metadata,BooleanSupplier cancelled) {
        Path path = null;
        try {
            requireFolder();
            RecordingChunkValidator.checkCancel(cancelled);
            path = Files.createTempFile(folder, "skyweave-retained-native-", ".bin");
            try (var channel = FileChannel.open(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                byte[] scratch = new byte[Math.min(32768, source.bytes)];
                for (int offset = 0; offset < source.bytes;) {
                    RecordingChunkValidator.checkCancel(cancelled);
                    int length = Math.min(scratch.length, source.bytes - offset);
                    source.read.copy(offset, scratch, length);
                    var buffer = ByteBuffer.wrap(scratch, 0, length);
                    while (buffer.hasRemaining()) channel.write(buffer);
                    offset += length;
                }
                RecordingChunkValidator.checkCancel(cancelled);
                channel.force(true);
            }
            return new Capture(kind, nativeChunk, source.writerState, source.bytes, path.toString(), true, false, null, metadata == null ? null : metadata.path, metadata == null || metadata.complete, metadata == null ? null : metadata.failure);
        } catch (IOException | RuntimeException failure) {
            // Preserve the original source without allocating another full copy.
            return new Capture(kind, nativeChunk, source.writerState, source.bytes, path == null ? null : path.toString(), false, true, describe(failure), metadata == null ? null : metadata.path, metadata == null || metadata.complete, metadata == null ? null : metadata.failure);
        }
    }
    private Saved saveText(String prefix, String value) {
        return saveText(prefix,value,()->false);
    }
    private Saved saveText(String prefix, String value,BooleanSupplier cancelled) {
        Path path = null;
        try {
            requireFolder();RecordingChunkValidator.checkCancel(cancelled);path = Files.createTempFile(folder, prefix, ".json");
            try(var channel=FileChannel.open(path,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){
                var bytes=ByteBuffer.wrap(value.getBytes(StandardCharsets.UTF_8));
                while(bytes.hasRemaining()){RecordingChunkValidator.checkCancel(cancelled);channel.write(bytes);}
                RecordingChunkValidator.checkCancel(cancelled);channel.force(true);
            }
            return new Saved(path.toString(), true, null);
        } catch (IOException | RuntimeException failure) { return new Saved(path == null ? null : path.toString(), false, describe(failure)); }
    }
    private void requireFolder() throws IOException {
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Recording output is not an existing directory");
    }
    private static String describe(Exception failure) {
        String text = failure.getClass().getName() + ": " + failure.getMessage();
        return text.length() <= 4096 ? text : text.substring(0, 4096);
    }
}
