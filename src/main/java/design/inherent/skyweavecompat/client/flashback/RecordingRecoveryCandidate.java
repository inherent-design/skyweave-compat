package design.inherent.skyweavecompat.client.flashback;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** A separate native-format directory, structurally fenced and still pending native playback. */
public final class RecordingRecoveryCandidate {
    public record Chunk(String name, Path source, RecordingChunkValidator.Result validation, String prefixSha256) { }
    public record Result(Path directory, int completeTicks, List<Chunk> chunks, List<String> notes,
                         boolean nativePlaybackVerified, Map<String,String> fileSha256) { }
    public static final class CopyFailed extends IOException {
        private final Path partialDirectory;
        CopyFailed(Path directory,Exception cause){super("Recovery copy failed; inspect the retained partial directory before retrying",cause);partialDirectory=directory;}
        public Path partialDirectory(){return partialDirectory;}
        public String code(){return getCause() instanceof RecordingChunkValidator.Refused r&&r.code().equals("CANCELLED")?"RECOVERY_COPY_CANCELLED":"RECOVERY_COPY_FAILED";}
    }
    public static Result prepare(RecordingFailure.Status failure,Path destination,Set<String> actions,
                                 BooleanSupplier cancelled)throws IOException {
        if(!failure.workerRetired())throw new RecordingChunkValidator.Refused("WORKER_PENDING","Recording worker has not retired");
        var retained=failure.retainedOutput();
        if(retained==null||retained.ownerMetadataPath()==null)throw new RecordingChunkValidator.Refused("METADATA_UNAVAILABLE","Recording metadata has not been saved. Retry saving retained data before preparing a copy");
        Path original=Path.of(failure.outputFolder());
        if(!Files.isDirectory(original,LinkOption.NOFOLLOW_LINKS))throw new RecordingChunkValidator.Refused("SOURCE_UNAVAILABLE","Original recording folder is unavailable");
        Path root=original.toRealPath();
        JsonObject owner=readMeta(owned(root,Path.of(retained.ownerMetadataPath())));
        if(!owner.has("uuid")||!owner.has("chunks")||!owner.get("chunks").isJsonObject())throw new RecordingChunkValidator.Refused("INVALID_METADATA","Native owner identity/chunks are missing");
        try{UUID.fromString(owner.get("uuid").getAsString());}catch(RuntimeException invalid){throw new RecordingChunkValidator.Refused("INVALID_METADATA","Native recording identity is invalid");}
        var notes=new ArrayList<String>();
        JsonObject durable=null;
        for(String name:List.of("metadata.json","metadata.json.old")){
            Path p=root.resolve(name);
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
            try{
                var candidate=readMeta(p);
                if(!owner.get("uuid").equals(candidate.get("uuid")))throw new RecordingChunkValidator.Refused("IDENTITY_MISMATCH","Durable metadata belongs to another recording");
                if(!candidate.has("chunks")||!candidate.get("chunks").isJsonObject())throw new JsonParseException("Missing chunks");
                durable=candidate;break;
            }catch(RecordingChunkValidator.Refused invalid){
                if(!invalid.code().equals("INVALID_METADATA"))throw invalid;
                notes.add("Invalid "+name+" retained unchanged");
            }catch(JsonParseException|IllegalStateException invalid){notes.add("Invalid "+name+" retained unchanged");}
        }
        var inputs=new LinkedHashMap<String,Path>();
        if(durable!=null){int ordinal=0;for(String name:durable.getAsJsonObject("chunks").keySet()){
            String expected="c"+ordinal+".flashback";ordinal++;
            if(!name.equals(expected))throw new RecordingChunkValidator.Refused("INVALID_METADATA","Native chunk order is not contiguous");
            inputs.put(name,root.resolve(name));
        }}
        RecordingRetainedOutput.Capture current=null;
        for(var capture:retained.captures()){
            if(!capture.completeFile())continue;
            Path p=owned(root,Path.of(capture.path()));
            if(Files.size(p)!=capture.bytes())throw new RecordingChunkValidator.Refused("SOURCE_CHANGED","Retained byte count changed");
            if(capture.kind().equals("POPPED_CHUNK")){
                String name=capture.nativeChunk();
                if(name==null||!name.matches("c[0-9]+\\.flashback"))throw new RecordingChunkValidator.Refused("INVALID_METADATA","Native popped chunk name is invalid");
                if(!inputs.containsKey(name)&&!name.equals("c"+inputs.size()+".flashback"))throw new RecordingChunkValidator.Refused("MISSING_CHUNK","Popped chunk does not follow the committed prefix");
                inputs.put(name,p);
            }else if(capture.kind().equals("CURRENT_WRITER")&&capture.writerState()==2)current=capture;
        }
        if(current!=null)inputs.put("c"+inputs.size()+".flashback",owned(root,Path.of(current.path())));
        if(inputs.isEmpty())throw new RecordingChunkValidator.Refused("NO_COMPLETE_TICK","No native chunk source is available");
        var caches=new RecordingCacheIndex(root,cancelled);var chunks=new ArrayList<Chunk>();var cacheEnds=new TreeMap<Integer,Integer>();int ticks=0;
        for(var input:inputs.entrySet()){
            RecordingChunkValidator.checkCancel(cancelled);
            RecordingChunkValidator.Result validation;
            try{validation=RecordingChunkValidator.validate(input.getValue(),actions,caches,cancelled);}
            catch(RecordingChunkValidator.Refused invalid){
                if(chunks.isEmpty()||invalid.code().equals("CANCELLED"))throw invalid;
                notes.add(input.getKey()+": "+invalid.code());break;
            }
            if(chunks.isEmpty()&&validation.snapshotBytes()==0)throw new RecordingChunkValidator.Refused("INITIAL_SNAPSHOT_UNAVAILABLE","The original initial snapshot is missing");
            chunks.add(new Chunk(input.getKey(),input.getValue(),validation,hashPrefix(input.getValue(),validation.prefixBytes(),cancelled)));
            if(validation.completeTicks()>Integer.MAX_VALUE-ticks)throw new RecordingChunkValidator.Refused("NATIVE_TICK_LIMIT","Recovered ticks exceed the native metadata domain");
            ticks+=validation.completeTicks();
            validation.cacheMaxOrdinals().forEach((group,last)->cacheEnds.merge(group,last,Math::max));
            if(!validation.stopCode().equals("COMPLETE")){notes.add(input.getKey()+": "+validation.stopCode());break;}
        }
        var cacheBytes=new TreeMap<Integer,Long>();var cacheHashes=new TreeMap<Integer,String>();
        for(var e:cacheEnds.entrySet()){long bytes=caches.prefixBytes(e.getKey(),e.getValue());cacheBytes.put(e.getKey(),bytes);cacheHashes.put(e.getKey(),hashPrefix(caches.path(e.getKey()),bytes,cancelled));}
        Path target=destination.toAbsolutePath().normalize();
        Path parent=target.getParent().toRealPath();target=parent.resolve(target.getFileName());
        if(target.startsWith(root)||root.startsWith(target))throw new RecordingChunkValidator.Refused("DESTINATION_CONFLICT","Recovery copy must be separate from original data");
        Files.createDirectory(target); // CREATE_NEW semantics; never merge with an existing destination.
        try{
            var manifest=new TreeMap<String,String>();
            for(var chunk:chunks){copyPrefix(chunk.source(),target.resolve(chunk.name()),chunk.validation().prefixBytes(),cancelled,chunk.prefixSha256());manifest.put(chunk.name(),chunk.prefixSha256());}
            if(!cacheBytes.isEmpty()){
                Path cacheTarget=Files.createDirectory(target.resolve("level_chunk_caches"));
                for(var e:cacheBytes.entrySet()){copyPrefix(caches.path(e.getKey()),cacheTarget.resolve(e.getKey().toString()),e.getValue(),cancelled,cacheHashes.get(e.getKey()));manifest.put("level_chunk_caches/"+e.getKey(),cacheHashes.get(e.getKey()));}
            }
            Path icon=root.resolve("icon.png");if(Files.isRegularFile(icon,LinkOption.NOFOLLOW_LINKS)){
                String iconHash=hashPrefix(icon,Files.size(icon),cancelled);copyPrefix(icon,target.resolve("icon.png"),Files.size(icon),cancelled,iconHash);manifest.put("icon.png",iconHash);
            }
            // Parsing and hashing source files are separate observations. Validate the
            // bytes actually copied before publishing metadata, including cache fences.
            var copiedCaches=new RecordingCacheIndex(target,cancelled);
            for(var chunk:chunks){
                var copied=RecordingChunkValidator.validate(target.resolve(chunk.name()),actions,copiedCaches,cancelled);
                var expected=chunk.validation();
                if(!copied.stopCode().equals("COMPLETE")||copied.prefixBytes()!=expected.prefixBytes()
                        ||copied.snapshotBytes()!=expected.snapshotBytes()||copied.completeTicks()!=expected.completeTicks()
                        ||!copied.cacheMaxOrdinals().equals(expected.cacheMaxOrdinals()))
                    throw new RecordingChunkValidator.Refused("SOURCE_CHANGED","Copied native range differs from its validation");
            }
            var metadata=owner.deepCopy();var nativeChunks=new JsonObject();
            for(var chunk:chunks){
                var originalChunk=owner.getAsJsonObject("chunks").get(chunk.name());
                var meta=originalChunk!=null&&originalChunk.isJsonObject()?originalChunk.getAsJsonObject().deepCopy():new JsonObject();
                meta.addProperty("duration",chunk.validation().completeTicks());nativeChunks.add(chunk.name(),meta);
            }
            metadata.add("chunks",nativeChunks);metadata.addProperty("total_ticks",ticks);
            RecordingChunkValidator.checkCancel(cancelled);
            String json=new GsonBuilder().setPrettyPrinting().create().toJson(metadata)+"\n";
            Files.writeString(target.resolve("metadata.json"),json,StandardOpenOption.CREATE_NEW);
            manifest.put("metadata.json",HexFormat.of().formatHex(digest().digest(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
            return new Result(target,ticks,List.copyOf(chunks),List.copyOf(notes),false,Map.copyOf(manifest));
        }catch(IOException|RuntimeException failed){throw new CopyFailed(target,failed);}
    }
    private static JsonObject readMeta(Path path)throws IOException{
        try{return JsonParser.parseString(Files.readString(path)).getAsJsonObject();}
        catch(JsonParseException|IllegalStateException invalid){throw new RecordingChunkValidator.Refused("INVALID_METADATA","Native metadata cannot be read: "+path.getFileName());}
    }
    private static Path owned(Path root,Path path)throws IOException{
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))throw new RecordingChunkValidator.Refused("SOURCE_UNAVAILABLE","Retained source is not a regular file");
        Path actual=path.toRealPath();if(!root.equals(actual.getParent()))throw new RecordingChunkValidator.Refused("SOURCE_UNAVAILABLE","Retained source leaves the original recording folder");return actual;
    }
    private static void copyPrefix(Path source,Path target,long bytes,BooleanSupplier cancelled,String expectedHash)throws IOException{
        if(!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS)||Files.size(source)<bytes)throw new RecordingChunkValidator.Refused("SOURCE_CHANGED","Validated source became unavailable");
        var digest=digest();
        try(var in=Files.newInputStream(source,LinkOption.NOFOLLOW_LINKS);var out=Files.newOutputStream(target,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){
            byte[] buffer=new byte[32768];long copied=0;
            while(copied<bytes){RecordingChunkValidator.checkCancel(cancelled);int n=in.read(buffer,0,(int)Math.min(buffer.length,bytes-copied));if(n<0)throw new EOFException("Validated prefix was truncated");out.write(buffer,0,n);digest.update(buffer,0,n);copied+=n;}
        }
        if(!HexFormat.of().formatHex(digest.digest()).equals(expectedHash))throw new RecordingChunkValidator.Refused("SOURCE_CHANGED","Validated source bytes changed during copying");
    }
    private static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
    static String hashPrefix(Path source,long bytes,BooleanSupplier cancelled)throws IOException{
        var digest=digest();
        try(var in=Files.newInputStream(source,LinkOption.NOFOLLOW_LINKS)){
            byte[] buffer=new byte[32768];long read=0;
            while(read<bytes){RecordingChunkValidator.checkCancel(cancelled);int n=in.read(buffer,0,(int)Math.min(buffer.length,bytes-read));if(n<0)throw new EOFException("Validated source was truncated");digest.update(buffer,0,n);read+=n;}
        }
        return HexFormat.of().formatHex(digest.digest());
    }
    private RecordingRecoveryCandidate() { }
}
