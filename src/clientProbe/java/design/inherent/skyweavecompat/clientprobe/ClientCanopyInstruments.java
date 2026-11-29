/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.*;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.glfw.GLFW;

/** Original registered instrument queries and text during real H-deployed TCP descent. */
public final class ClientCanopyInstruments {
    private static final List<String> CASES=List.of("rig-main","backpack-off","rig-helmet","backpack-head","rig-none","backpack-hidden");
    private static ClientCanopyInstruments active;
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report,marker;
    private final JsonArray inputs,hud=new JsonArray(),queries=new JsonArray(),draws=new JsonArray(),cases=new JsonArray();
    private Object hudOwner;
    private JsonObject currentDraw,lastHud;
    private String stage="joining";
    private int index,sequence,now,warmup,openingAt;
    private JsonObject currentServer;
    private boolean pending,captured;
    private ItemStack expected=ItemStack.EMPTY;

    ClientCanopyInstruments(Path root,JsonObject report,JsonArray inputs,JsonObject marker){
        this.root=root;this.report=report;this.inputs=inputs;this.marker=marker;active=this;
        report.add("inputs",inputs);report.add("canopyInstrumentHud",hud);report.add("canopyInstrumentQueries",queries);report.add("canopyInstrumentDraws",draws);report.add("canopyInstrumentCases",cases);
        report.addProperty("canopyInstrumentScope","Actual TCP H deployment and native descent with main/off altimeters, helmet/Curios Head goggles, instrument removal and hidden GUI. Original registered HUD query/draw forwarded once; fixture equipment, stone surface, teleport and camera only. No HUD/player motion writes during descent, moving-body/DH collision, new world frames, general query-cost, goggles mesh fitting or whole-cohort claim.");
    }
    public static void observe(Object owner,boolean after,boolean enabled,Object level,double lastY,double ground,double descent,int next){
        var s=active;if(s==null || s.mc.player==null)return;
        try{
            s.owner();if(s.hudOwner==null)s.hudOwner=owner;check(s.hudOwner==owner,"Instrument HUD owner changed");
            check(s.hud.size()<3000,"Canopy HUD journal bound exceeded");
            var row=s.row();row.addProperty("after",after);row.addProperty("active",enabled);row.addProperty("instrumentActive",InstrumentEquipment.active(s.mc.player));row.addProperty("lastLevelMatches",level==s.mc.level);row.addProperty("lastY",Double.toString(lastY));row.addProperty("groundY",Double.toString(ground));row.addProperty("descent",descent);row.addProperty("nextSample",next);
            s.hud.add(row);if(after)s.lastHud=row;
        }catch(Throwable t){s.error(t);}
    }
    public static void queried(ClientLevel level,ClipContext context,BlockHitResult hit,long elapsed,int before,int after){
        var s=active;if(s==null || s.mc.player==null)return;
        try{
            s.owner();check(level==s.mc.level && s.queries.size()<600,"Foreign or excessive canopy HUD query");var row=s.row();row.addProperty("fromY",context.getFrom().y);row.addProperty("toY",context.getTo().y);row.addProperty("hitType",hit.getType().name());row.addProperty("hitY",hit.getLocation().y);row.addProperty("elapsedNanos",elapsed);row.addProperty("chunksBefore",before);row.addProperty("chunksAfter",after);row.addProperty("minY",level.getMinBuildHeight());row.addProperty("maxY",level.getMaxBuildHeight());
            for(String name:List.of("block","fluid")){var field=ClipContext.class.getDeclaredField(name);field.setAccessible(true);row.addProperty(name,field.get(context).toString());}s.queries.add(row);
        }catch(Throwable t){s.error(t);}
    }
    public static void draw(boolean after,boolean enabled){
        var s=active;if(s==null || s.mc.player==null)return;
        try{
            s.owner();if(!after){s.currentDraw=s.row();s.currentDraw.addProperty("active",enabled);s.currentDraw.addProperty("hidden",s.mc.options.hideGui);s.currentDraw.add("lines",new JsonArray());if(s.lastHud!=null)s.currentDraw.add("hud",s.lastHud.deepCopy());}
            else if(s.currentDraw!=null){check(s.draws.size()<6000,"Canopy HUD render bound exceeded");s.draws.add(s.currentDraw);s.currentDraw=null;}
        }catch(Throwable t){s.error(t);}
    }
    public static void line(Component text){
        var s=active;if(s==null || s.currentDraw==null)return;
        try{
            check(text.getContents() instanceof TranslatableContents,"Native HUD text lost translation identity");var t=(TranslatableContents)text.getContents();var row=new JsonObject();row.addProperty("key",t.getKey());var args=new JsonArray();
            for(Object arg:t.getArgs()){if(arg instanceof Component c && c.getContents() instanceof TranslatableContents ct)args.add(ct.getKey());else args.add(arg.toString());}row.add("arguments",args);s.currentDraw.getAsJsonArray("lines").add(row);
        }catch(Throwable t){s.error(t);}
    }
    boolean tick(JsonObject state,int ticks)throws Exception{
        now=ticks;currentServer=state;check(!report.has("canopyInstrumentError"),"Instrument observer failed: "+report.get("canopyInstrumentError"));
        check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_FOCUSED)==GLFW.GLFW_TRUE,"Instrument canopy lost its owned window");
        if(stage.equals("finishing")){var end=CanopyTrackingViewerFiles.json(root.resolve("wingsuit-server-trace.json"));if(end.has("passed") && end.get("passed").getAsBoolean()){report.addProperty("passed",true);active=null;return true;}return false;}
        if(mc.screen!=null || mc.getOverlay()!=null || pending)return false;
        String phase=state.get("phase").getAsString();
        if(stage.equals("joining") && phase.equals("joined")){
            check(Boolean.getBoolean("skyweave_compat.probe.instruments") && !mc.options.hideGui && !mc.gui.getDebugOverlay().showDebugScreen(),"Invalid native instrument baseline");
            check(com.diggydwarff.parachutist.client.InstrumentConfig.SHOW_HUD.get() && com.diggydwarff.parachutist.client.InstrumentConfig.SHOW_WORLD_Y.get() && com.diggydwarff.parachutist.client.InstrumentConfig.SHOW_CANOPY.get(),"Actual native instrument config differs");
            check(Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow().getKey().getValue()==GLFW.GLFW_KEY_H,"Native deployment key differs");mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);request("begin");stage="ready";
        }else if(state.get("sequence").getAsInt()==sequence){
            if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05 && state.get("fallDistance").getAsFloat()>.05 && !state.get("nativeInvalidEnvironment").getAsBoolean() && state.get("phaseTicks").getAsInt()>=6 && WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString()) && sourceReady()) {toggle();stage="opening";openingAt=ticks;}
            else if(stage.equals("opening") && phase.equals("opened") && ParachuteState.fullyOpen(mc.player)){
                expected=ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),state.get("canopy")).getOrThrow();check(ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Instrument canopy source differs");warmup=mc.player.tickCount;mc.options.hideGui=name().endsWith("-hidden");stage="measuring";
            }else if(stage.equals("measuring") && mc.player.tickCount>=warmup+40){
                check(ParachuteState.fullyOpen(mc.player) && ItemStack.matches(expected,ParachuteState.equipped(mc.player)) && !WingsuitState.flying(mc.player),"Instrument descent lost its one native canopy");verify();capture();stage="capture";
            }else if(stage.equals("capture") && captured){mc.options.hideGui=false;toggle();stage="closing";}
            else if(stage.equals("closing") && phase.equals("case-complete") && !ParachuteState.deployed(mc.player)){
                index++;captured=false;if(index==CASES.size()){request("finish");stage="finishing";}else{request("begin");stage="ready";}
            }
        }
        if(stage.equals("opening"))check(now-openingAt<80,"Native canopy did not open after admitted input; inspect recorded client/server eligibility");
        return false;
    }
    private void verify(){
        boolean equipped=!name().endsWith("-none"),visible=equipped&&!name().endsWith("-hidden");var hs=selected(hud,true);var qs=selected(queries,false);var ds=selected(draws,false);
        check(hs.size()>=24 && ds.size()>=16,"Insufficient actual descent HUD ticks/frames");double firstY=hs.getFirst().get("y").getAsDouble(),lastY=hs.getLast().get("y").getAsDouble();check(firstY-lastY>.2,"Instrument control did not actually descend");
        for(var r:hs){check(r.get("active").getAsBoolean()==equipped && r.get("instrumentActive").getAsBoolean()==equipped,"Native instrument source eligibility differs");check(r.get("canopy").getAsBoolean() && !r.get("wing").getAsBoolean(),"HUD observed another flight mode");double ground=Double.parseDouble(r.get("groundY").getAsString());check(equipped?Math.abs(ground-101)<1e-6:Double.isNaN(ground),"Original collision ray returned unexpected floor");if(equipped)check(r.get("lastLevelMatches").getAsBoolean() && Double.parseDouble(r.get("lastY").getAsString())==r.get("y").getAsDouble() && r.get("descent").getAsDouble()>0,"Native descent/world frame differs");}
        check(equipped?qs.size()>=4:qs.isEmpty(),"Native instrument query admission differs");long max=0;
        for(int i=0;i<qs.size();i++){var r=qs.get(i);check(r.get("block").getAsString().equals("COLLIDER") && r.get("fluid").getAsString().equals("ANY") && r.get("hitType").getAsString().equals("BLOCK") && Math.abs(r.get("hitY").getAsDouble()-101)<1e-6,"Native canopy query mode/result differs");check(r.get("toY").getAsDouble()==r.get("minY").getAsInt() && Math.abs(r.get("fromY").getAsDouble()-Math.min(r.get("y").getAsDouble()+.01,r.get("maxY").getAsInt()+.01))<1e-8,"Native ray endpoint frame differs");check(r.get("chunksBefore").equals(r.get("chunksAfter")),"Native query changed delivered chunk count");if(i>0)check(r.get("actorTick").getAsInt()-qs.get(i-1).get("actorTick").getAsInt()==5,"Native canopy query cadence differs");max=Math.max(max,r.get("elapsedNanos").getAsLong());}
        for(var r:ds){var lines=r.getAsJsonArray("lines");check(lines.size()==(visible?4:0),"Native descent HUD visibility differs");if(visible){var h=r.getAsJsonObject("hud");argument(lines,0,"hud.parachutist.height",String.format(Locale.ROOT,"%.1f m",r.get("y").getAsDouble()-Double.parseDouble(h.get("groundY").getAsString())));argument(lines,1,"hud.parachutist.descent",String.format(Locale.ROOT,"%.1f m/s",h.get("descent").getAsDouble()));argument(lines,2,"hud.parachutist.world_y",String.format(Locale.ROOT,"%.1f",r.get("y").getAsDouble()));argument(lines,3,"hud.parachutist.canopy","hud.parachutist.open");}}
        var result=new JsonObject();result.addProperty("case",name());result.addProperty("hudTicks",hs.size());result.addProperty("queries",qs.size());result.addProperty("draws",ds.size());result.addProperty("descentDistance",firstY-lastY);result.addProperty("visible",visible);result.addProperty("maxObservedClipNanos",max);result.addProperty("passed",true);cases.add(result);
    }
    private List<JsonObject> selected(JsonArray values,boolean after){var out=new ArrayList<JsonObject>();for(var v:values){var r=v.getAsJsonObject();if(r.get("case").getAsString().equals(name()) && r.get("actorTick").getAsInt()>=warmup+8 && (!after || r.get("after").getAsBoolean()))out.add(r);}return out;}
    private boolean sourceReady(){if(name().endsWith("-none"))return !InstrumentEquipment.active(mc.player);ItemStack s=name().endsWith("-head")?CuriosCompat.goggles(mc.player):name().endsWith("-helmet")?mc.player.getItemBySlot(EquipmentSlot.HEAD):name().endsWith("-off")?mc.player.getOffhandItem():mc.player.getMainHandItem();return BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(name().endsWith("-head")||name().endsWith("-helmet")?"parachutist:parachutist_goggles":"parachutist:handheld_altimeter");}
    private JsonObject row(){var r=new JsonObject();r.addProperty("case",name());r.addProperty("stage",stage);r.addProperty("actorTick",mc.player.tickCount);r.addProperty("uuid",mc.player.getUUID().toString());r.addProperty("y",mc.player.getY());r.addProperty("x",mc.player.getX());r.addProperty("z",mc.player.getZ());r.addProperty("canopy",ParachuteState.fullyOpen(mc.player));r.addProperty("wing",WingsuitState.flying(mc.player));return r;}
    private String name(){return CASES.get(Math.min(index,CASES.size()-1));}
    private void capture(){pending=true;String file="canopy-instrument-"+name()+".png";Screenshot.grab(root.toFile(),file,mc.getMainRenderTarget(),m->mc.execute(()->{if(!Files.isRegularFile(root.resolve("screenshots").resolve(file)))error(new AssertionError("Native instrument capture missing"));captured=true;pending=false;}));}
    private void toggle(){check(mc.isWindowActive() && mc.screen==null,"Instrument H has no live owner");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_PRESS,0);mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_RELEASE,0);var r=new JsonObject();r.addProperty("tick",now);r.addProperty("case",name());r.addProperty("source","KeyboardHandler.keyPress/H");r.addProperty("actorTick",mc.player.tickCount);r.addProperty("y",mc.player.getY());r.addProperty("fallDistance",mc.player.fallDistance);r.add("observedServer",currentServer.deepCopy());inputs.add(r);}
    private void request(String operation)throws Exception{var r=new JsonObject();r.addProperty("sequence",++sequence);r.add("nonce",marker.get("nonce"));r.addProperty("case",name());r.addProperty("operation",operation);CanopyTrackingViewerFiles.publish(root.resolve("canopy-command.json"),r);}
    private void owner(){check(mc.isSameThread() && mc.level!=null && mc.player!=null,"Instrument callback lost native client owner");}
    private void error(Throwable failure){report.addProperty("canopyInstrumentError",failure.toString());}
    private static void argument(JsonArray lines,int n,String key,String value){var r=lines.get(n).getAsJsonObject();check(r.get("key").getAsString().equals(key) && r.getAsJsonArray("arguments").get(0).getAsString().equals(value),"Native instrument text differs: "+r+" expected "+key+"="+value);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
