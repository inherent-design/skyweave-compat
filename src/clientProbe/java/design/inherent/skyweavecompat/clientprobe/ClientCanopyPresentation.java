/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.clientprobe.mixin.CanopyTextureMapAccess;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Native H and resource reload drive the journey; geometry and texture callbacks are passive. */
public final class ClientCanopyPresentation {
    private static ClientCanopyPresentation active;
    private java.util.function.Supplier<AbstractClientPlayer> target=()->Minecraft.getInstance().player;
    private boolean remote;
    private final boolean tracking;
    private Path peer;
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report,marker,windows=new JsonObject();
    private final JsonArray inputs,captures=new JsonArray();
    private final boolean nativeControl;
    private final List<String> modes;
    private final List<CameraType> views=List.of(CameraType.FIRST_PERSON,CameraType.THIRD_PERSON_BACK,CameraType.THIRD_PERSON_FRONT);
    private final Map<Object,IdentityHashMap<ModelPart,String>> partsByLayer=new WeakHashMap<>();
    private final Deque<Context> contexts=new ArrayDeque<>();
    private final Map<String,String> originalTexture=new HashMap<>();
    private String stage="joining",label,error;
    private int sequence,tick,frames,caseIndex,epoch,viewIndex,viewStart,measureStart;
    private boolean captureDone,capturePending,stowed;
    private CompletableFuture<Void> reload;
    private ItemStack expected=ItemStack.EMPTY;
    private record Context(AbstractClientPlayer player,JsonObject window,IdentityHashMap<ModelPart,String> parts) {}

