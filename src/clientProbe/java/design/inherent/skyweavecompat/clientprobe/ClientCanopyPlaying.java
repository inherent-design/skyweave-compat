/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.client.Minecraft;

/** Read actual optional rendering/input owners only in an explicitly marked playing-cohort control. */
final class ClientCanopyPlaying {
    private static Object irisApi;
    private static Method shadowPass;

    static boolean admit(JsonObject marker,JsonObject report,Path root)throws Exception {
        if(!marker.has("canopyPlaying"))return true;
        var mc=Minecraft.getInstance();var config=marker.getAsJsonObject("canopyPlaying");
        check(mc.player!=null && mc.level!=null && mc.screen==null,"Playing-cohort admission has no live owner");
        timing(report);
        var libraries=new JsonObject();
        for(var e:Map.of("reform","179dbbc9caf062a13435d71f128626ccc65340bf60000e93490a6eedea449d4e","lootr_styled","150fd4cb44b7388153762e37efb8b504ae343698465be0f0bb91383aabbf2888").entrySet()){
            var path=net.neoforged.fml.ModList.get().getModFileById(e.getKey()).getFile().getFilePath();var sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));check(sha.equals(e.getValue()),"Actual public consumer/library archive differs: "+e.getKey());var library=new JsonObject();library.addProperty("path",path.toString());library.addProperty("sha256",sha);library.addProperty("version",net.neoforged.fml.ModList.get().getModContainerById(e.getKey()).orElseThrow().getModInfo().getVersion().toString());libraries.add(e.getKey(),library);
        }
        report.add("playingPublicLibraries",libraries);
        var keys=new JsonArray();
        for(var key:mc.options.keyMappings){
            if(key.getKey().getValue()==org.lwjgl.glfw.GLFW.GLFW_KEY_H){
                var row=new JsonObject();row.addProperty("name",key.getName());row.addProperty("key",key.saveString());row.addProperty("modifier",key.getKeyModifier().toString());row.addProperty("contextActive",key.getKeyConflictContext().isActive());keys.add(row);
                if(key.getKeyModifier()==net.neoforged.neoforge.client.settings.KeyModifier.NONE && key.getKeyConflictContext().isActive())check(key.getName().equals("key.parachutist.toggle"),"Another native in-world unmodified H owner remains: "+key.getName());
            }
        }
        var accessories=Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("accessories.key.open_accessories_screen")).findFirst().orElseThrow();
        check(accessories.saveString().equals("key.keyboard.y"),"Fixture Accessories relocation differs");
        report.add("playingNativeHBindings",keys);report.addProperty("playingAccessoriesKey",accessories.saveString());report.addProperty("playingDynamicFpsDisabled",true);
        var iris=Class.forName("net.irisshaders.iris.Iris");var api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");irisApi=api.getMethod("getInstance").invoke(null);shadowPass=api.getMethod("isRenderingShadowPass");
        var errors=(Optional<?>)iris.getMethod("getStoredError").invoke(null);check(errors.isEmpty(),"Actual Iris retained an error: "+errors);
        var selected=(String)iris.getMethod("getCurrentPackName").invoke(null);boolean enabled=config.get("shaderEnabled").getAsBoolean();
        var irisConfig=iris.getMethod("getIrisConfig").invoke(null);check((Boolean)irisConfig.getClass().getMethod("areShadersEnabled").invoke(irisConfig)==enabled,"Actual Iris enabled state differs");
        var manager=iris.getMethod("getPipelineManager").invoke(null);var pipeline=manager.getClass().getMethod("getPipelineNullable").invoke(manager);if(pipeline==null)return false;
        boolean inUse=(Boolean)api.getMethod("isShaderPackInUse").invoke(irisApi);check(inUse==enabled,"Actual Iris shader use differs");
        var path=root.resolve("shaderpacks").resolve(config.get("shaderFile").getAsString());check(path.getParent().equals(root.resolve("shaderpacks")) && Files.isRegularFile(path),"Selected fixture shader file missing");
        check(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))).equals(config.get("shaderSha256").getAsString()),"Actual fixture shader bytes differ");
        if(enabled)check(Objects.equals(selected,path.getFileName().toString()) && pipeline.getClass().getName().equals("net.irisshaders.iris.pipeline.IrisRenderingPipeline"),"Actual native shader pack/pipeline differs: "+selected+"/"+pipeline.getClass().getName());
        var actual=new JsonObject();actual.addProperty("shaderEnabled",enabled);actual.addProperty("shaderPack",selected);actual.addProperty("pipeline",pipeline.getClass().getName());actual.addProperty("shaderFile",path.getFileName().toString());actual.add("shaderSha256",config.get("shaderSha256"));actual.addProperty("nativeErrors",errors.isPresent()?1:0);report.add("playingShaderAdmission",actual);return true;
    }
    static void timing(JsonObject report)throws Exception {
        if(net.neoforged.fml.ModList.get().isLoaded("dynamic_fps")){
            var type=Class.forName("dynamic_fps.impl.config.DynamicFPSConfig");var value=type.getField("INSTANCE").get(null);
            check(!(Boolean)type.getMethod("enabled").invoke(value),"Playing fixture Dynamic FPS native config remains enabled");
            check((Boolean)Class.forName("dynamic_fps.impl.DynamicFPSMod").getMethod("isDisabled").invoke(null),"Playing fixture Dynamic FPS effective suppression remains active");
        }else throw new AssertionError("Selected playing cohort unexpectedly lacks Dynamic FPS");
        report.addProperty("playingDynamicFpsDisabled",true);
    }
    static JsonObject retained(JsonObject marker)throws Exception {
        var expected=marker.getAsJsonObject("canopyPlaying");boolean enabled=expected.get("shaderEnabled").getAsBoolean();var iris=Class.forName("net.irisshaders.iris.Iris");var config=iris.getMethod("getIrisConfig").invoke(null);var manager=iris.getMethod("getPipelineManager").invoke(null);var pipeline=manager.getClass().getMethod("getPipelineNullable").invoke(manager);var errors=(Optional<?>)iris.getMethod("getStoredError").invoke(null);var pack=(String)iris.getMethod("getCurrentPackName").invoke(null);
        check(pipeline!=null && errors.isEmpty() && (Boolean)config.getClass().getMethod("areShadersEnabled").invoke(config)==enabled,"Native Iris state changed during view/reload: "+errors);
        var api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");check((Boolean)api.getMethod("isShaderPackInUse").invoke(irisApi)==enabled,"Native shader use changed during view/reload");
        if(enabled)check(Objects.equals(pack,expected.get("shaderFile").getAsString()) && pipeline.getClass().getName().equals("net.irisshaders.iris.pipeline.IrisRenderingPipeline"),"Native selected pipeline changed during view/reload");
        var row=new JsonObject();row.addProperty("shaderEnabled",enabled);row.addProperty("shaderPack",pack);row.addProperty("pipeline",pipeline.getClass().getName());row.addProperty("nativeErrors",0);return row;
    }
    static boolean shadow(){
        if(irisApi==null)return false;
        try{return (Boolean)shadowPass.invoke(irisApi);}catch(ReflectiveOperationException failure){throw new IllegalStateException("Cannot read native Iris shadow pass",failure);}
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
