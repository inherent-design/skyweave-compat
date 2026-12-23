/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.state.PrisonData;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Native failures, saved operator origin and replacement-session controls.
 * Never grants progress, writes a player record, or calls a transfer helper. */
public final class PrisonLifecycleProbe {
    private static PrisonLifecycleProbe active;
    private final Path output=Path.of(System.getProperty("neighbors.probe.prisonLifecycle"));
    private final JsonObject report=new JsonObject();
    private final JsonArray checks=new JsonArray(),ticketReleases=new JsonArray();
    private MinecraftServer server;
    private JourneyPlayer first,second,oldActor;
    private UUID firstId,secondId;
    private Vec3 home;
    private float yaw,pitch;
    private String session;
    private int phase,ticks,since,releases,moves;
    private boolean reader,admitted,finished,releaseArmed,moveArmed;
    private String oldCancel,stoppingId;
    private boolean stopping,stopProof;
    private static final String ORIGIN="skyweave_prison:operator_return";

    public PrisonLifecycleProbe() {
        if(active!=null)throw new IllegalStateException("Lifecycle observer already installed");
        active=this;
        report.addProperty("passed",false);report.addProperty("actualServerStopped",false);
        report.addProperty("pid",ProcessHandle.current().pid());report.add("checks",checks);report.add("ticketReleases",ticketReleases);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e)->server=e.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e)->step(e.getServer()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,(ServerStoppingEvent e)->{
            if(e.getServer()==server) {
                stopping=true;
                if(stopProof) {
                    var state=PrisonServer.returnStatus(first);
                    report.addProperty("pendingAtServerStopping",state!=null && state.pending() && state.activeTrips()==1);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,(ServerStoppingEvent e)->{
            if(e.getServer()==server && stopProof) {
                try {
                    check(report.get("pendingAtServerStopping").getAsBoolean(),"server-stopping-saw-pending-trip");
                    check(PrisonServer.returnStatus(first)==null,"server-state-retired-by-stop-handler");
                    boolean removed=false;
                    for(var value:ticketReleases) {
                        var row=value.getAsJsonObject();
                        if(row.get("id").getAsString().equals(stoppingId)
                                && row.get("stopping").getAsBoolean() && row.get("removed").getAsBoolean())removed=true;
                    }
                    check(removed,"native-stop-ticket-removal-completed");
                    report.addProperty("passed",true);
                } catch(Throwable error) { report.addProperty("error",error.toString());report.addProperty("passed",false); }
                finally {
                    for(var actor:new JourneyPlayer[]{first,second}) if(actor!=null)try{actor.logOut();}
                        catch(Throwable error){report.addProperty("logoutError",error.toString());report.addProperty("passed",false);}
                    report.addProperty("remainingPlayers",server.getPlayerCount());
                    if(server.getPlayerCount()!=0)report.addProperty("passed",false);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e)->{
            if(e.getServer()==server && admitted) {
                report.addProperty("actualServerStopped",true);
                if(first!=null)report.addProperty("decodedFirstPackets",first.decodedSystemPackets());
                if(second!=null)report.addProperty("decodedPeerPackets",second.decodedSystemPackets());
                report.addProperty("releaseFaults",releases);report.addProperty("nativeCallbackFaults",moves);
                if(first!=null) {
                    report.addProperty("firstStoppedLevel",first.serverLevel().dimension().location().toString());
                    report.addProperty("firstStoppedOrigin",first.getPersistentData().contains(ORIGIN));
                }
                if(!finished)report.addProperty("error","Native server stopped before lifecycle proof completed");
                write();
            }
        });
    }

    public static JsonObject beginRelease(String type,int x,int z,Object id) {
        var p=active;
        if(p==null || !type.startsWith("skyweave_prison_"))return null;
        if(p.ticketReleases.size()>=128)throw new IllegalStateException("Lifecycle release evidence overflow");
        var row=new JsonObject();row.addProperty("type",type);row.addProperty("x",x);row.addProperty("z",z);
        row.addProperty("id",id.toString());row.addProperty("removed",false);row.addProperty("stopping",p.stopping);
        p.ticketReleases.add(row);return row;
    }
    public static boolean releaseFault(String type) {
        var p=active;
        if(p==null || !p.releaseArmed || !type.equals("skyweave_prison_crossing"))return false;
        p.releaseArmed=false;p.releases++;return true;
    }
    public static boolean movementFault(ServerPlayer actor) {
        var p=active;
        if(p==null || !p.moveArmed || actor!=p.first || !actor.level().dimension().equals(PrisonContent.DIMENSION))return false;
        p.moveArmed=false;p.moves++;return true;
    }

    private static JsonObject object(Path path) throws Exception {
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>4096)
            throw new IllegalStateException("Missing or oversized lifecycle input "+path);
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
    private void check(boolean ok,String name) {
        if(!ok)throw new IllegalStateException(name);checks.add(name);
    }
    private void next(int value) {phase=value;since=ticks;}
    private void start() throws Exception {
        check(output.isAbsolute() && Files.isDirectory(output,LinkOption.NOFOLLOW_LINKS),"absolute-output");
        try(var files=Files.list(output)){check(files.findAny().isEmpty(),"empty-output");}
        admitted=true;
        var owner=object(server.getFile("prison-lifecycle-fixture.json"));
        check(owner.get("owner").getAsString().equals("prison-lifecycle")
                && owner.get("protocol").getAsString().equals("fault-recovery-v1")
                && server.getPlayerCount()==0 && server.getWorldData().getLevelName().equals("prison-journey"),
                "owned-native-fixture");
        session=UUID.fromString(owner.get("session").getAsString()).toString();
        reader=owner.get("mode").getAsString().equals("read");
        check(reader || owner.get("mode").getAsString().equals("write"),"exact-mode");
        report.addProperty("mode",reader?"read":"write");report.addProperty("session",session);
        for(String id:List.of("skyweave_compat","skyweave_prison")) {
            var version=net.neoforged.fml.ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString();
            check(version.equals(owner.get(id).getAsString()),"native-cohort-"+id);report.addProperty(id,version);
        }
        var prior=object(server.getFile("prison-journey-expected.json"));
        check(PrisonData.get(server).ledger().world().toString().equals(prior.get("world").getAsString()),"same-world");
        firstId=UUID.fromString(prior.get("first").getAsString());secondId=UUID.fromString(prior.get("second").getAsString());
        first=JourneyPlayer.login(server,"PrisonVisit",firstId);second=JourneyPlayer.login(server,"PrisonDiscover",secondId);
        first.endArrangement();second.endArrangement();first.drain();second.drain();gear();
        if(reader) {
            var saved=object(server.getFile("prison-lifecycle-expected.json"));
            check(saved.get("session").getAsString().equals(session)
                    && saved.get("pid").getAsLong()!=ProcessHandle.current().pid()
                    && saved.get("first").getAsString().equals(firstId.toString())
                    && saved.get("second").getAsString().equals(secondId.toString()),"new-process-same-actors");
            home=new Vec3(saved.get("x").getAsDouble(),saved.get("y").getAsDouble(),saved.get("z").getAsDouble());
            yaw=saved.get("yaw").getAsFloat();pitch=saved.get("pitch").getAsFloat();
            check(first.level().dimension().equals(PrisonContent.DIMENSION)
                    && first.blockPosition().equals(new BlockPos(-137,73,-171)),"saved-away-from-physical-exit");
            origin();
            status("operator_ready",true);
            request("skyweave prison exit","returning",false);
            status("returning",true);oldCancel=cancelLink();
            next(10);
        } else {
            check(first.serverLevel()==server.overworld() && second.serverLevel()==server.overworld()
                    && !first.getPersistentData().contains(ORIGIN),"outside-without-return-record");
            home=first.position();yaw=first.getYRot();pitch=first.getXRot();
            releaseArmed=true;moveArmed=true;
            request("skyweave prison enter court -140 73 -171","entering",true);
            check(PrisonServer.returnStatus(first).pending(),"native-entry-queued");
            next(1);
        }
    }
    private void gear(){first.verifyGear(17);second.verifyGear(31);}
    private void origin() {
        var tag=first.getPersistentData().getCompound(ORIGIN);
        check(tag.hasUUID("player") && tag.getUUID("player").equals(firstId)
                && tag.hasUUID("world") && tag.getUUID("world").equals(PrisonData.get(server).ledger().world())
                && tag.getString("dimension").equals("minecraft:overworld")
                && new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z")).distanceToSqr(home)<.000001
                && tag.getFloat("yaw")==yaw && tag.getFloat("pitch")==pitch,"exact-owned-origin");
    }
    private void status(String expected,boolean operator) throws Exception {
        first.drain();second.drain();
        boolean pending=Set.of("entering","returning","preparing","pending").contains(expected);
        String expectedCommand=pending ? cancelLink() : expected.equals("operator_ready") ? "skyweave prison exit" : null;
        for(String root:List.of("skyweave prison","prison")) {
            first.drain();second.drain();
            int replies=first.privateReplies().size(),peer=second.privateReplies().size();
            if(operator)first.arrange(root+" status");
            else check(server.getCommands().getDispatcher().execute(root+" status",first.createCommandSourceStack())==1,"status-command");
            first.drain();second.drain();
            var added=first.privateReplies().subList(replies,first.privateReplies().size());
            check(first.decodedSystemPackets()>0,"native-system-packets-decoded");
            check(added.size()==1 && added.getFirst().getContents() instanceof TranslatableContents key
                    && key.getKey().equals("skyweave_prison.status."+expected)
                    && second.privateReplies().size()==peer,"single-private-"+expected+"-"+root);
            var message=added.getFirst();
            if(expectedCommand==null)check(message.getSiblings().isEmpty(),"idle-has-no-stale-action");
            else checkLink(message,pending?"cancel":"exit",expectedCommand);
        }
    }
    private void checkLink(Component message,String label,String command) {
        var parts=message.getSiblings();
        check(parts.size()==2 && parts.getFirst().equals(Component.literal(" "))
                && parts.getLast().equals(Component.translatable("skyweave_prison.action."+label).withStyle(style->style
                    .withColor(net.minecraft.ChatFormatting.AQUA).withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND,"/"+command)))),
                "current-decoded-"+label+"-envelope");
    }
    private String cancelLink(Component message) {
        check(message.getContents() instanceof TranslatableContents key
                && Set.of("skyweave_prison.travel.entering","skyweave_prison.travel.returning",
                    "skyweave_prison.status.entering","skyweave_prison.status.returning").contains(key.getKey()),
                "current-pending-reply");
        var parts=message.getSiblings();
        check(parts.size()==2,"current-pending-action-only");
        var click=parts.getLast().getStyle().getClickEvent();
        check(click!=null && click.getValue().startsWith("/skyweave prison cancel "),"current-cancel-command");
        UUID.fromString(click.getValue().substring("/skyweave prison cancel ".length()));
        String command=click.getValue().substring(1);checkLink(message,"cancel",command);return command;
    }
    private String pendingCancel;
    private void request(String command,String key,boolean result) throws Exception {
        first.drain();second.drain();
        int start=first.privateReplies().size(),peer=second.privateReplies().size();
        first.arrange(command);first.drain();second.drain();
        var added=first.privateReplies().subList(start,first.privateReplies().size());
        check(added.size()==(result?2:1) && second.privateReplies().size()==peer,"exact-new-request-batch");
        var actionable=added.stream().filter(c->c.getContents() instanceof TranslatableContents text
                && text.getKey().equals("skyweave_prison.travel."+key)).toList();
        check(actionable.size()==1,"one-current-request-envelope");
        pendingCancel=cancelLink(actionable.getFirst());
        if(result) {
            var harmless=added.stream().filter(c->c.getContents() instanceof TranslatableContents text
                    && text.getKey().equals("skyweave_prison.authoring.result") && text.getFallback()==null
                    && text.getArgs().length==1 && text.getArgs()[0] instanceof String
                    && c.getStyle().isEmpty() && c.getSiblings().isEmpty()).count();
            check(harmless==1,"one-plain-current-authoring-result");
        }
    }
    private String cancelLink() {
        check(pendingCancel!=null,"current-request-was-observed");return pendingCancel;
    }
    private void returned() {
        first.endArrangement();
        check(first.serverLevel()==server.overworld() && first.position().distanceToSqr(home)<.000001
                && first.getYRot()==yaw && first.getXRot()==pitch && !first.getPersistentData().contains(ORIGIN),
                "exact-native-operator-return");
        gear();
    }
    private void step(MinecraftServer current) {
        if(server==null || current!=server || finished)return;
        ticks++;
        try {
            if(phase==0){start();return;}
            first.drain();second.drain();
            if(ticks>600)throw new IllegalStateException("Lifecycle phase timeout "+phase);
            if(phase==1 && first.level().dimension().equals(PrisonContent.DIMENSION)) {
                first.endArrangement();first.setNoGravity(false);
                check(releases==1 && moves==1 && first.count("uncertain")==1
                        && !PrisonServer.returnStatus(first).pending(),"both-faults-preserved-confirmed-location");
                origin();gear();
                first.walkTo(new BlockPos(-137,73,-171));
                status("operator_ready",true);first.endArrangement();next(2);
            } else if(phase==2 && ticks-since>=20) {
                var saved=new JsonObject();saved.addProperty("session",session);saved.addProperty("pid",ProcessHandle.current().pid());
                saved.addProperty("first",firstId.toString());saved.addProperty("second",secondId.toString());
                saved.addProperty("x",home.x);saved.addProperty("y",home.y);saved.addProperty("z",home.z);
                saved.addProperty("yaw",yaw);saved.addProperty("pitch",pitch);
                Files.writeString(server.getFile("prison-lifecycle-expected.json"),saved.toString(),StandardOpenOption.CREATE_NEW);
                stop(true);
            } else if(phase==10 && first.serverLevel()==server.overworld()) {
                returned();status("idle",false);
                oldActor=first;oldActor.logOut();
                first=JourneyPlayer.login(server,"PrisonVisit",firstId);first.endArrangement();first.drain();gear();
                check(server.getPlayerList().getPlayer(firstId)==first && first!=oldActor,"replacement-native-session");
                request("prison enter court -140 73 -171","entering",true);
                status("entering",true);
                check(!cancelLink().equals(oldCancel),"replacement-trip-has-new-cancel-identity");
                check(server.getCommands().getDispatcher().execute(oldCancel,first.createCommandSourceStack())==0,
                        "old-cancel-link-refused");
                PrisonServer.cancel(oldActor);PrisonServer.interruptSweep(oldActor);
                check(PrisonServer.returnStatus(first).pending(),"old-actor-cannot-cancel-replacement-trip");
                next(11);
            } else if(phase==11 && first.level().dimension().equals(PrisonContent.DIMENSION)) {
                first.endArrangement();origin();request("prison exit","returning",false);
                status("returning",true);next(12);
            } else if(phase==12 && first.serverLevel()==server.overworld()) {
                returned();status("idle",false);
                request("skyweave prison enter court -140 73 -171","entering",true);
                check(PrisonServer.returnStatus(first).pending(),"server-stop-requested-with-real-pending-trip");
                first.drain();stoppingId=cancelLink().substring("skyweave prison cancel ".length());
                UUID.fromString(stoppingId);
                finished=true;stopProof=true;write();server.halt(false);
            }
        } catch(Throwable error) {
            error.printStackTrace();report.addProperty("error",error.toString());stop(false);
        }
    }
    private void stop(boolean passed) {
        if(finished)return;finished=true;
        for(var actor:new JourneyPlayer[]{first,second})if(actor!=null) {
            report.addProperty(actor.getScoreboardName(),actor.serverLevel().dimension().location()+" "+actor.position()+" "+actor.feedback());
            try{actor.logOut();}catch(Throwable error){report.addProperty("logoutError",error.toString());passed=false;}
        }
        var status=first==null?null:PrisonServer.returnStatus(first);
        report.addProperty("pendingAfterLogout",status!=null && status.pending());
        report.addProperty("remainingPlayers",server.getPlayerCount());
        report.addProperty("passed",passed && server.getPlayerCount()==0 && status!=null && status.activeTrips()==0);
        if(admitted)write();server.halt(false);
    }
    private void write() {
        report.addProperty("phase",phase);report.addProperty("ticks",ticks);
        try{Files.writeString(output.resolve("prison-lifecycle.json"),report.toString());}
        catch(java.io.IOException error){throw new java.io.UncheckedIOException(error);}
    }
}
