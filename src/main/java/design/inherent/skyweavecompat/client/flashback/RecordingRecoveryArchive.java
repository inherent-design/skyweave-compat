package design.inherent.skyweavecompat.client.flashback;

import com.google.gson.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.*;

/** Publishes the existing native ZIP layout; keeps the prepared folder and original failure data. */
public final class RecordingRecoveryArchive {
    public record Result(Path archive, long bytes, String recordingId, int completeTicks,
                         Path retainedPartial, List<String> notes, boolean nativePlaybackVerified) { }
    public static final class PublicationFailed extends IOException {
        private final Path partialArchive,destination;
        private final boolean destinationMayExist;
        PublicationFailed(Path partialArchive,Path destination,boolean destinationMayExist,Exception cause){
            super(destinationMayExist?"Archive publication could not be confirmed; inspect the destination before retrying":"Archive was not published; prepared data and any partial archive were retained",cause);
            this.partialArchive=partialArchive;this.destination=destination;this.destinationMayExist=destinationMayExist;
        }
        public Path partialArchive(){return partialArchive;}
        public Path destination(){return destination;}
        public boolean destinationMayExist(){return destinationMayExist;}
    }
    private record Entry(Path path,long bytes,String sha256) { }
    private record Input(String recordingId,SortedMap<String,Entry> entries) { }

