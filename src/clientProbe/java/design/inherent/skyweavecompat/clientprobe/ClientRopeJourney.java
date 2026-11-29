/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.*;
import dev.simulated_team.simulated.content.blocks.rope.strand.client.ClientLevelRopeManager;
import dev.simulated_team.simulated.content.blocks.rope.strand.client.ZiplineClientManager;
import dev.simulated_team.simulated.content.entities.launched_plunger.LaunchedPlungerEntity;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;

/** Original hover/input rider; reads native controller/strand identity without assigning them. */
final class ClientRopeJourney {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonArray samples=new JsonArray(),inputs=new JsonArray();
    private final boolean plunger,restart,preKeys;
    private final String landing, canopy;
    private boolean canopyReopenPressed,canopyClosePressed;
    private int canopyCloseWait,canopyExitHeld;
    private boolean canopyExited;
    private final boolean zipline;
    private final boolean ziplineTravel;
    private final JsonArray camera=new JsonArray();
    private final JsonArray captures=new JsonArray();
    private final java.lang.reflect.Field rope, otherPlunger;
    private final java.lang.reflect.Method mouse, hoverPair, nativeAnchor;
    private final net.neoforged.neoforge.common.ModConfigSpec.DoubleValue nativeLeash;
    private boolean started,jumped,pressed,dismounted,finished,restartPressed,turnedDown,ziplineAimed;
    private boolean travelStarted,travelReleased,travelView;
    private net.minecraft.world.phys.Vec3 travelStart,travelDirection;
    private int travelHeld,renderFrames,savedCaptures;
    private String requestedCapture;
    private int sequence,ticks,mouseHeld,jumpHeld,shiftHeld,rideTicks;
    private String spacePurpose="Space/wing-start";
    private record PendingKey(int key,int action,String purpose) {}
    private final java.util.List<PendingKey> pendingKeys=new java.util.ArrayList<>();

