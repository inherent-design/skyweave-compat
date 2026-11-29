/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/** Own bounded event storage; no Minecraft access, foreign initialization, or early file I/O. */
public final class CreativeConfigTrace {
    private static final ConcurrentLinkedQueue<Map<String,Object>> EVENTS=new ConcurrentLinkedQueue<>();
    private static final AtomicInteger SEQUENCE=new AtomicInteger(),DROPPED=new AtomicInteger();
    private static final ConcurrentLinkedQueue<String> ERRORS=new ConcurrentLinkedQueue<>();
    private static final String ROOT="team.creative.creativecore.common.config.holder.CreativeConfigRegistry";

    public static void registration(String phase,Object owner,String name,Object value) {record(phase,owner,name,value);}
    public static void lookup(String phase,Object owner,String name,Object actual) {record(phase,owner,name,actual);}
    private static void record(String phase,Object owner,String name,Object actual) {
        try {recordObserved(phase,owner,name,actual);}
        catch(Throwable error){if(ERRORS.size()<16)ERRORS.add(error.toString());}
    }
    private static void recordObserved(String phase,Object owner,String name,Object actual) {
        if(!owner.getClass().getName().equals(ROOT))return;
        int sequence=SEQUENCE.incrementAndGet();if(sequence>256){DROPPED.incrementAndGet();return;}
        var row=new LinkedHashMap<String,Object>();row.put("sequence",sequence);row.put("nanoTime",System.nanoTime());row.put("phase",phase);row.put("name",name);row.put("thread",Thread.currentThread().getName());row.put("registryIdentity",System.identityHashCode(owner));
        if(!phase.equals("lookup-begin")) {
            row.put("valueMeaning",phase.startsWith("registration-")?"original source argument, not a returned key":"original getter result");
            row.put("nullValue",actual==null);
            if(actual!=null){row.put("valueClass",actual.getClass().getName());row.put("valueIdentity",System.identityHashCode(actual));}
        }
        var stack=new ArrayList<String>();
        for(var frame:Thread.currentThread().getStackTrace())if(!frame.getClassName().equals(Thread.class.getName()) && !frame.getClassName().equals(CreativeConfigTrace.class.getName()) && stack.size()<12)stack.add(frame.getClassName()+"."+frame.getMethodName());
        row.put("stack",stack);
        if(phase.equals("registration-return") || phase.equals("lookup-return") && actual==null)try {
            Object pairs=field(owner,"fields"),index=field(pairs,"keyIndex");
            if(!(index instanceof Map<?,?> map) || map.size()>64 || !(pairs instanceof List<?> list) || list.size()>64)throw new IllegalStateException("Root structure bound exceeded");
            row.put("keyIndex",new LinkedHashMap<>(map));var values=new ArrayList<Map<String,Object>>();
            for(Object pair:list){var entry=new LinkedHashMap<String,Object>();Object key=field(pair,"key"),value=field(pair,"value");entry.put("key",String.valueOf(key));entry.put("nullValue",value==null);if(value!=null){entry.put("valueClass",value.getClass().getName());entry.put("valueIdentity",System.identityHashCode(value));}values.add(entry);}
            row.put("pairs",values);
        }catch(Throwable error){row.put("structureReadError",error.toString());}
        EVENTS.add(Collections.unmodifiableMap(row));
    }
    public static JsonObject snapshot() {
        var value=new JsonObject();value.addProperty("scope","Actual original root registration/lookup callbacks; no registry writes, exception suppression, or synchronization around original operations. Observation can affect scheduling.");value.addProperty("dropped",DROPPED.get());value.add("observationErrors",new Gson().toJsonTree(new ArrayList<>(ERRORS)));value.add("events",new Gson().toJsonTree(new ArrayList<>(EVENTS)));return value;
    }
    private static Object field(Object owner,String name)throws Exception {
        for(Class<?> type=owner.getClass();type!=null;type=type.getSuperclass())try{Field field=type.getDeclaredField(name);field.setAccessible(true);return field.get(owner);}catch(NoSuchFieldException absent){}
        throw new NoSuchFieldException(name);
    }
}