    ClientCanopyPresentation(Path root,JsonObject report,JsonArray inputs,JsonObject marker){
        this.root=root;this.report=report;this.inputs=inputs;this.marker=marker;
        tracking=marker.has("canopyTrackingRole") && marker.get("canopyTrackingRole").getAsString().equals("primary");
        if(tracking){try{peer=CanopyTrackingViewerFiles.peer(root,marker,"primary");}catch(Exception e){throw new IllegalStateException(e);}}
        nativeControl=marker.get("nativePouchControl").getAsBoolean();modes=nativeControl?List.of("native"):List.of("rig","backpack");active=this;
        report.add("canopyRenderWindows",windows);report.add("canopyCaptures",captures);report.add("inputs",inputs);
        report.addProperty("presentationScope","Actual TCP owner original H, native local-player cube compilation, registered fabric textures, three native camera types and resource reload. Separate original chest-canopy pouch-positive control. No synthetic player/pose/texture/visibility assignment, remote viewer, hardware, shader, full cohort or universal fitting claim.");
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event)->{if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL && mc.screen==null && mc.getOverlay()==null)frames++;});
    }
    boolean tick(JsonObject state,int tick)throws Exception {
        this.tick=tick;check(error==null,"Native canopy observation failed: "+error);
        check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_FOCUSED)==GLFW.GLFW_TRUE,"Canopy view fixture lost its owned window");
        if(stage.equals("finishing")){
            var end=JsonParser.parseString(Files.readString(root.resolve("wingsuit-server-trace.json"))).getAsJsonObject();
            if(end.has("passed") && end.get("passed").getAsBoolean()){report.addProperty("passed",true);report.addProperty("nativeWorldFrames",frames);return true;}return false;
        }
        if(mc.screen!=null || mc.getOverlay()!=null)return false;
        if(tracking) {
            var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("stage",stage);out.addProperty("label",stage.equals("capture")?currentLabel():label);out.addProperty("epoch",epoch);out.addProperty("stowed",stowed);out.add("expected",ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),expected).getOrThrow());
            CanopyTrackingViewerFiles.publish(root.resolve("canopy-owner-view.json"),out);
        }
        if(stage.equals("await-viewer-finish")) {
            if(!Files.isRegularFile(root.resolve("canopy-viewer-done.json")))return false;
            var done=CanopyTrackingViewerFiles.read(root.resolve("canopy-viewer-done.json"),peer,marker);
            check(done.get("passed").getAsBoolean() && done.get("windows").getAsInt()==modes.size()*7 && done.get("resultSha256").getAsString().equals(CanopyTrackingViewerFiles.hash(peer.resolve("wingsuit-client-result.json"))),"Unmatched completed native canopy viewer");
            report.add("nativeCanopyViewerProof",done);request("finish");stage="finishing";return false;
        }
        String phase=state.get("phase").getAsString();
        if(stage.equals("joining") && phase.equals("joined")){
            if(!ClientCanopyPlaying.admit(marker,report,root))return false;
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_EQUIPMENT)!=nativeControl,"Wrong actual client equipment control");
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_BACKPACK)!=nativeControl,"Wrong actual client backpack control");
            var models=new JsonObject();
            for(int i=0;i<8;i++){String name="E0CanopyProbe"+(i==0?"":i);var uuid=UUID.nameUUIDFromBytes(("OfflinePlayer:"+name).getBytes(java.nio.charset.StandardCharsets.UTF_8));models.addProperty(name,net.minecraft.client.resources.DefaultPlayerSkin.get(uuid).model().toString());}
            report.add("nativeDefaultSkinCandidates",models);
            if(tracking && !Files.isRegularFile(root.resolve("canopy-viewer-connected.json")))return false;
            if(tracking)CanopyTrackingViewerFiles.read(root.resolve("canopy-viewer-connected.json"),peer,marker);
            request("begin");stage="ready";return false;
        }
        if(state.get("sequence").getAsInt()!=sequence)return false;
        if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05f && state.get("fallDistance").getAsFloat()>.05f
                && !decode(state.get("canopy")).isEmpty() && ItemStack.matches(decode(state.get("canopy")),ParachuteState.equipped(mc.player))
                && (nativeControl || com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString()))){
            mc.options.hideGui=true;report.addProperty("fixtureHideGui",true);pulse();stage="opening";
        }
        else if(stage.equals("opening") && phase.equals("opened") && ParachuteState.fullyOpen(mc.player)){
            expected=decode(state.get("canopy"));check(!expected.isEmpty() && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Render source did not replicate");epoch=0;viewIndex=0;stowed=false;startView();
        }else if(stage.equals("view-settling") && frames-viewStart>=2){
            label=currentLabel();measureStart=frames;stage="measuring";
        }else if(stage.equals("measuring") && frames-measureStart>=12){
            verifyWindow();label=null;captureDone=false;capturePending=true;
            String name="canopy-"+currentLabel()+".png";
            Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),message->mc.execute(()->{
                try{check(Files.size(root.resolve("screenshots").resolve(name))>0,"Missing native view capture");captures.add("screenshots/"+name);captureDone=true;capturePending=false;}catch(Throwable failure){record(failure);}
            }));stage="capture";
        }else if(stage.equals("capture") && captureDone && !capturePending && remoteAcknowledged(currentLabel())){
            if(stowed){if(++caseIndex<modes.size()){request("begin");stage="ready";}else{if(tracking)stage="await-viewer-finish";else{request("finish");stage="finishing";}}}
            else if(++viewIndex<views.size())startView();
            else if(epoch==0){label=null;reload=mc.reloadResourcePacks();stage="reloading";}
            else{pulse();stage="closing";}
        }else if(stage.equals("reloading") && reload.isDone() && remoteReloaded()){
            reload.join();check(ParachuteState.deployed(mc.player) && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Native reload lost canopy source");epoch=1;viewIndex=0;startView();
        }else if(stage.equals("closing") && phase.equals("case-complete") && !ParachuteState.deployed(mc.player)){
            stowed=true;viewIndex=1;startView();
        }
        if(!expected.isEmpty() && !stowed && !List.of("ready","opening","joining","closing","finishing").contains(stage))
            check(ParachuteState.deployed(mc.player) && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"View/reload changed deployed payload");
        return false;
    }
    private String currentLabel(){return modes.get(caseIndex)+"-e"+epoch+"-"+(stowed?"stowed-":"")+views.get(viewIndex).name();}
    private void startView(){mc.options.setCameraType(views.get(viewIndex));label=null;viewStart=frames;stage="view-settling";}
    private JsonObject window(){
        if(!windows.has(label)){
            var w=new JsonObject();w.addProperty("label",label);w.addProperty("camera",mc.options.getCameraType().name());w.addProperty("epoch",epoch);w.addProperty("stowed",stowed);w.addProperty("firstRecordFrame",frames);w.addProperty("layerEntries",0);w.add("compiledCalls",new JsonObject());w.add("compiledCubes",new JsonObject());w.add("samples",new JsonArray());w.add("textures",new JsonObject());windows.add(label,w);
        }return windows.getAsJsonObject(label);
    }
    public static void begin(Object layer,AbstractClientPlayer player,Map<String,ModelPart> roots){
        var a=active;if(a==null)return;
        JsonObject window=null;IdentityHashMap<ModelPart,String> parts=new IdentityHashMap<>();
        if(a.label!=null && player==a.target.get() && a.mc.screen==null && a.mc.getOverlay()==null){
            window=a.window();
            if(a.marker.has("canopyPlaying") && ClientCanopyPlaying.shadow()){
                if(!window.has("shadow")){var shadow=new JsonObject();shadow.addProperty("layerEntries",0);shadow.add("compiledCalls",new JsonObject());shadow.add("compiledCubes",new JsonObject());shadow.add("samples",new JsonArray());shadow.add("textures",new JsonObject());window.add("shadow",shadow);}
                window=window.getAsJsonObject("shadow");
            }
            increment(window,"layerEntries",1);window.addProperty("skinModel",player.getSkin().model().toString());
            var ids=window.has("layerIds")?window.getAsJsonArray("layerIds"):new JsonArray();var id=new JsonPrimitive(System.identityHashCode(layer));if(!ids.contains(id))ids.add(id);window.add("layerIds",ids);
            parts=a.partsByLayer.computeIfAbsent(layer,key->{var result=new IdentityHashMap<ModelPart,String>();roots.forEach((name,part)->part.getAllParts().forEach(child->result.put(child,name)));return result;});
        }
        a.contexts.push(new Context(player,window,parts));
    }
    public static void end(AbstractClientPlayer player){var a=active;if(a==null)return;if(a.contexts.isEmpty()){a.record(new AssertionError("Native canopy layer context ended without entry"));return;}if(a.contexts.pop().player()!=player)a.record(new AssertionError("Native canopy layer actor changed"));}
    public static void compiled(ModelPart part,PoseStack.Pose pose,int cubes){
        var a=active;if(a==null || a.contexts.isEmpty())return;var context=a.contexts.peek();String group=context.parts().get(part);if(context.window()==null || group==null)return;
        try{
            var w=context.window();var counts=w.getAsJsonObject("compiledCalls");increment(counts,group,1);increment(w.getAsJsonObject("compiledCubes"),group,cubes);w.addProperty("lastFrame",a.frames);
            var matrix=pose.pose().get(new float[16]);boolean finite=true;for(float v:matrix)finite &= Float.isFinite(v);
            for(float v:new float[]{part.x,part.y,part.z,part.xRot,part.yRot,part.zRot,part.xScale,part.yScale,part.zScale})finite &= Float.isFinite(v);
            if(counts.get(group).getAsInt()<=2 || !finite){var sample=new JsonObject();sample.addProperty("group",group);sample.addProperty("frame",a.frames);sample.addProperty("cubes",cubes);sample.addProperty("finite",finite);var values=new JsonArray();for(float value:matrix)if(Float.isFinite(value))values.add(value);else values.add(Float.toString(value));sample.add("matrix",values);w.getAsJsonArray("samples").add(sample);}
            check(finite,"Nonfinite native canopy mesh matrix/part: "+group);
        }catch(Throwable failure){a.record(failure);}
    }
    public static void texture(ItemStack stack,ResourceLocation id){
        var a=active;if(a==null || a.contexts.isEmpty() || a.contexts.peek().window()==null)return;
        try{
            var w=a.contexts.peek().window();var textures=w.getAsJsonObject("textures");if(textures.has(id.toString()))return;
            check(ItemStack.matches(stack,a.expected),"Native texture source differs from selected payload");
            var texture=((CanopyTextureMapAccess)a.mc.getTextureManager()).canopy$registeredTextures().get(id);
            check(texture instanceof DynamicTexture,"Native patterned fabric texture is not registered dynamic image: "+id);
            var image=((DynamicTexture)texture).getPixels();check(image!=null && image.getWidth()==256 && image.getHeight()==256,"Native canopy fabric image missing/dimensions differ");
            var out=new JsonObject();out.addProperty("id",id.toString());out.addProperty("owner",texture.getClass().getName());out.addProperty("instance",System.identityHashCode(texture));out.addProperty("width",image.getWidth());out.addProperty("height",image.getHeight());out.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(image.asByteArray())));textures.add(id.toString(),out);
        }catch(Throwable failure){a.record(failure);}
    }
    private void verifyWindow(){
        String keyLabel=remote?label:currentLabel();JsonObject w=windows.has(keyLabel)?windows.getAsJsonObject(keyLabel):window();w.addProperty("measurementFirstFrame",measureStart);w.addProperty("measurementLastFrame",frames);w.addProperty("observedWorldFrames",frames-measureStart);check(frames-measureStart>=12,"Insufficient actual native world frames");
        if(marker.has("canopyPlaying")){try{w.add("playingShaderState",ClientCanopyPlaying.retained(marker));}catch(Exception failure){throw new IllegalStateException("Cannot verify actual retained shader owner",failure);}}
        var calls=w.getAsJsonObject("compiledCalls");
        if(w.has("shadow")){
            var shadow=w.getAsJsonObject("shadow");var sc=shadow.getAsJsonObject("compiledCalls");check(shadow.get("layerEntries").getAsInt()>0 && count(sc,"harness")>0,"Native Iris shadow pass lost harness");
            check(nativeControl?count(sc,"pack")>0 && count(sc,"packDetails")>0:count(sc,"pack")==0 && count(sc,"packDetails")==0,"Native shadow pouch suppression differs");
            check(stowed?count(sc,"canopy")==0 && count(sc,"lines")==0:count(sc,"canopy")>0 && count(sc,"lines")>0,"Native shadow deployed/stowed geometry differs");
            check(shadow.getAsJsonObject("textures").size()==1,"Native shadow fabric source missing");shadow.addProperty("nativeGeometryChecksPassed",true);
        }
        if(!remote && views.get(viewIndex)==CameraType.FIRST_PERSON){check(w.get("layerEntries").getAsInt()==0,"Minimum native first-person unexpectedly renders owner layer");return;}
        if(remote && expected.isEmpty()){check(w.get("layerEntries").getAsInt()>0 && calls.size()==0 && w.getAsJsonObject("textures").size()==0,"No-source remote layer compiled stale geometry or texture");return;}
        check(count(calls,"harness")>0,"Native harness did not compile");
        check(nativeControl?count(calls,"pack")>0 && count(calls,"packDetails")>0:count(calls,"pack")==0 && count(calls,"packDetails")==0,"Native pouch suppression/control differs");
        check(stowed?count(calls,"canopy")==0 && count(calls,"lines")==0:count(calls,"canopy")>0 && count(calls,"lines")>0,"Native deployed/stowed canopy or suspension lines differ");
        var textures=w.getAsJsonObject("textures");check(textures.size()==1,"Missing/ambiguous native fabric texture");var tex=textures.entrySet().iterator().next().getValue().getAsJsonObject();String hash=tex.get("sha256").getAsString();String key=remote?label.split("-e")[0]:modes.get(caseIndex);if(!originalTexture.containsKey(key))originalTexture.put(key,hash);else check(originalTexture.get(key).equals(hash),"Native fabric pixels changed across view/reload/stow");
    }
    void remoteTarget(java.util.function.Supplier<AbstractClientPlayer> target){this.target=target;remote=true;report.addProperty("presentationScope","Actual native TCP RemotePlayer cube compilation and registered fabric; passive spectator with fixture server camera following, exact selected payload and original resource reload. No synthetic player/pose/texture/visibility assignment, hardware, shaders or universal fitting claim.");}
    void remoteStart(String name,ItemStack payload,boolean closed,int epoch){check(label==null,"Overlapping remote windows");label=name;expected=payload.copy();stowed=closed;this.epoch=epoch;measureStart=frames;}
    boolean remoteReady(){check(error==null,"Remote native witness failed: "+error);return frames-measureStart>=14;}
    void remoteVerify(){measureStart+=2;verifyWindow();label=null;}
    int remoteFrames(){return frames;}
    int remoteWindowCount(){return windows.size();}
    private boolean remoteAcknowledged(String name)throws Exception {
        if(!tracking)return true;Path file=root.resolve("canopy-viewer-ack.json");if(!Files.isRegularFile(file))return false;
        return CanopyTrackingViewerFiles.read(file,peer,marker).get("label").getAsString().equals(name);
    }
    private boolean remoteReloaded()throws Exception {
        if(!tracking)return true;Path file=root.resolve("canopy-viewer-reloaded.json");if(!Files.isRegularFile(file))return false;
        return CanopyTrackingViewerFiles.read(file,peer,marker).get("epoch").getAsInt()==caseIndex+1;
    }
    private void record(Throwable failure){if(error!=null)return;error=failure.toString();report.addProperty("canopyRenderError",error);try{Files.writeString(root.resolve("canopy-render-first-error.json"),report.toString());}catch(Exception ignored){}}
    private static void increment(JsonObject object,String key,int amount){object.addProperty(key,(object.has(key)?object.get(key).getAsInt():0)+amount);}
    private static int count(JsonObject object,String key){return object.has(key)?object.get(key).getAsInt():0;}
    private ItemStack decode(JsonElement value){return ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),value).getOrThrow();}
    private void pulse(){check(mc.screen==null && mc.getOverlay()==null && mc.isWindowActive(),"Native H lost its game/window owner");var mapping=Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow();check(mapping.getKey().getValue()==GLFW.GLFW_KEY_H,"Expected native H binding");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_PRESS,0);mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_RELEASE,0);var row=new JsonObject();row.addProperty("tick",tick);row.addProperty("source","KeyboardHandler.keyPress/H");inputs.add(row);}
    private void request(String operation)throws Exception{var out=new JsonObject();out.addProperty("sequence",++sequence);out.add("nonce",marker.get("nonce"));out.addProperty("operation",operation);out.addProperty("case",caseIndex<modes.size()?modes.get(caseIndex):"complete");var pending=root.resolve("canopy-command.pending");Files.writeString(pending,out.toString());Files.move(pending,root.resolve("canopy-command.json"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
