/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;

/** Read-only registered HUD journal and authenticated fixture commands; no HUD writes. */
public final class ClientInstrumentJourney {
    private static ClientInstrumentJourney active;
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final ClientInstrumentGeometryJourney geometry;
    private final JsonArray journal=new JsonArray();
    private final JsonArray queries=new JsonArray();
    private final IdentityHashMap<Object,Integer> actors=new IdentityHashMap<>(), levels=new IdentityHashMap<>(), owners=new IdentityHashMap<>();
    private Object baselineActor,baselineLevel;
    private JsonObject baseline;
    private int sequence,replacementTicks;
    private boolean replaceRequested,finishRequested;

    ClientInstrumentJourney(Path root,JsonObject report) {
        this.root=root;this.report=report;active=this;report.add("instrumentHudJournal",journal);report.add("instrumentNativeQueries",queries);
        report.addProperty("instrumentPolicySelected",design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.PARACHUTIST_WINGSUIT_ONLY));
        report.addProperty("instrumentScope","Original registered HUD HEAD/RETURN; native immediate death/respawn, same level/new LocalPlayer. Fixture arranges handheld and two ground heights; no HUD/player-tick-field writes or synthetic HUD invocation.");
        geometry=Boolean.getBoolean("skyweave_compat.probe.instrumentGeometry")?new ClientInstrumentGeometryJourney(root,report,journal,queries):null;
    }

    public static void observe(Object owner,boolean after,boolean enabled,Object lastLevel,double lastY,double groundY,double descent,int nextSample) {
        var self=active;if(self==null)return;
        try {
            check(self.mc.isSameThread(),"Instrument HUD left native client thread");
            check(self.journal.size()<3000 && self.actors.size()<8 && self.levels.size()<8 && self.owners.size()<2,"Instrument observation bound exceeded");
            if(self.mc.player==null || self.mc.level==null)return;
            var row=new JsonObject();row.addProperty("after",after);row.addProperty("hud",self.owners.computeIfAbsent(owner,x->self.owners.size()+1));
            self.report.addProperty("instrumentProductionHookPresent",java.util.Arrays.stream(owner.getClass().getDeclaredMethods()).anyMatch(m->m.getName().contains("skyweave$playerLifetime")));
            row.addProperty("actor",self.actors.computeIfAbsent(self.mc.player,x->self.actors.size()+1));row.addProperty("level",self.levels.computeIfAbsent(self.mc.level,x->self.levels.size()+1));
            row.addProperty("actorTick",self.mc.player.tickCount);row.addProperty("active",enabled);row.addProperty("alive",self.mc.player.isAlive());
            row.addProperty("instrumentActive",com.diggydwarff.parachutist.InstrumentEquipment.active(self.mc.player));
            row.addProperty("y",self.mc.player.getY());row.addProperty("x",self.mc.player.getX());row.addProperty("z",self.mc.player.getZ());
            row.addProperty("lastLevelMatches",lastLevel==self.mc.level);row.addProperty("lastY",Double.toString(lastY));row.addProperty("groundY",Double.toString(groundY));row.addProperty("descent",descent);row.addProperty("nextSample",nextSample);
            row.addProperty("screen",self.mc.screen==null?"none":self.mc.screen.getClass().getSimpleName());self.journal.add(row);
            if(after && self.baselineActor==self.mc.player && self.mc.player.tickCount>=120 && enabled && Double.isFinite(groundY) && self.mc.screen==null)self.baseline=row.deepCopy();
            if(after && self.replaceRequested && self.mc.player!=self.baselineActor && enabled)self.replacementTicks++;
        }catch(Throwable t){self.report.addProperty("instrumentObserverError",t.toString());}
    }

    public static void queried(net.minecraft.client.multiplayer.ClientLevel level,net.minecraft.world.level.ClipContext context,net.minecraft.world.phys.BlockHitResult hit,long elapsedNanos,int chunksBefore,int chunksAfter) {
        var self=active;if(self==null)return;
        try {
            check(self.mc.isSameThread() && self.mc.player!=null && level==self.mc.level,"Native HUD query has another client owner");
            check(self.queries.size()<600,"Native HUD query bound exceeded");
            var row=new JsonObject();row.addProperty("actor",self.actors.computeIfAbsent(self.mc.player,x->self.actors.size()+1));row.addProperty("actorTick",self.mc.player.tickCount);
            row.addProperty("level",self.levels.computeIfAbsent(level,x->self.levels.size()+1));row.addProperty("fromY",context.getFrom().y);row.addProperty("toY",context.getTo().y);
            row.addProperty("x",context.getFrom().x);row.addProperty("z",context.getFrom().z);row.addProperty("hitType",hit.getType().name());row.addProperty("hitY",hit.getLocation().y);row.addProperty("hitBlockY",hit.getBlockPos().getY());
            row.addProperty("elapsedNanos",elapsedNanos);row.addProperty("loadedChunksBefore",chunksBefore);row.addProperty("loadedChunksAfter",chunksAfter);
            var block=net.minecraft.world.level.ClipContext.class.getDeclaredField("block");var fluid=net.minecraft.world.level.ClipContext.class.getDeclaredField("fluid");block.setAccessible(true);fluid.setAccessible(true);
            row.addProperty("blockMode",block.get(context).toString());row.addProperty("fluidMode",fluid.get(context).toString());
            row.addProperty("minBuildHeight",level.getMinBuildHeight());row.addProperty("maxBuildHeight",level.getMaxBuildHeight());self.queries.add(row);
        }catch(Throwable t){self.report.addProperty("instrumentObserverError",t.toString());}
    }

    boolean tick() throws Exception {
        check(!report.has("instrumentObserverError"),"Native instrument observer failed: "+report.get("instrumentObserverError"));
        if(geometry!=null){boolean complete=geometry.tick();if(complete)active=null;return complete;}
        var p=root.resolve("instrument-state.json");if(!Files.isRegularFile(p))return false;
        var state=JsonParser.parseString(Files.readString(p)).getAsJsonObject();check(!state.has("error"),"Instrument server failed: "+state);
        if(baselineActor==null && state.get("phase").getAsString().equals("baseline")) { baselineActor=mc.player;baselineLevel=mc.level; }
        if(baseline!=null && !replaceRequested) {
            report.add("instrumentBaseline",baseline);replaceRequested=true;send("replace");return false;
        }
        if(state.get("phase").getAsString().equals("replacement") && replacementTicks>=132 && !finishRequested) {
            check(mc.player!=baselineActor && mc.level==baselineLevel,"Native same-level actor replacement missing");
            check(owners.size()==1,"Unexpected instrument HUD owners");
            report.addProperty("instrumentActorCount",actors.size());report.addProperty("instrumentLevelCount",levels.size());
            report.addProperty("instrumentActiveReplacementTicks",replacementTicks);report.addProperty("instrumentNewActorTick",mc.player.tickCount);
            finishRequested=true;send("finish");return false;
        }
        if(finishRequested && state.get("phase").getAsString().equals("complete")) {
            var server=JsonParser.parseString(Files.readString(root.resolve("instrument-server-trace.json"))).getAsJsonObject();
            check(server.get("passed").getAsBoolean(),"Native instrument server proof incomplete");
            report.addProperty("instrumentNativeJourneyComplete",true);active=null;return true;
        }
        return false;
    }
    boolean allowsScreens(){return geometry!=null;}
    public static void draw(boolean after,boolean enabled){var self=active;if(self!=null && self.geometry!=null)try{self.geometry.draw(after,enabled);}catch(Throwable failure){self.report.addProperty("instrumentObserverError",failure.toString());}}
    public static void line(net.minecraft.network.chat.Component text){var self=active;if(self!=null && self.geometry!=null)try{self.geometry.line(text);}catch(Throwable failure){self.report.addProperty("instrumentObserverError",failure.toString());}}
    private void send(String operation)throws Exception {
        var row=new JsonObject();row.addProperty("sequence",++sequence);row.addProperty("operation",operation);
        Files.writeString(root.resolve("instrument-command.json.tmp"),row.toString());Files.move(root.resolve("instrument-command.json.tmp"),root.resolve("instrument-command.json"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
