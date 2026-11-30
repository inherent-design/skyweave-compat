package design.inherent.skyweavecompat.client.flashback;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Native 0.39.10 framing and cache fences; packet semantics still belong to native playback. */
public final class RecordingChunkValidator {
    public static final int MAGIC = -679417724;
    @FunctionalInterface public interface CacheLookup { boolean contains(int index) throws IOException; }
    public record Result(long sourceBytes, long prefixBytes, int snapshotBytes, int completeTicks,
                         String stopCode, Map<Integer,Integer> cacheMaxOrdinals) { }
    public static final class Refused extends IOException {
        private final String code;
        public Refused(String code, String detail) { super(detail);this.code=code; }
        public String code() { return code; }
    }
    public static Result validate(Path path, Set<String> availableActions, CacheLookup caches,
                                  BooleanSupplier cancelled) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new Refused("SOURCE_UNAVAILABLE","Native chunk is not a regular file");
        long size=Files.size(path);
        // Native ReplayWriter/popBytes and ReplayReader use int-indexed buffers.
        if(size>Integer.MAX_VALUE)throw new Refused("NATIVE_SIZE_LIMIT","Native chunk exceeds the writer's int-indexed buffer domain");
        try(var c=new Cursor(path,size)) {
            if(c.integer(size)!=MAGIC)throw new Refused("INVALID_HEADER","Native recording magic differs");
            int count=c.varint(size);
            if(count<=0 || count>availableActions.size())throw new Refused("ACTIONS_UNAVAILABLE","Action table exceeds the admitted native action registry");
            int tick=-1,cache=-1;var names=new HashSet<String>();
            for(int i=0;i<count;i++) {
                checkCancel(cancelled);
                String name=c.name(size);
                if(!availableActions.contains(name))throw new Refused("ACTIONS_UNAVAILABLE","Native action is unavailable: "+name);
                if(!names.add(name))throw new Refused("INVALID_HEADER","Duplicate native action name");
                if(name.equals("flashback:action/next_tick"))tick=i;
                if(name.equals("flashback:action/level_chunk_cached"))cache=i;
            }
            if(tick<0)throw new Refused("INVALID_HEADER","Native tick action is missing");
            int snapshot=c.integer(size);
            if(snapshot<0 || snapshot>size-c.position)throw new Refused("INCOMPLETE_SNAPSHOT","Native snapshot is unfinished or truncated");
            long snapshotEnd=c.position+snapshot;
            var required=new HashMap<Integer,Integer>();
            while(c.position<snapshotEnd)frame(c,snapshotEnd,count,tick,cache,caches,required,null,cancelled);
            long prefix=snapshotEnd;int ticks=0;String stop="COMPLETE";
            var beforeTick=new HashMap<Integer,Integer>();
            while(c.position<size) {
                try {
                    boolean next=frame(c,size,count,tick,cache,caches,required,beforeTick,cancelled);
                    if(next){ticks++;prefix=c.position;beforeTick.clear();}
                } catch(Refused invalidTail) {
                    if(invalidTail.code().equals("CANCELLED"))throw invalidTail;
                    stop=invalidTail.code();break;
                }
            }
            // Requirements added after the last complete tick cannot widen the copied cache prefix.
            for(var old:beforeTick.entrySet()) {
                if(old.getValue()<0)required.remove(old.getKey());else required.put(old.getKey(),old.getValue());
            }
            if(ticks==0)throw new Refused("NO_COMPLETE_TICK","No complete native tick follows the snapshot");
            if(prefix<size && stop.equals("COMPLETE"))stop="UNFINISHED_TICK";
            return new Result(size,prefix,snapshot,ticks,stop,Map.copyOf(required));
        } catch(EOFException truncated) { throw new Refused("TRUNCATED_HEADER","Native header ended before its declared fields"); }
    }
    private static boolean frame(Cursor c,long end,int count,int tick,int cache,CacheLookup caches,
            Map<Integer,Integer> required,Map<Integer,Integer> before,BooleanSupplier cancelled) throws IOException {
        checkCancel(cancelled);
        int id=c.varint(end),length=c.integer(end);
        if(id<0||id>=count||length<0||length>end-c.position)throw new Refused("INCOMPLETE_ACTION","Native action framing exceeds its region");
        long actionEnd=c.position+length;
        if(id==tick&&before==null)throw new Refused("INVALID_SNAPSHOT","Native tick action cannot run within a snapshot");
        if(id==cache) {
            int index=c.varint(actionEnd);
            if(c.position!=actionEnd)throw new Refused("INVALID_CACHE_REFERENCE","Cached chunk action has trailing data");
            if(!caches.contains(index))throw new Refused("MISSING_CACHE_REFERENCE","Cached chunk is unavailable: "+index);
            int group=index/10000,ordinal=index%10000,old=required.getOrDefault(group,-1);
            if(ordinal>old){if(before!=null)before.putIfAbsent(group,old);required.put(group,ordinal);}
        } else {
            if(id==tick&&length!=0)throw new Refused("INVALID_TICK","Native next-tick action contains a payload");
            c.skip(length,end);
        }
        return id==tick;
    }
    static void checkCancel(BooleanSupplier cancelled) throws Refused {
        if(Thread.currentThread().isInterrupted()||cancelled.getAsBoolean())throw new Refused("CANCELLED","Recovery operation was cancelled");
    }
    private static final class Cursor implements AutoCloseable {
        final DataInputStream input;final long size;long position;
        Cursor(Path path,long size)throws IOException{input=new DataInputStream(new BufferedInputStream(Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)));this.size=size;}
        void need(long count,long end)throws Refused{if(count<0||count>end-position)throw new Refused("INCOMPLETE_ACTION","Native field exceeds its declared region");}
        int integer(long end)throws IOException{need(4,end);position+=4;return input.readInt();}
        int varint(long end)throws IOException{
            int value=0;
            for(int shift=0;shift<35;shift+=7){need(1,end);int b=input.readUnsignedByte();position++;if(shift==28&&(b&0xf8)!=0)throw new Refused("INVALID_VARINT","Native nonnegative VarInt overflows");value|=(b&127)<<shift;if((b&128)==0)return value;}
            throw new Refused("INVALID_VARINT","Native VarInt is too long");
        }
        String name(long end)throws IOException{
            int length=varint(end);need(length,end);
            if(length>32767*3)throw new Refused("INVALID_HEADER","Native resource name exceeds its UTF-8 domain");
            byte[] bytes=input.readNBytes(length);if(bytes.length!=length)throw new EOFException();position+=length;
            String text;
            try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString();}
            catch(CharacterCodingException invalid){throw new Refused("INVALID_HEADER","Native resource name is not UTF-8");}
            if(text.length()>32767||!text.matches("[a-z0-9_.-]+:[a-z0-9/._-]+"))throw new Refused("INVALID_HEADER","Invalid native action resource name");
            return text;
        }
        void skip(long length,long end)throws IOException{need(length,end);input.skipNBytes(length);position+=length;}
        public void close()throws IOException{input.close();}
    }
    private RecordingChunkValidator() { }
}
