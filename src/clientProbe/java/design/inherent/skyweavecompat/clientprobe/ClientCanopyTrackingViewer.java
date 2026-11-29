/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.*;
import design.inherent.skyweavecompat.parachutist.CanopySources;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.player.*;
import net.minecraft.world.item.ItemStack;

/** Real native TCP spectator; no player creation, gameplay input, equipment or target-pose writes. */
final class ClientCanopyTrackingViewer {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root,primary;
    private final JsonObject marker,report;
    private final ClientCanopyPresentation witness;
    private final JsonArray payloads=new JsonArray();
    private UUID subject;
    private final boolean transitions;
    private AbstractClientPlayer oldActor;
    private int absentFrame=-1,transitionAt;
    private String transitionStage="";
    private final JsonArray trackingEvents=new JsonArray(),trackingWaits=new JsonArray();
    private String label,lastLabel;
    private boolean connected,pending,captured,finishing;
    private int reloads,ticks;
    private CompletableFuture<Void> reload;
    ClientCanopyTrackingViewer(Path root,JsonObject report,JsonArray inputs,JsonObject marker)throws Exception {
        this.root=root;this.marker=marker;this.report=report;primary=CanopyTrackingViewerFiles.peer(root,marker,"viewer");
        transitions=marker.has("canopyTrackingTransitions") && marker.get("canopyTrackingTransitions").getAsBoolean();
        if(transitions){report.add("nativeTrackingTransitions",trackingEvents);report.add("nativeTrackingWaits",trackingWaits);}
        witness=new ClientCanopyPresentation(root,report,inputs,marker);witness.remoteTarget(this::target);
        report.add("nativeTrackedCanopyPayloads",payloads);
    }
    private AbstractClientPlayer target(){return subject==null?null:(AbstractClientPlayer)mc.level.getPlayerByUUID(subject);}
    boolean tick()throws Exception {
        check(++ticks<4000,"Active native canopy tracking bound exceeded");
        check(!mc.isPaused() && mc.screen==null,"Passive viewer lost its native world");
        for(var key:List.of(mc.options.keyAttack,mc.options.keyUse,mc.options.keyJump,mc.options.keyUp,mc.options.keyDown,mc.options.keyLeft,mc.options.keyRight,mc.options.keyShift))check(!key.isDown(),"Passive canopy viewer received gameplay input");
        if(!mc.player.isSpectator())return false;
        if(!connected){
            var connection=mc.getConnection().getConnection();check(!connection.isMemoryConnection() && connection.getRemoteAddress() instanceof InetSocketAddress a && a.getAddress().isLoopbackAddress() && a.getPort()==marker.get("tcpPort").getAsInt(),"Viewer is not on declared native TCP");
            check(mc.getConnection().hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE),"Native canopy source channel missing on viewer");
            mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;connected=true;
            var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("viewerUuid",mc.player.getUUID().toString());CanopyTrackingViewerFiles.publish(primary.resolve("canopy-viewer-connected.json"),out);
        }
        var path=primary.resolve("canopy-state.json");if(!Files.isRegularFile(path))return false;
        var server=CanopyTrackingViewerFiles.json(path);if(!server.has("uuid"))return false;
        var id=UUID.fromString(server.get("uuid").getAsString());check(subject==null || subject.equals(id),"Native tracked subject changed UUID");subject=id;
        if(transitions){if(mc.getOverlay()!=null)return false;return transitionTick(server);}
        var actor=target();if(actor==null)return false;
        check(actor instanceof RemotePlayer && actor!=mc.player && actor.getId()==server.get("entityId").getAsInt() && mc.getConnection().getPlayerInfo(subject)!=null,"Subject is not the actual TCP RemotePlayer/info identity");
        report.addProperty("nativeTrackedClass",actor.getClass().getName());report.addProperty("nativeTrackedUuid",subject.toString());report.addProperty("nativeTrackedEntityId",actor.getId());
        check(mc.getCameraEntity()==mc.player && mc.options.getCameraType()==CameraType.FIRST_PERSON,"Spectator no longer owns its native camera");
        path=primary.resolve("canopy-owner-view.json");if(!Files.isRegularFile(path))return false;
        var owner=CanopyTrackingViewerFiles.read(path,primary,marker);String stage=owner.get("stage").getAsString();
        if(stage.equals("await-viewer-finish")) {check(witness.remoteWindowCount()==14 && reloads==2 && label==null && !pending,"Incomplete tracked canopy/reload journeys");finishing=true;return true;}
        if(stage.equals("reloading")) {
            int desired=server.get("case").getAsString().equals("rig")?1:2;
            if(reload==null && reloads<desired)reload=mc.reloadResourcePacks();
            if(reload!=null && reload.isDone() && mc.getOverlay()==null){reload.join();reload=null;reloads++;var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("epoch",reloads);CanopyTrackingViewerFiles.publish(primary.resolve("canopy-viewer-reloaded.json"),out);}
            return false;
        }
        if(mc.getOverlay()!=null)return false;
        if(!stage.equals("measuring") && !stage.equals("capture"))return false;
        if(owner.get("label").isJsonNull())return false;
        String next=owner.get("label").getAsString();if(next.equals(lastLabel))return false;
        boolean closed=owner.get("stowed").getAsBoolean();
        ItemStack expected=ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,actor.registryAccess()),owner.get("expected")).getOrThrow();
        if(label==null) {
            if(ParachuteState.deployed(actor)==closed)return false;
            var tracked=((CanopySources.Owner)actor).skyweave$trackedCanopy();
            check(closed?tracked.isEmpty():ItemStack.matches(tracked,expected),"Remote source packet differs from server selected payload");
            check(ItemStack.matches(expected,ParachuteState.equipped(actor)),"Remote render source differs from chosen payload");
            var row=new JsonObject();row.addProperty("label",next);row.addProperty("deployed",!closed);row.addProperty("trackedEmpty",tracked.isEmpty());row.addProperty("skin",actor.getSkin().model().toString());row.add("expected",owner.get("expected"));payloads.add(row);
            label=next;witness.remoteStart(label,expected,closed,owner.get("epoch").getAsInt());return false;
        }
        check(label.equals(next),"Owner advanced before tracked window acknowledgment");
        if(!captured && !pending && witness.remoteReady()) {
            witness.remoteVerify();pending=true;String name="canopy-tracked-"+label+".png";
            Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),message->mc.execute(()->{check(Files.isRegularFile(root.resolve("screenshots").resolve(name)),"Tracked capture missing");captured=true;pending=false;}));return false;
        }
        if(captured && !pending){var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("label",label);out.addProperty("frames",14);CanopyTrackingViewerFiles.publish(primary.resolve("canopy-viewer-ack.json"),out);lastLabel=label;label=null;captured=false;}
        return false;
    }
    private boolean transitionTick(JsonObject server)throws Exception {
        var file=primary.resolve("canopy-owner-view.json");if(!Files.isRegularFile(file))return false;
        var owner=CanopyTrackingViewerFiles.read(file,primary,marker);String stage=owner.get("stage").getAsString(),mode=owner.get("case").getAsString();
        if(!stage.equals(transitionStage)){transitionStage=stage;transitionAt=ticks;absentFrame=-1;}
        if(stage.equals("await-viewer-finish")){check(witness.remoteWindowCount()==6 && label==null && !pending && trackingEvents.size()==2,"Incomplete native tracking transitions");finishing=true;return true;}
        var actor=target();
        if(stage.equals("await-departure")) {
            check(server.get("open").getAsBoolean(),"Departure changed the server canopy");
            if(actor!=null || server.get("nativeTrackingStops").getAsInt()<1)return false;
            check(oldActor!=null && oldActor.isRemoved(),"Tracking departure did not retire original native entity");
            if(absentFrame<0)absentFrame=witness.remoteFrames();
            if(witness.remoteFrames()-absentFrame>=12 && !(mode+"-departed").equals(lastLabel)) {
                var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("label",mode+"-departed");out.addProperty("absentFrames",witness.remoteFrames()-absentFrame);out.addProperty("oldActorRemoved",true);out.addProperty("oldActorIdentity",System.identityHashCode(oldActor));out.addProperty("nativeServerStops",server.get("nativeTrackingStops").getAsInt());trackingEvents.add(out.deepCopy());CanopyTrackingViewerFiles.publish(primary.resolve("canopy-viewer-ack.json"),out);lastLabel=mode+"-departed";
            }return false;
        }
        String suffix=stage.equals("await-open-view")?"opened":stage.equals("await-return")?"returned":stage.equals("await-withdrawal")?"withdrawn":null;
        if(suffix==null)return false;
        String next=mode+"-"+suffix;if(next.equals(lastLabel))return false;
        if(actor==null){check(ticks-transitionAt<80,"Native tracked actor did not arrive");return false;}
        check(actor instanceof RemotePlayer && actor!=mc.player && actor.getId()==server.get("entityId").getAsInt() && mc.getConnection().getPlayerInfo(subject)!=null,"Transition target is not actual native RemotePlayer/info");
        report.addProperty("nativeTrackedClass",actor.getClass().getName());report.addProperty("nativeTrackedUuid",subject.toString());report.addProperty("nativeTrackedEntityId",actor.getId());
        boolean closed=suffix.equals("withdrawn");
        if(closed && (!server.get("phase").getAsString().equals("tracking-retired") || server.get("phaseTicks").getAsInt()<20))return false;
        ItemStack expected=ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,actor.registryAccess()),closed?server.get("canopy"):owner.get("expected")).getOrThrow();
        var tracked=((CanopySources.Owner)actor).skyweave$trackedCanopy();
        boolean sourceMatches=(closed?tracked.isEmpty():ItemStack.matches(tracked,expected)) && ParachuteState.deployed(actor)!=closed && ItemStack.matches(ParachuteState.equipped(actor),expected);
        if(!sourceMatches && label==null){
            if(trackingWaits.size()<128){var wait=new JsonObject();wait.addProperty("case",mode);wait.addProperty("stage",stage);wait.addProperty("tick",ticks);wait.addProperty("remoteOpen",ParachuteState.deployed(actor));wait.addProperty("trackedEmpty",tracked.isEmpty());wait.addProperty("serverOpen",server.get("open").getAsBoolean());wait.add("expected",closed?server.get("canopy"):owner.get("expected"));trackingWaits.add(wait);}
            check(ticks-transitionAt<80,"Native tracked canopy source/state failed to synchronize");return false;
        }
        check(sourceMatches,"Established tracked source changed during native geometry window");
        if(label==null){
            if(suffix.equals("opened"))oldActor=actor;
            if(suffix.equals("returned")) {
                if(trackingWaits.size()<128){var arrival=new JsonObject();arrival.addProperty("case",mode);arrival.addProperty("stage",stage);arrival.addProperty("tick",ticks);arrival.addProperty("oldActorIdentity",oldActor==null?0:System.identityHashCode(oldActor));arrival.addProperty("newActorIdentity",System.identityHashCode(actor));arrival.addProperty("sameActor",oldActor==actor);arrival.addProperty("oldRemoved",oldActor!=null && oldActor.isRemoved());arrival.addProperty("nativeStarts",server.get("nativeTrackingStarts").getAsInt());arrival.addProperty("nativeStops",server.get("nativeTrackingStops").getAsInt());trackingWaits.add(arrival);}
                // The independent server file can lag its original network pairing packets.
                // Require the same event proof before measurement, after a bounded receipt barrier.
                if(server.get("nativeTrackingStarts").getAsInt()<1){check(ticks-transitionAt<80,"Native pairing event receipt did not arrive");return false;}
                check(oldActor!=null && oldActor!=actor && oldActor.isRemoved(),"Tracking return reused original client entity");
            }
            var row=new JsonObject();row.addProperty("label",next);row.addProperty("deployed",!closed);row.addProperty("trackedEmpty",tracked.isEmpty());row.addProperty("actorIdentity",System.identityHashCode(actor));row.addProperty("nativeStarts",server.get("nativeTrackingStarts").getAsInt());row.addProperty("nativeStops",server.get("nativeTrackingStops").getAsInt());row.addProperty("skin",actor.getSkin().model().toString());row.add("expected",closed?server.get("canopy"):owner.get("expected"));payloads.add(row);
            label=next;witness.remoteStart(label,expected,closed,0);return false;
        }
        check(label.equals(next),"Transition advanced before viewer acknowledgment");
        if(!captured && !pending && witness.remoteReady()) {
            witness.remoteVerify();pending=true;String name="canopy-tracked-"+label+".png";
            Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),message->mc.execute(()->{check(Files.isRegularFile(root.resolve("screenshots").resolve(name)),"Tracked transition capture missing");captured=true;pending=false;}));return false;
        }
        if(captured && !pending){var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("label",label);out.addProperty("frames",14);CanopyTrackingViewerFiles.publish(primary.resolve("canopy-viewer-ack.json"),out);lastLabel=label;label=null;captured=false;}
        return false;
    }
    void publishDone()throws Exception {
        check(finishing,"Early viewer completion");var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("passed",true);out.addProperty("windows",witness.remoteWindowCount());out.addProperty("reloads",reloads);out.addProperty("resultSha256",CanopyTrackingViewerFiles.hash(root.resolve("wingsuit-client-result.json")));CanopyTrackingViewerFiles.publish(root.resolve("canopy-tracking-viewer.json"),out);CanopyTrackingViewerFiles.publish(primary.resolve("canopy-viewer-done.json"),out);
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