    ClientRopeJourney(Path root,JsonObject report)throws Exception{
        this.root=root;
        var marker=JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
        canopy=marker.has("ropeCanopy")?marker.get("ropeCanopy").getAsString():"";
        plunger=marker.has("ropePlunger") && marker.get("ropePlunger").getAsBoolean();
        restart=marker.has("ropeRestart") && marker.get("ropeRestart").getAsBoolean();
        landing=marker.has("ropeLanding")?marker.get("ropeLanding").getAsString():"";
        zipline=marker.has("ropeZipline") && marker.get("ropeZipline").getAsBoolean();
        ziplineTravel=marker.has("ropeZiplineTravel") && marker.get("ropeZiplineTravel").getAsBoolean();
        if(zipline && !canopy.isEmpty()) {
            nativeAnchor=Class.forName("dev.matejhozlar.climbableropes.client.ride.ClimbPhysics").getMethod("anchor",net.minecraft.world.entity.player.Player.class);
            nativeLeash=(net.neoforged.neoforge.common.ModConfigSpec.DoubleValue)Class.forName("dev.matejhozlar.climbableropes.ClimbableRopesConfig").getField("MAX_LEASH_DISTANCE").get(null);
        } else {nativeAnchor=null;nativeLeash=null;}
        preKeys=restart && marker.has("ropeKeyPhase") && marker.get("ropeKeyPhase").getAsString().equals("pre");
        var type=Class.forName("dev.matejhozlar.climbableropes.client.ride."+(zipline?"PlungerZiplineController":plunger?"PlungerClimbController":"StrandClimbController"));rope=type.getDeclaredField(zipline?"plungerA":plunger?"forwardPlunger":"climbingRope");rope.setAccessible(true);
        if(plunger){otherPlunger=type.getDeclaredField(zipline?"plungerB":"backwardPlunger");otherPlunger.setAccessible(true);var h=Class.forName("dev.matejhozlar.climbableropes.client.ride.PlungerRope");hoverPair=h.getDeclaredMethod("findHoveredPair",Minecraft.class,net.minecraft.client.player.LocalPlayer.class);hoverPair.setAccessible(true);}
        else{otherPlunger=null;hoverPair=null;}
        mouse=MouseHandler.class.getDeclaredMethod("onPress",long.class,int.class,int.class,int.class);mouse.setAccessible(true);
        report.add("ropeSamples",samples);report.add("ropeInputs",inputs);report.addProperty("ropeKeyDelivery",preKeys?"client-tick-pre":"client-tick-post");report.addProperty("ropeScope","Original native Space flight start, hover/Use attach, "+(landing.equals("stowed")?"Jump detach without wing restart":restart?"Jump detach and deliberate post-detach wing start":"Shift dismount")+"; actual "+(plunger?"plunger pair":"strand")+" controller/source identity. No hardware or direct controller/flight/rope state writes.");
        report.add("ropeCamera",camera);
        report.addProperty("ropeNativeController",type.getName());
        report.add("ropeCaptures",captures);
        if(ziplineTravel)net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderLevelStageEvent event)->{
            if(event.getStage()!=net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
            renderFrames++;
            if(requestedCapture==null)return;
            String name=requestedCapture;requestedCapture=null;
            check(mc.player!=null && mc.level!=null && mc.screen==null,"Zipline capture lost its native world");
            check(!Files.exists(root.resolve("screenshots").resolve(name)),"Preserve original zipline image");
            var row=new JsonObject();row.addProperty("file",name);row.addProperty("renderFrame",renderFrames);row.addProperty("actorTick",mc.player.tickCount);row.addProperty("x",mc.player.getX());row.addProperty("y",mc.player.getY());row.addProperty("z",mc.player.getZ());row.addProperty("yaw",mc.player.getYRot());row.addProperty("pitch",mc.player.getXRot());row.addProperty("camera",mc.options.getCameraType().name());row.addProperty("nativeControllerActive",ropeValue()!=null);captures.add(row);
            net.minecraft.client.Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),message->mc.execute(()->{
                check(Files.isRegularFile(root.resolve("screenshots").resolve(name)),"Native zipline capture was not written");savedCaptures++;
            }));
        });
    }
    void beforeTick() {
        if(pendingKeys.isEmpty())return;
        var ready=java.util.List.copyOf(pendingKeys);pendingKeys.clear();
        for(var key:ready)dispatchKey(key,"client-tick-pre");
    }
    boolean tick()throws Exception{
        check(++ticks<700,"Native rope client deadline exceeded");
        if(canopyExitHeld>0 && --canopyExitHeld==0)key(GLFW.GLFW_KEY_D,GLFW.GLFW_RELEASE);
        if(jumpHeld>0 && --jumpHeld==0)key(canopy.isEmpty()?GLFW.GLFW_KEY_SPACE:GLFW.GLFW_KEY_H,GLFW.GLFW_RELEASE);
        if(mouseHeld>0 && --mouseHeld==0)mouse(GLFW.GLFW_RELEASE);
        if(shiftHeld>0 && --shiftHeld==0)key(GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_RELEASE);
        if(travelHeld>0 && --travelHeld==0){key(GLFW.GLFW_KEY_W,GLFW.GLFW_RELEASE);travelReleased=true;mc.player.turn(net.minecraft.util.Mth.wrapDegrees(-mc.player.getYRot())/.15,0);}
        var path=root.resolve("rope-state.json");if(!Files.isRegularFile(path))return false;
        var state=JsonParser.parseString(Files.readString(path)).getAsJsonObject();check(!state.has("error"),"Rope server failed: "+state);
        String phase=state.get("phase").getAsString();
        check(!phase.equals("detached") || dismounted,"Native rope ride ended before the requested dismount");
        if(phase.equals("ready") && !started){started=true;send("start");return false;}
        if(!started)return false;
        UUID expected=UUID.fromString(state.get("ropeUuid").getAsString());
        UUID expectedOther=plunger?UUID.fromString(state.get("otherPlungerUuid").getAsString()):null;
        var value=rope.get(null);UUID actual=plunger?(value==null?null:((LaunchedPlungerEntity)value).getUUID()):(UUID)value;
        var manager=ClientLevelRopeManager.getOrCreate(mc.level);var strand=manager.getStrand(expected);
        boolean riding=plunger?pairMatches((LaunchedPlungerEntity)value,(LaunchedPlungerEntity)otherPlunger.get(null),expected,expectedOther):expected.equals(actual) && strand!=null && expected.equals(strand.getUuid());
        boolean hovered=plunger?hoveredPair(expected,expectedOther):expected.equals(ZiplineClientManager.hoveringRope);
        if(riding)rideTicks++;
        var row=new JsonObject();row.addProperty("actorTick",mc.player.tickCount);row.addProperty("phase",phase);row.addProperty("expectedRope",expected.toString());row.addProperty("actualRope",actual==null?"":actual.toString());row.addProperty("strandPresent",strand!=null);row.addProperty("hoverRope",ZiplineClientManager.hoveringRope==null?"":ZiplineClientManager.hoveringRope.toString());row.addProperty("riding",riding);row.addProperty("rideTicks",rideTicks);row.addProperty("wingFlying",WingsuitState.flying(mc.player));row.addProperty("canopyOpen",ParachuteState.deployed(mc.player));row.addProperty("fallFlying",mc.player.isFallFlying());row.addProperty("onClimbable",mc.player.onClimbable());row.addProperty("onGround",mc.player.onGround());row.addProperty("suitDamage",WingsuitState.equipped(mc.player).getDamageValue());row.addProperty("x",mc.player.getX());row.addProperty("y",mc.player.getY());row.addProperty("z",mc.player.getZ());check(samples.size()<1000,"Rope sample bound exceeded");samples.add(row);
        if(phase.equals("flight") && !jumped && state.get("nativeStartReady").getAsBoolean() && (canopy.isEmpty()?WingsuitState.canFly(mc.player):mc.player.fallDistance>.05f)){
            check(mc.player.getY()>110 && !mc.player.onGround(),"Native wing start precondition differs");jumped=true;key(canopy.isEmpty()?GLFW.GLFW_KEY_SPACE:GLFW.GLFW_KEY_H,GLFW.GLFW_PRESS);jumpHeld=3;
        }
        if(plunger){row.addProperty("plungerControllerPairMatches",riding);row.addProperty("nativePlungerHoverPair",hovered);}
        if(zipline && !canopy.isEmpty()) {
            var a=loadedPlunger(expected);var b=loadedPlunger(expectedOther);
            if(a!=null && b!=null) {
                var anchor=(net.minecraft.world.phys.Vec3)nativeAnchor.invoke(null,mc.player);
                var start=a.getAttachmentPos();var direction=b.getAttachmentPos().subtract(start);
                var closest=start.add(direction.scale(net.minecraft.util.Mth.clamp(anchor.subtract(start).dot(direction)/direction.lengthSqr(),0,1)));
                row.addProperty("nativeAnchorDistance",anchor.distanceTo(closest));
                row.addProperty("nativeMaxLeashDistance",nativeLeash.get());
            }
        }
        if(ziplineTravel && riding) {
            if(travelStart==null) {
                travelStart=mc.player.position();
                var a=loadedPlunger(expected);var b=loadedPlunger(expectedOther);
                check(a!=null && b!=null,"Native travel source not loaded");
                var direction=b.getAttachmentPos().subtract(a.getAttachmentPos());
                check(direction.length()>30 && direction.x>0,"Native horizontal zipline frame differs");
                travelDirection=direction.normalize();
            }
            double along=mc.player.position().subtract(travelStart).dot(travelDirection);
            row.addProperty("nativeAlongRopeDistance",along);
            if(rideTicks>=5 && !travelView) {
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                mc.player.turn(net.minecraft.util.Mth.wrapDegrees(-mc.player.getYRot())/.15,(15.-mc.player.getXRot())/.15);
                travelView=true;requestedCapture="zipline-attached-before-travel.png";
            }
            if(rideTicks>=12 && !travelStarted){travelStarted=true;mc.player.turn(net.minecraft.util.Mth.wrapDegrees(-90.-mc.player.getYRot())/.15,0);key(GLFW.GLFW_KEY_W,GLFW.GLFW_PRESS);travelHeld=35;}
            if(rideTicks==55){check(travelReleased && along>=3,"Native zipline W input did not travel at least three blocks along the horizontal source");requestedCapture="zipline-after-native-travel.png";}
        }
        if(zipline && jumped && jumpHeld==0 && movementActive() && !pressed && !ziplineAimed) {
            var a=loadedPlunger(expected);var b=loadedPlunger(expectedOther);
            check(a!=null && b!=null,"Zipline aim source not loaded");
            var target=a.getAttachmentPos().lerp(b.getAttachmentPos(),.5);
            var eye=mc.player.getEyePosition();var delta=target.subtract(eye);
            double yaw=Math.toDegrees(Math.atan2(-delta.x,delta.z));
            double pitch=-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.x*delta.x+delta.z*delta.z)));
            var look=new JsonObject();look.addProperty("operation","original-client-Entity.turn/zipline-aim");look.addProperty("actorTick",mc.player.tickCount);look.addProperty("eyeX",eye.x);look.addProperty("eyeY",eye.y);look.addProperty("eyeZ",eye.z);look.addProperty("targetX",target.x);look.addProperty("targetY",target.y);look.addProperty("targetZ",target.z);look.addProperty("pitchBefore",mc.player.getXRot());
            mc.player.turn(net.minecraft.util.Mth.wrapDegrees(yaw-mc.player.getYRot())/.15,(pitch-mc.player.getXRot())/.15);
            look.addProperty("pitchAfter",mc.player.getXRot());
            hovered=hoveredPair(expected,expectedOther);look.addProperty("nativeHoverAfterTurn",hovered);
            camera.add(look);ziplineAimed=true;
            Files.writeString(root.resolve("zipline-hover-aim.json"),new GsonBuilder().setPrettyPrinting().create().toJson(look));
            check(hovered,"Original native hover refused the aimed zipline pair");
        }
        if(!pressed && jumped && jumpHeld==0 && !mc.options.keyJump.isDown() && movementActive() && (plunger || strand!=null) && hovered){
            check(zipline?com.simibubi.create.AllTags.AllItemTags.CHAIN_RIDEABLE.matches(mc.player.getMainHandItem()):mc.player.getMainHandItem().isEmpty(),"Native held-item rope admission differs");pressed=true;mouse(GLFW.GLFW_PRESS);mouseHeld=3;
        }
        if(riding && rideTicks>=65 && state.get("rideTicks").getAsInt()>=65 && !dismounted){
            if(ziplineTravel && (savedCaptures!=2 || requestedCapture!=null))return false;
            if(ziplineTravel)check(travelStarted && travelReleased && mc.player.position().subtract(travelStart).dot(travelDirection)>=3,"Native along-rope travel incomplete");
            dismounted=true;
            if(restart){spacePurpose="Space/native-rope-jump";key(GLFW.GLFW_KEY_SPACE,GLFW.GLFW_PRESS);jumpHeld=3;}
            else{key(GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_PRESS);shiftHeld=3;}
        }
        if(dismounted && actual==null && state.get("packetStops").getAsInt()==1 && mouseHeld==0 && shiftHeld==0 && jumpHeld==0 && !mc.options.keyJump.isDown() && !finished){
            if(!canopy.isEmpty()) {
                if(!canopyExited) {canopyExited=true;key(GLFW.GLFW_KEY_D,GLFW.GLFW_PRESS);canopyExitHeld=14;}
                if(!canopyReopenPressed && canopyExitHeld==0 && state.get("detachedTicks").getAsInt()>=20
                        && state.get("airborneFalling").getAsBoolean() && !mc.player.onGround() && mc.player.fallDistance>.05f) {
                    check(!ParachuteState.deployed(mc.player) && !state.get("canopyOpen").getAsBoolean(),"Canopy automatically reopened after rope");
                    canopyReopenPressed=true;key(GLFW.GLFW_KEY_H,GLFW.GLFW_PRESS);jumpHeld=3;
                } else if(canopyReopenPressed && !canopyClosePressed && jumpHeld==0 && state.get("reopened").getAsBoolean() && ParachuteState.deployed(mc.player) && ++canopyCloseWait>=10) {
                    canopyClosePressed=true;key(GLFW.GLFW_KEY_H,GLFW.GLFW_PRESS);jumpHeld=3;
                } else if(canopyClosePressed && jumpHeld==0 && !state.get("canopyOpen").getAsBoolean() && !ParachuteState.deployed(mc.player)) {finished=true;send("finish");}
            } else if(!restart){finished=true;send("finish");}
            else {
                boolean serverFlying=state.get("serverWingFlying").getAsBoolean();
                row.addProperty("serverWingFlying",serverFlying);row.addProperty("detachedTicks",state.get("detachedTicks").getAsInt());
                if(landing.isEmpty())check(!mc.player.onGround(),"Landed before the native post-detach wing restart completed");
                if(!landing.equals("stowed") && !restartPressed && !WingsuitState.flying(mc.player) && !serverFlying && state.get("nativeStartReady").getAsBoolean()){
                    restartPressed=true;spacePurpose="Space/post-detach-wing-start";key(GLFW.GLFW_KEY_SPACE,GLFW.GLFW_PRESS);jumpHeld=3;
                }
                if(landing.isEmpty()) {
                    if(jumpHeld==0 && serverFlying && WingsuitState.flying(mc.player) && state.get("detachedFlightTicks").getAsInt()>=12){finished=true;send("finish");}
                } else {
                    if(!turnedDown && !mc.player.onGround() && (landing.equals("stowed")?!serverFlying && !WingsuitState.flying(mc.player):serverFlying && WingsuitState.flying(mc.player) && state.get("detachedFlightTicks").getAsInt()>=12)){
                        var look=new JsonObject();look.addProperty("operation","original-client-Entity.turn");look.addProperty("actorTick",mc.player.tickCount);look.addProperty("pitchBefore",mc.player.getXRot());
                        mc.player.turn(0,(90.-mc.player.getXRot())/.15);turnedDown=true;look.addProperty("pitchAfter",mc.player.getXRot());camera.add(look);
                    }
                    if(phase.equals("landed") && mc.player.onGround() && Math.abs(mc.player.getHealth()-state.get("serverHealth").getAsFloat())<.001){
                        check(turnedDown,"Landing completed before the selected camera control");row.addProperty("landedClientHealth",mc.player.getHealth());finished=true;send("finish");
                    }
                }
            }
        }
        if(phase.equals("complete")){
            var server=JsonParser.parseString(Files.readString(root.resolve("rope-server-trace.json"))).getAsJsonObject();check(server.get("passed").getAsBoolean() && started && jumped && pressed && dismounted && finished && rideTicks>=65,"Incomplete original native rope journey");return true;
        }
        return false;
    }
    private boolean movementActive(){return canopy.isEmpty()?WingsuitState.flying(mc.player):ParachuteState.deployed(mc.player);}
    private void key(int key,int action){
        var request=new PendingKey(key,action,key==GLFW.GLFW_KEY_D?"D/native-rope-endpoint-exit":key==GLFW.GLFW_KEY_H?"H/canopy-toggle":key==GLFW.GLFW_KEY_SPACE?spacePurpose:key==GLFW.GLFW_KEY_W?"W/native-zipline-travel":"Shift/native-dismount");
        if(preKeys){check(pendingKeys.size()<4,"Native pending-key bound exceeded");pendingKeys.add(request);}
        else dispatchKey(request,"client-tick-post");
    }
    private void dispatchKey(PendingKey key,String phase){check(mc.player!=null && mc.screen==null && mc.getOverlay()==null && mc.isWindowActive(),"Native rope keyboard input lost active game");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),key.key(),0,key.action(),0);input(key.purpose(),key.action(),phase);}
    private Object ropeValue(){try{return rope.get(null);}catch(IllegalAccessException e){throw new IllegalStateException(e);}}
    private void mouse(int action)throws Exception{check(mc.screen==null && mc.isWindowActive() && mc.mouseHandler.isMouseGrabbed(),"Native rope Use lost active captured game");mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,action,0);input("MouseHandler.onPress/rope-Use",action);}
    private void input(String kind,int action){input(kind,action,"client-tick-post");}
    private void input(String kind,int action,String phase){var row=new JsonObject();row.addProperty("source",kind);row.addProperty("action",action);row.addProperty("actorTick",mc.player.tickCount);row.addProperty("deliveryPhase",phase);inputs.add(row);}
    private void send(String operation)throws Exception{var row=new JsonObject();row.addProperty("operation",operation);row.addProperty("sequence",++sequence);var p=root.resolve("rope-command.json");Files.writeString(root.resolve("rope-command.json.tmp"),row.toString());Files.move(root.resolve("rope-command.json.tmp"),p,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
    private boolean hoveredPair(UUID first,UUID second)throws Exception{
        var pair=hoverPair.invoke(null,mc,mc.player);if(pair==null)return false;
        var a=pair.getClass().getDeclaredMethod("a");var b=pair.getClass().getDeclaredMethod("b");a.setAccessible(true);b.setAccessible(true);
        return pairMatches((LaunchedPlungerEntity)a.invoke(pair),(LaunchedPlungerEntity)b.invoke(pair),first,second);
    }
    private LaunchedPlungerEntity loadedPlunger(UUID id) {
        int inspected=0;
        for(var entity:mc.level.entitiesForRendering()) {
            check(++inspected<512,"Zipline fixture entity bound exceeded");
            if(entity instanceof LaunchedPlungerEntity plunger && id.equals(plunger.getUUID()))return plunger;
        }
        return null;
    }
    private static boolean pairMatches(LaunchedPlungerEntity a,LaunchedPlungerEntity b,UUID first,UUID second){
        return a!=null && b!=null && a!=b && a.isPlunged() && b.isPlunged() && a.getOther()==b && b.getOther()==a
                && (first.equals(a.getUUID()) && second.equals(b.getUUID()) || first.equals(b.getUUID()) && second.equals(a.getUUID()));
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