    public static Result publish(RecordingRecoveryCandidate.Result candidate,Path destination,Set<String> actions,
                                 BooleanSupplier cancelled)throws IOException{
        Path root=candidate.directory();
        if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))throw refused("SOURCE_UNAVAILABLE","The prepared copy is unavailable; prepare a new copy from the retained recording");
        root=root.toRealPath();Path target=destination.toAbsolutePath().normalize();
        target=target.getParent().toRealPath().resolve(target.getFileName());
        if(target.startsWith(root)||root.startsWith(target))throw refused("DESTINATION_CONFLICT","The archive must be separate from its prepared copy");
        if(Files.exists(target,LinkOption.NOFOLLOW_LINKS))throw new FileAlreadyExistsException(target.toString());
        var input=validate(candidate,root,actions,cancelled);
        Path partial=null;boolean attemptedPublication=false;
        try{
            // Stage outside the native replay list. The final name appears only after verification.
            partial=Files.createTempFile(root.getParent(),".skyweave-recovery-",".partial");
            try(var zip=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(partial,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)))){
                zip.setLevel(1); // Same native layout and compression policy; no new replay format.
                for(var item:input.entries.entrySet()){
                    RecordingChunkValidator.checkCancel(cancelled);zip.putNextEntry(new ZipEntry(item.getKey()));
                    var spec=item.getValue();var digest=digest();long copied=0;
                    try(var source=Files.newInputStream(spec.path,LinkOption.NOFOLLOW_LINKS)){
                        byte[] block=new byte[32768];int count;
                        while((count=source.read(block))>=0){
                            RecordingChunkValidator.checkCancel(cancelled);
                            if(count>spec.bytes-copied)throw refused("SOURCE_CHANGED","A prepared file grew during archive creation");
                            zip.write(block,0,count);digest.update(block,0,count);copied+=count;
                        }
                    }
                    if(copied!=spec.bytes||!hex(digest.digest()).equals(spec.sha256))throw refused("SOURCE_CHANGED","Prepared bytes changed during archive creation");
                    zip.closeEntry();
                }
            }
            try(var channel=FileChannel.open(partial,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)){channel.force(true);}
            verify(partial,input.entries,cancelled);
            RecordingChunkValidator.checkCancel(cancelled);
            attemptedPublication=true;
            try{Files.createLink(target,partial);}
            catch(UnsupportedOperationException unsupported){throw refused("ARCHIVE_PUBLICATION_UNSUPPORTED","This storage cannot publish an archive without replacing a file. The prepared copy and partial archive were kept");}
            // Once published, cancellation cannot roll back the archive. Check the actual published name.
            if(!Files.isSameFile(target,partial))throw refused("ARCHIVE_PUBLICATION_UNCERTAIN","Published archive identity differs; inspect both paths before retrying");
            verify(target,input.entries,()->false);
            var notes=new ArrayList<>(candidate.notes());Path retained=partial;
            try{Files.delete(partial);retained=null;}
            catch(IOException|RuntimeException cleanup){notes.add("Archive saved; its complete staging link remains at "+partial);}
            return new Result(target,Files.size(target),input.recordingId,candidate.completeTicks(),retained,List.copyOf(notes),false);
        }catch(IOException|RuntimeException failed){
            boolean unsupported=failed instanceof RecordingChunkValidator.Refused refused&&refused.code().equals("ARCHIVE_PUBLICATION_UNSUPPORTED");
            boolean uncertain=attemptedPublication&&!(failed instanceof FileAlreadyExistsException)&&!unsupported;
            throw new PublicationFailed(partial,target,uncertain,failed);
        }
    }
    private static Input validate(RecordingRecoveryCandidate.Result candidate,Path root,Set<String> actions,BooleanSupplier cancelled)throws IOException{
        var manifest=candidate.fileSha256();Path metaPath=root.resolve("metadata.json");
        requireFile(metaPath);
        String json=Files.readString(metaPath);
        if(!hex(digest().digest(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))).equals(manifest.get("metadata.json")))throw refused("SOURCE_CHANGED","Prepared metadata changed; prepare a new copy before saving an archive");
        JsonObject metadata;String recordingId;
        try{metadata=JsonParser.parseString(json).getAsJsonObject();recordingId=UUID.fromString(metadata.get("uuid").getAsString()).toString();}
        catch(RuntimeException invalid){throw refused("INVALID_METADATA","Prepared recording metadata is invalid");}
        var expected=new TreeSet<String>();expected.add("metadata.json");
        var caches=new RecordingCacheIndex(root,cancelled);int ticks=0,ordinal=0;
        try{
            var chunks=metadata.getAsJsonObject("chunks");
            if(chunks.size()!=candidate.chunks().size()||candidate.completeTicks()<=0)throw refused("SOURCE_CHANGED","Prepared chunk range changed");
            for(var chunk:candidate.chunks()){
                RecordingChunkValidator.checkCancel(cancelled);String name="c"+(ordinal++)+".flashback";
                if(!name.equals(chunk.name())||!chunk.prefixSha256().equals(manifest.get(name)))throw refused("INVALID_METADATA","Prepared chunk identity changed");
                Path file=root.resolve(name);var checked=RecordingChunkValidator.validate(file,actions,caches,cancelled);
                if(!checked.stopCode().equals("COMPLETE")||checked.prefixBytes()!=Files.size(file)
                        ||checked.completeTicks()!=chunk.validation().completeTicks()||checked.snapshotBytes()!=chunk.validation().snapshotBytes()
                        ||!checked.cacheMaxOrdinals().equals(chunk.validation().cacheMaxOrdinals())
                        ||chunks.getAsJsonObject(name).get("duration").getAsInt()!=checked.completeTicks())throw refused("SOURCE_CHANGED","Prepared native range changed");
                if(checked.completeTicks()>Integer.MAX_VALUE-ticks)throw refused("NATIVE_TICK_LIMIT","Prepared range exceeds native replay time");
                ticks+=checked.completeTicks();expected.add(name);
                for(int group:checked.cacheMaxOrdinals().keySet())expected.add("level_chunk_caches/"+group);
            }
            if(ticks!=candidate.completeTicks()||metadata.get("total_ticks").getAsInt()!=ticks)throw refused("SOURCE_CHANGED","Prepared duration changed");
        }catch(JsonParseException|IllegalStateException|NullPointerException invalid){throw refused("INVALID_METADATA","Prepared chunk metadata is invalid");}
        if(manifest.containsKey("icon.png"))expected.add("icon.png");
        if(!expected.equals(manifest.keySet()))throw refused("INVALID_METADATA","Prepared file manifest does not match the native replay range");
        var entries=new TreeMap<String,Entry>();
        for(String name:expected){
            Path file=root.resolve(name);requireFile(file);
            if(!file.toRealPath().startsWith(root))throw refused("SOURCE_UNAVAILABLE","A prepared file leaves its copy folder");
            long bytes=Files.size(file);String sha=manifest.get(name);
            if(!RecordingRecoveryCandidate.hashPrefix(file,bytes,cancelled).equals(sha))throw refused("SOURCE_CHANGED","A prepared file changed; prepare a new copy before saving an archive");
            entries.put(name,new Entry(file,bytes,sha));
        }
        return new Input(recordingId,entries);
    }
    private static void verify(Path archive,SortedMap<String,Entry> expected,BooleanSupplier cancelled)throws IOException{
        var seen=new HashSet<String>();
        try(var zip=new ZipFile(archive.toFile())){
            var entries=zip.entries();
            while(entries.hasMoreElements()){
                RecordingChunkValidator.checkCancel(cancelled);var item=entries.nextElement();var spec=expected.get(item.getName());
                if(spec==null||!seen.add(item.getName())||item.getSize()!=spec.bytes)throw refused("ARCHIVE_INVALID","Archive entries differ from the prepared copy");
                var digest=digest();var crc=new CRC32();long read=0;
                try(var source=zip.getInputStream(item)){
                    byte[] block=new byte[32768];int count;
                    while((count=source.read(block))>=0){
                        RecordingChunkValidator.checkCancel(cancelled);
                        if(count>spec.bytes-read)throw refused("ARCHIVE_INVALID","Archive entry exceeds its prepared size");
                        digest.update(block,0,count);crc.update(block,0,count);read+=count;
                    }
                }
                if(read!=spec.bytes||!hex(digest.digest()).equals(spec.sha256)||crc.getValue()!=item.getCrc())throw refused("ARCHIVE_INVALID","Archive bytes differ from the prepared copy");
            }
            if(!seen.equals(expected.keySet()))throw refused("ARCHIVE_INVALID","Archive is missing prepared files");
        }
    }
    private static void requireFile(Path path)throws IOException{if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))throw refused("SOURCE_UNAVAILABLE","A prepared file is missing or is not a regular file");}
    private static RecordingChunkValidator.Refused refused(String code,String detail){return new RecordingChunkValidator.Refused(code,detail);}
    private static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
    private static String hex(byte[] bytes){return HexFormat.of().formatHex(bytes);}
    private RecordingRecoveryArchive(){ }
}
