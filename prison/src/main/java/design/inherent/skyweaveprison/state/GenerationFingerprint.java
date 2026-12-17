package design.inherent.skyweaveprison.state;

import com.google.gson.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Generator codecs may emit maps in different JVM iteration orders; saved identity cannot. */
public final class GenerationFingerprint {
    private GenerationFingerprint() {}
    public static String of(long seed,JsonElement generator) {
        return of(seed,generator,"");
    }
    public static String of(long seed,JsonElement generator,String additionalProfile) {
        var text=canonical(generator,0).toString();
        if(text.length()>131072)throw new IllegalArgumentException("Generator identity exceeds the supported mapping size");
        if(additionalProfile==null||additionalProfile.length()>4096)throw new IllegalArgumentException("Unsupported provider profile identity");
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((seed+"\n"+text+"\n"+additionalProfile).getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static JsonElement canonical(JsonElement value,int depth) {
        if(depth>32)throw new IllegalArgumentException("Generator identity exceeds the supported mapping depth");
        if(value.isJsonObject()) {
            var result=new JsonObject();var object=value.getAsJsonObject();
            for(var key:new TreeSet<>(object.keySet()))result.add(key,canonical(object.get(key),depth+1));
            return result;
        }
        if(value.isJsonArray()) {var result=new JsonArray();value.getAsJsonArray().forEach(v->result.add(canonical(v,depth+1)));return result;}
        return value.deepCopy();
    }
}
