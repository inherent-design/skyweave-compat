package design.inherent.skyweavecompat.client.flashback;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Complete native cache-entry fences, without decoding or inventing chunk packets. */
public final class RecordingCacheIndex implements RecordingChunkValidator.CacheLookup {
    private final Path folder;
    private final BooleanSupplier cancelled;
    private final Map<Integer,Integer> counts=new HashMap<>();
    public RecordingCacheIndex(Path recordingFolder,BooleanSupplier cancelled){this.folder=recordingFolder.resolve("level_chunk_caches");this.cancelled=cancelled;}
    @Override public boolean contains(int index)throws IOException{
        if(index<0)return false;
        int group=index/10000;
        if(!counts.containsKey(group))counts.put(group,scan(group,9999,false).entries);
        return index%10000<counts.get(group);
    }
    public long prefixBytes(int group,int lastOrdinal)throws IOException{
        if(group<0||lastOrdinal<0||lastOrdinal>=10000)throw new IllegalArgumentException("Invalid native cache range");
        return scan(group,lastOrdinal,true).bytes;
    }
    public Path path(int group){return folder.resolve(Integer.toString(group));}
    private record Scan(int entries,long bytes) { }
    private Scan scan(int group,int last,boolean require)throws IOException{
        Path path=path(group);
        if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)||!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)){
            if(require)throw new RecordingChunkValidator.Refused("MISSING_CACHE_REFERENCE","Native cache file is unavailable");return new Scan(0,0);
        }
        long size=Files.size(path),offset=0;int entries=0;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)))){
            while(entries<=last&&size-offset>=4){
                RecordingChunkValidator.checkCancel(cancelled);
                int length=in.readInt();
                if(length<=0||length>size-offset-4)break;
                in.skipNBytes(length);offset+=4L+length;entries++;
            }
        }
        if(require&&entries<=last)throw new RecordingChunkValidator.Refused("MISSING_CACHE_REFERENCE","Native cache entry is truncated");
        return new Scan(entries,offset);
    }
}
