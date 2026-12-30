/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.*;
import design.inherent.skyweavecompat.probe.mixin.spatial.JourneyChunkView;
import design.inherent.skyweaveprison.*;
import design.inherent.skyweaveprison.state.*;
import design.inherent.skyweaveprison.world.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Closed-world preparation is separate from an unassisted fresh-process return.
 * Never grants facts, requests an Overworld chunk, or calls a transfer helper. */
final class PrisonColdProbe {
    private final Path output=Path.of(System.getProperty("neighbors.probe.prisonCold"));
    private static final Gson JSON=new Gson();
    private final JsonObject report=new JsonObject();
    private final JsonArray checks=new JsonArray(), trace=new JsonArray();
    private MinecraftServer server;
    private ServerLevel prison;
    private JourneyPlayer first,second;
    private BlockPos exit,approach,landing;
    private boolean admitted,finished,contact,priorCompleted,measure,held,twin,cancelTwin;
    private final JsonArray peerTrace=new JsonArray();
    private int firstReplyStart,peerPendingStarted=-1;
    private long peerDeadline=Long.MIN_VALUE;
    private net.minecraft.world.phys.Vec3 twinLanding;
    private static final net.minecraft.server.level.TicketType<UUID> CONTROL_TICKET=
            net.minecraft.server.level.TicketType.create("prison_cold_measure",UUID::compareTo,820);
    private final UUID controlId=UUID.randomUUID();
    private final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("prison-cold-measure").factory());
    private java.util.concurrent.CompletableFuture<Void> full;
    private PrisonGenerationWatch loadWatch;
    private long loadingBegan;
    private final JsonArray generationSamples=new JsonArray();
    private String mode;
    private int tick,phase,since,preparationTicks=100;
    private long began;
    private final Set<Long> initiallyResident=new HashSet<>();
    private final Set<Long> checkedCenters=new HashSet<>();
    private MainIslands.Main main;

    PrisonColdProbe() {
        report.addProperty("passed",false);
        report.addProperty("actualServerStopped",false);
        report.addProperty("pid",ProcessHandle.current().pid());
        report.add("checks",checks); report.add("trace",trace);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event)->server=event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event)->step(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event)->{
            if (event.getServer()==server && admitted) {
                report.addProperty("actualServerStopped",true); write();
            }
        });
    }

    private void check(boolean ok,String name) {
        if (!ok) throw new IllegalStateException(name);
        checks.add(name);
    }
    private void next() { phase++; since=tick; }
    private static JsonObject object(Path path) throws Exception {
        if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>4096)
            throw new IllegalStateException("Missing or oversized fixture input: "+path);
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
    private void start() throws Exception {
        check(output.isAbsolute() && Files.isDirectory(output,LinkOption.NOFOLLOW_LINKS),"absolute-output");
        try (var files=Files.list(output)) { check(files.findAny().isEmpty(),"empty-output"); }
        admitted=true; began=System.nanoTime();
        var owner=object(server.getFile("prison-cold-fixture.json"));
        var prior=object(server.getFile("prison-journey-expected.json"));
        preparationTicks=owner.has("preparationTicks") ? owner.get("preparationTicks").getAsInt() : 100;
        check(preparationTicks==100 || preparationTicks==600,"declared-preparation-window");
        report.addProperty("preparationTicks",preparationTicks);
        mode=owner.get("mode").getAsString(); measure=mode.equals("measure");
        twin=mode.equals("cancel-pair") || mode.equals("double-pair");cancelTwin=mode.equals("cancel-pair");
        contact=mode.equals("contact") || measure || twin;
        if(twin){check(owner.get("history").getAsString().equals("prior-completed-return"),"pair-owned-history");report.add("peerTrace",peerTrace);}
        String history=owner.get("history").getAsString();
        priorCompleted=history.equals("prior-completed-return");
        check(priorCompleted || history.equals("cancel-before-save"),"explicit-closed-history");
        check((contact || mode.equals("park")) && owner.get("owner").getAsString().equals("prison-cold")
                && server.getWorldData().getLevelName().equals("prison-journey") && server.getPlayerCount()==0,
                "owned-closed-world");
        report.addProperty("session",UUID.fromString(owner.get("session").getAsString()).toString());
        report.addProperty("mode",mode);
        report.addProperty("assistedGenerationControl",measure);
        if(measure) report.add("generationSamples",generationSamples);
        for (String id:List.of("skyweave_compat","skyweave_prison")) {
            var actual=net.neoforged.fml.ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString();
            check(actual.equals(owner.get(id).getAsString()),"cohort-"+id); report.addProperty(id,actual);
        }
        boolean async=Boolean.getBoolean("neighbors.probe.prisonAsyncOwnership");
        check(async==Set.of("0.2.2-prison-dev.3","0.2.2-prison-dev.4","0.2.2-prison-dev.5","0.2.2-prison-dev.6","0.2.2-prison-dev.7","0.2.2-prison-dev.8","0.2.2-prison-dev.9","0.2.2-prison-dev.10","0.2.2-prison-dev.12","0.2.2-prison-dev.13","0.2.2-prison-dev.14","0.2.2-prison-dev.23","0.2.2-prison-dev.24","0.2.2-prison-dev.25","0.2.2-prison-dev.27").contains(owner.get("skyweave_prison").getAsString()),
                "exact-ownership-witness-cohort");
        report.addProperty("asyncOwnership",async);
        prison=Objects.requireNonNull(server.getLevel(PrisonContent.DIMENSION));
        var generator=(SpatialPrisonGenerator)prison.getChunkSource().getGenerator();
        var ledger=PrisonData.get(server).ledger();
        exit=BlockPos.of(prior.get("exit").getAsLong()); approach=exit.east(2);
        landing=BlockPos.of(owner.get("referenceLanding").getAsLong());
        check(prior.has("landing")==priorCompleted
                && (!priorCompleted || prior.get("landing").getAsLong()==landing.asLong()),
                "reference-landing-provenance");
        check(ledger.world().toString().equals(prior.get("world").getAsString())
                && generator.providerIdentity().equals(prior.get("profile").getAsString()),"same-world-profile");
        main=Objects.requireNonNull(generator.mainAt(exit));
        var island=new NodeLedger.Island(generator.providerIdentity(),main.key());
        UUID a=UUID.fromString(prior.get("first").getAsString()),b=UUID.fromString(prior.get("second").getAsString());
        check(ledger.eligible(a,island)
                && ledger.earned(b,island,NodeLedger.Fact.VISIT)
                && ledger.earned(b,island,NodeLedger.Fact.DISCOVERY)==priorCompleted,
                "existing-personal-eligibility");
        report.addProperty("world",ledger.world().toString()); report.addProperty("profile",generator.providerIdentity());
        report.addProperty("exit",exit.toShortString()); report.addProperty("previousLanding",landing.toShortString());
        report.addProperty("history",history);
        if (contact) check(absent(),"destination-absent-before-login");
        first=JourneyPlayer.login(server,"PrisonVisit",a);
        second=JourneyPlayer.login(server,"PrisonDiscover",b);
        first.endArrangement(); second.endArrangement();
        first.verifyGear(17);second.verifyGear(31);
        if (contact) {
            check(first.serverLevel()==prison && second.serverLevel()==prison
                    && first.blockPosition().equals(approach.east())
                    && second.blockPosition().equals(approach.south()),"both-saved-away-from-exit");
            check(absent(),"destination-absent-after-prison-login");
        } else {
            check(second.serverLevel()==server.overworld()
                    && first.serverLevel()==(priorCompleted ? server.overworld() : prison),"history-specific-saved-actors");
            if(priorCompleted) first.arrange(prior.get("entry").getAsString());
        }
        next();
    }
    private boolean absent() {
        var cache=server.overworld().getChunkSource();
        for(int x=(landing.getX()>>4)-1;x<=(landing.getX()>>4)+1;x++)
            for(int z=(landing.getZ()>>4)-1;z<=(landing.getZ()>>4)+1;z++)
                if(cache.getChunkNow(x,z)!=null
                        || ((JourneyChunkView)cache).skyweave$journeyHolder(ChunkPos.asLong(x,z))!=null) return false;
        return true;
    }
    private void park(JourneyPlayer actor,BlockPos target) {
        actor.endArrangement();actor.setNoGravity(false);
        check(prison.getBlockState(target.below()).isCollisionShapeFullBlock(prison,target.below()),"park-supported");
        actor.walkTo(target);
        check(prison.noCollision(actor),"park-clear");
    }
    private void sample() {
        var status=PrisonServer.returnStatus(first);
        if(status.search()!=null) for(var center:status.search().centers()) {
            long key=ChunkPos.asLong(center.x()>>4,center.z()>>4);
            if(checkedCenters.add(key)) {
                for(int x=(center.x()>>4)-1;x<=(center.x()>>4)+1;x++)
                    for(int z=(center.z()>>4)-1;z<=(center.z()>>4)+1;z++)
                        check(!initiallyResident.contains(ChunkPos.asLong(x,z)),"actual-request-ring-initially-absent");
            }
        }
        var row=JSON.toJsonTree(status).getAsJsonObject();
        row.addProperty("observedNanos",System.nanoTime());
        row.addProperty("tick",tick);row.addProperty("elapsedMillis",(System.nanoTime()-began)/1_000_000);
        row.addProperty("dimension",first.serverLevel().dimension().location().toString());
        row.addProperty("position",first.position().toString());
        trace.add(row);
    }
    private void step(MinecraftServer current) {
        if (server==null || current!=server || finished) return;
        tick++;
        try {
            if (phase==0) { start(); return; }
            first.drain();second.drain();
            if (tick>1100) throw new IllegalStateException("Cold fixture deadline, phase "+phase);
            if (!contact) {
                if(phase==1 && first.serverLevel()==prison) {
                    check(first.blockPosition().equals(approach),"first-native-entry");
                    park(first,approach.east());
                    second.arrange("skyweave prison enter court "+exit.getX()+" "+exit.getY()+" "+exit.getZ()); next();
                } else if(phase==2 && second.serverLevel()==prison) {
                    check(second.blockPosition().equals(approach),"second-native-entry");
                    park(second,approach.south()); next();
                } else if(phase==3 && tick-since>=20) {
                    check(first.blockPosition().equals(approach.east()) && second.blockPosition().equals(approach.south())
                            && !PrisonServer.returnStatus(first).pending() && !PrisonServer.returnStatus(second).pending(),
                            "saved-actors-in-prison-no-trips");
                    stop(true);
                }
            } else if(phase==1 && tick-since>=20) {
                check(absent(),"destination-still-absent-at-contact");
                // Snapshot only existing cache entries/holders across the accepted
                // island bounds. Later compare the actual chosen/requested area,
                // rather than assuming the previous landing will be selected.
                long scan=System.nanoTime();
                var cache=server.overworld().getChunkSource();
                var resident=new JsonArray();
                for(int x=(main.minX()>>4)-1;x<=(main.maxX()>>4)+1;x++)
                    for(int z=(main.minZ()>>4)-1;z<=(main.maxZ()>>4)+1;z++) {
                        long key=ChunkPos.asLong(x,z);
                        if(cache.getChunkNow(x,z)!=null || ((JourneyChunkView)cache).skyweave$journeyHolder(key)!=null) {
                            initiallyResident.add(key); resident.add(x+","+z);
                        }
                    }
                report.add("initiallyResident",resident);
                report.addProperty("initialScanNanos",System.nanoTime()-scan);
                check(server.getPlayerList().getPlayers().stream().allMatch(p->p.serverLevel()==prison),"no-destination-player");
                if(measure) {
                    var chunk=new ChunkPos(landing);
                    loadingBegan=System.nanoTime();
                    loadWatch=new PrisonGenerationWatch(server.overworld(),chunk,1,report);
                    held=true;
                    server.overworld().getChunkSource().addRegionTicket(CONTROL_TICKET,chunk,1,controlId);
                    full=PrisonChunkRequest.full(server.overworld(),chunk,worker,()->held);
                    phase=4;since=tick;
                } else {
                    firstReplyStart=first.privateReplies().size();
                    if(twin) walkInExit(first,.31);else first.walkTo(exit);
                    next();sample();
                }
            } else if(phase==4) {
                var row=new JsonObject();
                row.addProperty("tick",tick);row.addProperty("elapsedMillis",(System.nanoTime()-loadingBegan)/1_000_000);
                row.addProperty("future",full.state().name());
                PrisonJourneySetup.observeCenter(row,(JourneyChunkView)server.overworld().getChunkSource(),new ChunkPos(landing),true);
                generationSamples.add(row);
                if(tick-since==1 || (tick-since)%20==0 || full.isDone())loadWatch.sample(server.getTickCount());
                if(full.isCompletedExceptionally()) full.getNow(null);
                if(full.isDone() && server.overworld().getChunkSource().getChunkNow(landing.getX()>>4,landing.getZ()>>4)!=null
                        && server.overworld().areEntitiesLoaded(new ChunkPos(landing).toLong())) {
                    report.addProperty("generationReadyMillis",(System.nanoTime()-loadingBegan)/1_000_000);
                    check(held,"observer-only-ticket-still-owned");
                    first.walkTo(exit);phase=2;since=tick;sample();
                } else if(tick-since>=800) throw new IllegalStateException("Observer generation control did not become ready");
            } else if(twin && phase>=2) {
                sample();pairStep();
            } else if(phase==2) {
                sample();
                if (first.serverLevel()==server.overworld()) {
                    check(first.count("arrived")==1 && second.serverLevel()==prison,"single-personal-return");
                    check(!initiallyResident.contains(first.chunkPosition().toLong()) && !checkedCenters.isEmpty(),
                            "actual-landing-initially-absent");
                    check(server.overworld().noCollision(first)
                            && !server.overworld().getBlockState(first.blockPosition().below()).getCollisionShape(server.overworld(),first.blockPosition().below()).isEmpty(),
                            "native-safe-landing");
                    first.verifyGear(17);second.verifyGear(31);next();
                } else if(tick-since>preparationTicks+20) throw new IllegalStateException("Unassisted cold contact did not return: "+PrisonServer.returnStatus(first));
            } else if(phase==3 && tick-since>=10) stop(true);
        } catch(Throwable failure) {
            failure.printStackTrace();report.addProperty("error",failure.toString());stop(false);
        }
    }
    private void walkInExit(JourneyPlayer actor,double offset) {
        actor.endArrangement();
        var target=net.minecraft.world.phys.Vec3.atBottomCenterOf(exit).add(offset,0,0);
        var delta=target.subtract(actor.position());
        check(Math.abs(delta.y)<.001 && delta.horizontalDistance()<=3.1,"short-native-pair-approach");
        actor.move(net.minecraft.world.entity.MoverType.SELF,delta);
        check(actor.blockPosition().equals(exit),"pair-actor-in-white-exit");
    }
    private String ownCancel() {
        var messages=first.privateReplies().subList(firstReplyStart,first.privateReplies().size());
        var pending=messages.stream().filter(c->c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                && text.getKey().equals("skyweave_prison.travel.preparing")).toList();
        check(pending.size()==1,"one-current-A-preparation");
        var message=pending.getFirst();
        var link=message.getSiblings().getLast().getStyle().getClickEvent();
        check(link!=null && link.getAction()==net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND
                && link.getValue().startsWith("/skyweave prison cancel "),"own-current-A-cancel");
        UUID.fromString(link.getValue().substring("/skyweave prison cancel ".length()));
        return link.getValue().substring(1);
    }
    private void pairStep() throws Exception {
        var a=PrisonServer.returnStatus(first);var b=PrisonServer.returnStatus(second);
        var row=JSON.toJsonTree(b).getAsJsonObject();
        row.addProperty("tick",tick);row.addProperty("observedNanos",System.nanoTime());
        row.addProperty("elapsedMillis",(System.nanoTime()-began)/1_000_000);
        row.addProperty("dimension",second.serverLevel().dimension().location().toString());peerTrace.add(row);
        if(b.pending()) {
            if(peerPendingStarted<0) {
                peerPendingStarted=tick;peerDeadline=tick+b.ticksLeft();
                check(b.ticksLeft()==preparationTicks,"B-declared-initial-budget");
            }
            check(tick+b.ticksLeft()==peerDeadline,"B-budget-never-reset-or-spent-by-A");
        }
        if(phase==2 && a.ownershipStage().equals("running")) {
            check(a.pending() && !b.pending(),"A-running-before-B-admission");
            walkInExit(second,-.31);phase=5;since=tick;
            report.addProperty("B-contactNanos",System.nanoTime());
        } else if(phase==5 && b.pending() && (b.previewStage().equals("queued") || b.ownershipStage().equals("queued"))) {
            check(a.pending(),"both-overlapping-live-requests");
            report.addProperty("overlapNanos",System.nanoTime());
            if(cancelTwin) {
                String command=ownCancel();
                check(server.getCommands().getDispatcher().execute(command,first.createCommandSourceStack())==1,"A-own-cancel-accepted");
                first.drain();second.drain();
                check(!PrisonServer.returnStatus(first).pending() && PrisonServer.returnStatus(second).pending(),
                        "A-cancel-leaves-B-request");
                report.addProperty("cancelNanos",System.nanoTime());
                check(server.getCommands().getDispatcher().execute(command,second.createCommandSourceStack())==0,
                        "A-cancel-identity-cannot-spend-B");
            }
            phase=6;since=tick;
        } else if(phase==6) {
            if(cancelTwin)check(first.serverLevel()==prison && first.count("arrived")==0
                    && first.count("cancelled")==1,"retired-A-never-arrives-or-rearms");
            else if(first.serverLevel()==server.overworld()) {
                if(twinLanding==null)twinLanding=first.position();
                check(first.count("arrived")==1,"A-arrived-once");
            }
            if(second.serverLevel()==server.overworld() && (cancelTwin || first.serverLevel()==server.overworld())) {
                check(second.count("arrived")==1 && second.count("cancelled")==0
                        && !b.pending(),"B-completes-after-overlap");
                check(server.overworld().noCollision(second),"B-live-safe-landing");
                if(!cancelTwin)check(!first.getBoundingBox().intersects(second.getBoundingBox())
                        && first.position().distanceToSqr(twinLanding)<.001,"two-arrivals-never-share-an-occupied-landing");
                first.verifyGear(17);second.verifyGear(31);phase=7;since=tick;
            } else if(tick-since>preparationTicks+20)throw new IllegalStateException("Overlapping B did not complete");
        } else if(phase==7 && tick-since>=10) {
            if(cancelTwin)check(first.serverLevel()==prison && first.count("arrived")==0
                    && !a.pending(),"late-A-result-has-no-authority");
            check(peerPendingStarted>=0,"B-really-held-a-pending-request");stop(true);
        }
    }

    private void stop(boolean passed) {
        if(finished)return;
        finished=true;
        if(held) {
            held=false;
            server.overworld().getChunkSource().removeRegionTicket(CONTROL_TICKET,new ChunkPos(landing),1,controlId);
            report.addProperty("observerTicketReleased",true);
        }
        worker.shutdownNow();
        if(loadWatch!=null) { loadWatch.sample(server.getTickCount());loadWatch.close(); }
        for(var actor:new JourneyPlayer[]{first,second}) if(actor!=null) {
            report.addProperty(actor.getScoreboardName(),actor.serverLevel().dimension().location()+" "+actor.position()+" "+actor.feedback());
            try { actor.logOut(); } catch(Throwable error) { report.addProperty("logoutError",error.toString());passed=false; }
        }
        report.addProperty("passed",passed && server.getPlayerCount()==0);
        if(admitted)write();
        server.halt(false);
    }
    private void write() {
        report.add("landingCosts",PrisonLandingCosts.snapshot());
        report.addProperty("ticks",tick);
        try { Files.writeString(output.resolve("prison-cold.json"),report.toString()); }
        catch(java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
    }
}
