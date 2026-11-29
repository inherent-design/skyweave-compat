/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.player.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Passive real TCP observer. Never creates a player, injects input, or assigns a target pose. */
final class ClientWingsuitTrackingViewer {
    private static ClientWingsuitTrackingViewer active;
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root,primary;
    private final JsonObject report,marker;
    private final WingsuitPresentationLayers layers;
    private final JsonArray draws=new JsonArray();
    private UUID subject;
    private JsonObject current;
    private Matrix4f entry;
    private int parts,quads,vertices,stowed,flying,stableTicks,activeTicks,waitingTicks;
    private final JsonArray settling=new JsonArray();
    private Vec3 previous;
    private boolean connected,captureRequested,capturePending,captured;

    ClientWingsuitTrackingViewer(Path root,JsonObject report,JsonObject marker)throws Exception {
        this.root=root;this.report=report;this.marker=marker;primary=Path.of(marker.get("trackingPeerRoot").getAsString()).toRealPath();
        var peer=JsonParser.parseString(Files.readString(primary.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
        check(peer.get("trackingRole").getAsString().equals("primary") && peer.get("trackingNonce").equals(marker.get("trackingNonce"))
                && Path.of(peer.get("trackingPeerRoot").getAsString()).toRealPath().equals(root.toRealPath())
                && peer.get("tcpPort").equals(marker.get("tcpPort")) && peer.get("productSha256").equals(marker.get("productSha256")),"Unmatched native tracking peer");
        layers=new WingsuitPresentationLayers(root,report,this::target);active=this;
        report.add("nativeTrackedWingDraws",draws);report.add("nativeTrackedSettling",settling);report.addProperty("trackingScope","Actual loopback native client/RemotePlayer from server tracking. Passive spectator/no injected controls; generated checker cape input, native model/equipment/geometry. No synthetic player spawn, shader or remote hardware-input claim.");
        report.addProperty("equipmentLayerScope","Actual TCP-tracked subject armor/backpack/generated-cape consumers and original reload, independent spectator view");
    }
    private AbstractClientPlayer target(){return subject==null || mc.level==null?null:(AbstractClientPlayer)mc.level.getPlayerByUUID(subject);}
    boolean tick()throws Exception {
        check(mc.isSameThread() && !mc.isPaused() && mc.screen==null,"Passive viewer lost its live world");
        check(!report.has("wingsuitPresentationError"),"Tracked native renderer failed: "+report.get("wingsuitPresentationError"));
        for(var key:List.of(mc.options.keyAttack,mc.options.keyUse,mc.options.keyJump,mc.options.keyUp,mc.options.keyDown,mc.options.keyLeft,mc.options.keyRight,mc.options.keyShift))check(!key.isDown(),"Passive viewer received gameplay input");
        if(!mc.player.isSpectator())return false;
        if(!connected){
            var connection=mc.getConnection().getConnection();check(!connection.isMemoryConnection() && connection.getRemoteAddress() instanceof InetSocketAddress address && address.getAddress().isLoopbackAddress() && address.getPort()==marker.get("tcpPort").getAsInt(),"Viewer is not on the declared native loopback transport");
            mc.options.setCameraType(CameraType.FIRST_PERSON);connected=true;
            var value=descriptor();value.addProperty("viewerUuid",mc.player.getUUID().toString());
            publish("tracking-viewer-connected.json",value);report.addProperty("nativeTCPViewerConnected",true);
        }
        Path statePath=primary.resolve("wingsuit-server-state.json");if(!Files.isRegularFile(statePath))return false;
        var state=JsonParser.parseString(Files.readString(statePath)).getAsJsonObject();check(!state.has("error"),"Tracking server failed: "+state);
        if(!state.has("trackingSubjectUuid")){check(++waitingTicks<4000,"Native tracking subject did not arrive within the bounded startup wait");report.addProperty("nativeTrackingWaitingTicks",waitingTicks);return false;}
        var id=UUID.fromString(state.get("trackingSubjectUuid").getAsString());check(subject==null || subject.equals(id),"Tracking subject changed identity");subject=id;
        var actor=target();check(++activeTicks<2000,"Active tracked flight/reload exceeded the original journey tick bound");report.addProperty("nativeTrackingActiveTicks",activeTicks);if(actor==null)return false;
        check(actor instanceof RemotePlayer && actor!=mc.player && actor.getId()==state.get("trackingSubjectEntityId").getAsInt()
                && mc.getConnection().getPlayerInfo(id)!=null,"Subject is not the native tracked player/info identity");
        report.addProperty("nativeTrackedSubjectUuid",id.toString());report.addProperty("nativeTrackedEntityId",actor.getId());report.addProperty("nativeTrackedClass",actor.getClass().getName());
        layers.tick();
        if(!state.get("phase").getAsString().equals("complete")){stableTicks=0;previous=actor.position();return false;}
        check(state.get("completedCases").getAsInt()==7,"Tracked primary did not complete original seven cases");
        boolean stable=state.get("trackingSubjectOnGround").getAsBoolean() && actor.onGround() && !actor.isFallFlying()
                && previous!=null && previous.distanceToSqr(actor.position())<1e-10;
        stableTicks=stable?stableTicks+1:0;previous=actor.position();
        if(settling.size()<400 && (activeTicks%5==0 || stableTicks==20)){var observation=new JsonObject();observation.addProperty("actorTick",actor.tickCount);observation.addProperty("serverGround",state.get("trackingSubjectOnGround").getAsBoolean());observation.addProperty("remoteGround",actor.onGround());observation.addProperty("remoteFlying",actor.isFallFlying());observation.addProperty("stableTicks",stableTicks);observation.addProperty("x",actor.getX());observation.addProperty("y",actor.getY());observation.addProperty("z",actor.getZ());observation.addProperty("cameraYaw",mc.player.getYRot());observation.addProperty("cameraPitch",mc.player.getXRot());settling.add(observation);}
        if(stableTicks<20)return false;
        check(mc.getCameraEntity()==mc.player && Math.abs(mc.player.getYRot())<1e-5 && Math.abs(mc.player.getXRot()-15)<1e-5,"Settled spectator camera differs from native fixture positioning");
        if(!captureRequested){captureRequested=true;capturePending=true;Screenshot.grab(root.toFile(),"wingsuit-tracked-settled.png",mc.getMainRenderTarget(),message->mc.execute(()->{captured=Files.isRegularFile(root.resolve("screenshots/wingsuit-tracked-settled.png"));capturePending=false;}));return false;}
        if(capturePending)return false;check(captured,"Settled tracked capture missing");
        if(!layers.finishReady())return false;
        check(stowed>5 && flying>5,"Incomplete actual tracked cloth/membrane proof");layers.complete();
        report.addProperty("nativeTrackedStowedDraws",stowed);report.addProperty("nativeTrackedFlyingDraws",flying);report.addProperty("nativeTrackedSettledTicks",stableTicks);report.add("nativeTrackingServerFinal",state);
        var result=descriptor();result.addProperty("passed",true);result.addProperty("subjectUuid",subject.toString());result.addProperty("entityId",actor.getId());result.addProperty("stowedDraws",stowed);result.addProperty("flyingDraws",flying);result.addProperty("settledTicks",stableTicks);
        Files.writeString(root.resolve("wingsuit-tracking-viewer.json"),result.toString());return true;
    }
    void publishReady()throws Exception {
        var value=descriptor();value.addProperty("subjectUuid",subject.toString());value.addProperty("resultSha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(root.resolve("wingsuit-client-result.json")))));
        publish("tracking-viewer-done.json",value);active=null;
    }
    private void publish(String name,JsonObject value)throws Exception {var temporary=primary.resolve(name+".tmp");Files.writeString(temporary,value.toString());Files.move(temporary,primary.resolve(name),StandardCopyOption.ATOMIC_MOVE);}
    private JsonObject descriptor(){var value=new JsonObject();value.addProperty("owner","skyweave-tracked-viewer");value.addProperty("viewerRoot",root.toString());value.add("trackingNonce",marker.get("trackingNonce"));value.add("productSha256",marker.get("productSha256"));return value;}
    static ResourceLocation cape(UUID actor){return active==null?null:active.layers.cape(actor);}
    static void layer(String kind,LivingEntity actor,PoseStack pose){if(active!=null)active.layers.draw(kind,actor,pose);}
    static void begin(Object owner,AbstractClientPlayer actor,PoseStack pose){
        var self=active;if(self==null || actor!=self.target())return;
        try{check(self.current==null,"Overlapping tracked wing layer");self.layers.owner(owner,actor);self.parts=self.quads=self.vertices=0;self.entry=new Matrix4f(pose.last().pose());for(float f:self.entry.get(new float[16]))check(Float.isFinite(f),"Nonfinite tracked wing entry");self.current=new JsonObject();self.current.addProperty("actorTick",actor.tickCount);self.current.addProperty("skin",actor.getSkin().model().name());self.current.addProperty("flying",WingsuitState.flying(actor));self.current.addProperty("equipped",!WingsuitState.equipped(actor).isEmpty());self.current.add("limbs",new JsonArray());}catch(Throwable error){self.fail(error);}
    }
    static void part(ModelPart limb){var self=active;if(self==null || self.current==null)return;try{self.parts++;var row=new JsonArray();for(float f:new float[]{limb.x,limb.y,limb.z,limb.xRot,limb.yRot,limb.zRot,limb.xScale,limb.yScale,limb.zScale}){check(Float.isFinite(f),"Nonfinite tracked cloth limb");row.add(f);}self.current.getAsJsonArray("limbs").add(row);}catch(Throwable error){self.fail(error);}}
    static void quad(){if(active!=null && active.current!=null)active.quads++;}
    static void vertex(){if(active!=null && active.current!=null)active.vertices++;}
    static void end(AbstractClientPlayer actor,PoseStack pose){var self=active;if(self==null || actor!=self.target() || self.current==null)return;try{
        boolean equipped=self.current.get("equipped").getAsBoolean(),fly=self.current.get("flying").getAsBoolean();
        check(self.parts==(equipped?5:0) && self.quads==(equipped&&fly?3:0) && self.vertices==self.quads*4 && self.entry.equals(pose.last().pose()),"Tracked native cloth/membrane/matrix contract differs");
        self.current.addProperty("parts",self.parts);self.current.addProperty("vertices",self.vertices);
        if(equipped){if(fly)self.flying++;else self.stowed++;self.layers.wing(actor);}
        if(self.draws.size()<256 && (self.draws.size()<10 || actor.tickCount%10==0))self.draws.add(self.current);
    }catch(Throwable error){self.fail(error);}finally{self.current=null;}}
    private void fail(Throwable error){if(!report.has("wingsuitPresentationError"))report.addProperty("wingsuitPresentationError",error.toString());}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
