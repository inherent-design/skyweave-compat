/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Bounded registry-structure reads before original CreativeCore configuration loading. */
final class CreativeConfigReadback {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report,marker,value=new JsonObject();
    private final JsonArray snapshots=new JsonArray();
    private int joinedTicks;

    CreativeConfigReadback(Path root,JsonObject report,JsonObject marker)throws Exception {
        this.root=root;this.report=report;this.marker=marker;
        check(marker.get("trackingRole").getAsString().equals("viewer"),"Config readback requires a passive TCP viewer");
        for(var pair:Map.of("creativecore","2.13.55","cmdcam","2.2.9").entrySet()) {
            var file=ModList.get().getModFileById(pair.getKey());
            check(file!=null && ModList.get().getModContainerById(pair.getKey()).orElseThrow().getModInfo().getVersion().toString().equals(pair.getValue()),"Unexpected config diagnostic provider");
            String hash=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file.getFile().getFilePath())));
            check(hash.equals(marker.getAsJsonObject("inputs").getAsJsonObject(pair.getKey()).get("sha256").getAsString()),"Config provider archive differs");
            value.addProperty(pair.getKey()+"Sha256",hash);
        }
        value.addProperty("scope","Read-only exact-provider ROOT names, key index and pair identities before original native client-level config load. No registry/config mutation, exception suppression, fabricated login or flight acceptance.");
        value.add("snapshots",snapshots);report.add("creativeConfigReadback",value);
        // The probe mod constructor runs during parallel mod construction.
        // Do not initialize/read a foreign registry before its native setup has finished.
        value.addProperty("deferredUntilNativeTitle",true);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,(LevelEvent.Load event)->{
            if(event.getLevel().isClientSide())capture("before_native_client_level_load");
        });
    }
    void capture(String phase) {
        try {
            check(snapshots.size()<8,"Config snapshot bound exceeded");
            var row=new JsonObject();row.addProperty("phase",phase);row.addProperty("thread",Thread.currentThread().getName());
            Object registry=Class.forName("team.creative.creativecore.common.config.holder.CreativeConfigRegistry").getField("ROOT").get(null);
            Object pairs=field(registry,"fields"),index=field(pairs,"keyIndex");
            row.addProperty("registryIdentity",System.identityHashCode(registry));row.addProperty("pairsIdentity",System.identityHashCode(pairs));
            var names=(Collection<?>)registry.getClass().getMethod("names").invoke(registry);check(names.size()<64,"Config root-name bound exceeded");
            var named=new JsonArray();
            for(Object name:names){var entry=new JsonObject();entry.addProperty("name",String.valueOf(name));Object found=registry.getClass().getMethod("getField",String.class).invoke(registry,name);entry.addProperty("nullField",found==null);if(found!=null){entry.addProperty("fieldClass",found.getClass().getName());entry.addProperty("fieldIdentity",System.identityHashCode(found));}named.add(entry);}
            row.add("namedFields",named);check(index instanceof Map<?,?> && ((Map<?,?>)index).size()<64,"Config index bound exceeded");row.add("keyIndex",new Gson().toJsonTree(index));
            check(pairs instanceof List<?> && ((List<?>)pairs).size()<64,"Config pair bound exceeded");var contents=new JsonArray();
            for(Object pair:(List<?>)pairs){var entry=new JsonObject();Object key=field(pair,"key"),item=field(pair,"value");entry.addProperty("key",String.valueOf(key));entry.addProperty("nullValue",item==null);if(item!=null){entry.addProperty("valueClass",item.getClass().getName());entry.addProperty("valueIdentity",System.identityHashCode(item));}contents.add(entry);}
            row.add("pairs",contents);snapshots.add(row);write();
        }catch(Throwable failure){value.addProperty("diagnosticReadError",failure.toString());try{write();}catch(Exception ignored){failure.printStackTrace();}}
    }
    boolean joined()throws Exception {
        check(!value.has("diagnosticReadError"),"Config diagnostic read failed");
        var connection=mc.getConnection().getConnection();
        check(!connection.isMemoryConnection() && connection.getRemoteAddress() instanceof InetSocketAddress address && address.getAddress().isLoopbackAddress() && address.getPort()==marker.get("tcpPort").getAsInt(),"Config readback is not the declared native TCP connection");
        check(mc.player.isSpectator(),"Config viewer is not the original native spectator");
        if(++joinedTicks<20)return false;
        check(snapshots.asList().stream().anyMatch(x->x.getAsJsonObject().get("phase").getAsString().equals("before_native_client_level_load")),"Native client-level callback not observed");
        capture("native_join_survived");check(!value.has("diagnosticReadError"),"Final config diagnostic read failed");value.addProperty("nativeJoinedTicks",joinedTicks);value.addProperty("passed",true);write();return true;
    }
    void finish() {
        if(!Boolean.getBoolean("skyweave_compat.probe.creativeConfigTrace"))return;
        try {
            if(!Boolean.getBoolean("skyweave_compat.probe.creativeConfigReadback"))capture("native_tracking_stopped");
            JsonObject trace=CreativeConfigTrace.snapshot();value.add("producerTrace",trace);
            var registrations=new HashSet<String>();int lookups=0,nativeLookups=0,structureErrors=0;
            for(var item:trace.getAsJsonArray("events")) {
                var row=item.getAsJsonObject();String phase=row.get("phase").getAsString();
                if(phase.equals("registration-return"))registrations.add(row.get("name").getAsString());
                if(phase.equals("lookup-return")) {
                    lookups++;
                    if(row.getAsJsonArray("stack").asList().stream().anyMatch(x->x.getAsString().startsWith("team.creative.creativecore.common.config.event.ConfigEventHandler.")))nativeLookups++;
                }
                if(row.has("structureReadError"))structureErrors++;
            }
            boolean qualified=trace.get("dropped").getAsInt()==0 && trace.getAsJsonArray("observationErrors").isEmpty() && structureErrors==0 && registrations.containsAll(Set.of("creativecore","cmdcam")) && lookups>0 && nativeLookups>0;
            trace.addProperty("originalLookupReturns",lookups);trace.addProperty("nativeConfigHandlerLookupReturns",nativeLookups);trace.addProperty("structureReadErrors",structureErrors);trace.addProperty("qualified",qualified);
            if(!qualified){report.addProperty("passed",false);value.addProperty("traceQualificationFailed",true);}
            write();
        }
        catch(Throwable error){report.addProperty("passed",false);report.addProperty("creativeConfigTraceWriteError",error.toString());}
    }
    private void write()throws Exception {Files.writeString(root.resolve("creative-config-readback.json"),new GsonBuilder().setPrettyPrinting().create().toJson(value)+"\n");}
    private static Object field(Object owner,String name)throws Exception {
        for(Class<?> type=owner.getClass();type!=null;type=type.getSuperclass())try{Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(NoSuchFieldException absent){}
        throw new NoSuchFieldException(name);
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
