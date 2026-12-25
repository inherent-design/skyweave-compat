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
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static design.inherent.skyweaveprison.state.NodeLedger.Fact.*;

/** Two survival actors use the actual travel commands, tick detector, saved data
 * and dimension transition. Never calls an earn, discovery or transfer helper. */
final class PrisonJourneyProbe {
    private enum Phase {
        SPAWN_VISIT, SPAWN_ENTRY, BESIDE, CANCEL_PENDING, CANCEL_HELD, CANCEL_RELEASE, SPAWN_RETURN, SPAWN_TIMEOUT, SPAWN_LANDED,
        LEAD_HELD, LEAD_CLEAR, LEAD_PENDING, LEAD_CANCELLED, LEAD_DONE,
        RETRY_RELEASE, RETRY_RETURN, RETRY_LANDED,
        START, STAGE, ACTIONS, LISTING, VISIT, FIRST_ENTRY, BLOCKED_ENTRY, ENTRY_RACE, TRAVEL_RACE,
        REFUSAL, SECOND_ENTRY, VETO, LEAVE, CORRECTION,
        RETRY, ARRIVAL, REOPEN, RECOVERY, DISCOVERY_FIRST, RETURN, LANDING_RACE, OCCUPIED_HOLD, STEP_OUT, SETTLE,
        DISCOVERY_SAVE, DISCOVERY_REOPEN, HELD, REARM, HELD_AGAIN, RELEASE, SPAWN_RECOVERY, HOME
    }

    private static final int MARKER_BYTE_LIMIT=4096;
    private final Path output;
    private final String fixture;
    private final boolean actions, discovery;
    private PrisonDiscoveryWatch watch;
    private PrisonRoomReview directory;
    private BlockPos origin;
    private net.minecraft.nbt.CompoundTag discovered;
    private CourtNetwork.Socket socket;
    private PrisonActionProbe workshop;
    private JsonObject actionOwner;
    private final JsonObject report=new JsonObject();
    private final JsonArray trace=new JsonArray(), checks=new JsonArray();
    private MinecraftServer server;
    private ServerLevel prison;
    private SpatialPrisonGenerator generator;
    private NodeLedger ledger;
    private NodeLedger.Island island;
    private MainIslands.Main main;
    private JourneyPlayer first, second;
    private PrisonJourneySetup setup;
    private final boolean traceArrival=Boolean.getBoolean("neighbors.probe.prisonJourney.arrivalTrace");
    private PrisonGenerationWatch arrivalWatch;
    private final List<PrisonTaskRelease> taskReleases = new ArrayList<>(2);
    private int observedAreas;
    private UUID visitorId, discovererId;
    private final JsonArray milestones=new JsonArray();
    private final JsonArray preparation=new JsonArray();
    private boolean recontact;
    private boolean previewRecontact;
    private JsonObject retry;
    private final JsonArray retryTicks=new JsonArray(),retryObservations=new JsonArray();
    private long began;
    private BlockPos exit, landing, approach, waiting;
    private int preparationTicks=100;
    private int returnHeight, entryEvents, refusedEntries, recoveries, landingEvents;
    private boolean landingRace, spawnStatus, firstTicket;
    private boolean crossingControl, nestedAttempt, lateOccupant;
    private int lateEvents;
    private int beforeRespawns, beforeCorrections;
    private int checkedCrossings;
    private int submitted, consumed;
    private final List<String> expectedReplies=new ArrayList<>();
    private Path expected;
    private String session, entry;
    private Phase phase=Phase.START;
    private final JsonArray observations=new JsonArray();
    private static final Gson JSON=new Gson();
    private int ticks, since, vetoes, corrections, transfers;
    private String invalidEvent;
    private boolean pinned;
    private boolean leadCheck;
    private net.minecraft.world.entity.vehicle.Boat boat;
    private boolean reader, finished, admitted;

    PrisonJourneyProbe(boolean actions) {
        this.actions=actions;
        discovery=!System.getProperty("neighbors.probe.prisonDiscovery","").isEmpty();
        fixture=actions ? "prison-actions" : discovery ? "prison-discovery" : "prison-journey";
        output=Path.of(System.getProperty(actions ? "neighbors.probe.prisonActions"
                : discovery ? "neighbors.probe.prisonDiscovery" : "neighbors.probe.prisonJourney"));
        if ((actions && discovery) || ((actions || discovery) && !System.getProperty("neighbors.probe.prisonJourney","").isEmpty()))
            throw new IllegalStateException("Select exactly one Prison observer");
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()
                || !System.getProperty("neighbors.probe.prisonSpatial","").isEmpty())
            throw new IllegalStateException("Journey requires an exclusive dedicated fixture");
        report.addProperty("passed",false);
        report.addProperty("actualServerStopped",false);
        report.addProperty("pid",ProcessHandle.current().pid());
        report.add("trace",trace);
        report.add("observations",observations);
        report.add("checks",checks);
        if (!actions) report.add("milestones",milestones);
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event)->{
            if (event.getServer()==server) {
                closeArrivalWatch();
                if (setup==null) return;
                try { releaseSetup(); }
                catch (Throwable failure) { error(failure); }
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event)->server=event.getServer());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,this::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL,true,this::teleport);
        if (actions) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,
                (net.neoforged.neoforge.event.entity.ProjectileImpactEvent event)->{
                    if (!finished && workshop!=null) workshop.impact(event);
                });
        if (discovery) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,this::travel);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event)->{
            if (event.getServer()==server && admitted) {
                if (!taskReleases.isEmpty()) {
                    var releases=new JsonArray();
                    for (var release : taskReleases) releases.add(release.atStop());
                    report.add("taskRelease",releases);
                }
                report.addProperty("actualServerStopped",true);
                write();
            }
        });
    }

    // Inside an approved native event, repeat the exact destination through
    // independent APIs. Even a second call with identical values must fail
    // before dismount, another travel event or any change of level.
    private void travel(EntityTravelToDimensionEvent event) {
        if (!crossingControl || finished || event.getEntity()!=first && event.getEntity()!=second) return;
        if (nestedAttempt) {
            invalidEvent="Nested crossing reached native travel";
            event.setCanceled(true);
            return;
        }
        if (lateOccupant && phase==Phase.TRAVEL_RACE) {
            try {
                if (reader || event.isCanceled() || event.getEntity()!=first || !first.hasPermissions(2)
                        || !event.getDimension().equals(prison.dimension()) || ++lateEvents!=1
                        || entryEvents!=2 || checkedCrossings!=1 || refusedEntries!=2
                        || first.serverLevel()!=server.overworld() || !first.blockPosition().equals(origin)
                        || second.serverLevel()!=prison || second.hasPermissions(2)
                        || !second.blockPosition().equals(exit.offset(1,0,0)))
                    throw new IllegalStateException("Unexpected native event");
                var travel=observe(first,"late-travel");
                travel.addProperty("to",event.getDimension().location().toString());
                travel.addProperty("cancelled",event.isCanceled());
                if (!destinationReady(travel,prison,approach) || PrisonServer.returnStatus(first).pending())
                    throw new IllegalStateException("Expected a retained floor and a retired request");
                observe(second,"late-before");
                second.walkTo(approach);
                observe(second,"late-occupant");
                // Deliberately allow the event. The post-hook check owns refusal.
            } catch (RuntimeException error) {
                invalidEvent="Late entry race failed: "+error;
                event.setCanceled(true);
            }
            return;
        }
        var actor=phase==Phase.FIRST_ENTRY ? second : first;
        var destination=reader ? server.overworld() : prison;
        var target=reader ? origin : approach;
        boolean expected=reader ? phase==Phase.SPAWN_RECOVERY && checkedCrossings==0
                : phase==Phase.FIRST_ENTRY && checkedCrossings==0 || phase==Phase.SECOND_ENTRY && checkedCrossings==1;
        if (!expected || event.isCanceled() || event.getEntity()!=actor || !actor.hasPermissions(2)
                || actor.serverLevel()!=(reader ? prison : server.overworld())
                || !event.getDimension().equals(destination.dimension())) {
            invalidEvent="Unexpected native travel in "+phase;
            event.setCanceled(true);
            return;
        }
        nestedAttempt=true;
        try {
            var row=observe(actor,"crossing-control");
            var from=actor.serverLevel();
            var position=actor.position();
            var at=Vec3.atBottomCenterOf(target);
            row.addProperty("to",destination.dimension().location().toString());
            row.addProperty("target",target.toShortString());
            var repeat=new DimensionTransition(destination,at,Vec3.ZERO,actor.getYRot(),actor.getXRot(),
                    DimensionTransition.DO_NOTHING);
            row.addProperty("repeatDenied",actor.changeDimension(repeat)==null);
            if (invalidEvent==null && row.get("repeatDenied").getAsBoolean()) {
                row.addProperty("directDenied",!actor.teleportTo(destination,at.x,at.y,at.z,
                        Set.of(),actor.getYRot(),actor.getXRot()));
                if (invalidEvent==null && row.get("directDenied").getAsBoolean()) {
                    actor.teleportTo(destination,at.x,at.y,at.z,actor.getYRot(),actor.getXRot());
                    row.addProperty("voidAttempted",true);
                }
            }
            row.addProperty("after",actor.serverLevel().dimension().location().toString());
            row.addProperty("afterPosition",actor.position().toString());
            if (invalidEvent!=null || !row.has("directDenied") || !row.get("directDenied").getAsBoolean()
                    || actor.serverLevel()!=from || !actor.position().equals(position) || actor.isRemoved()) {
                if (invalidEvent==null) invalidEvent="Reused crossing approval in "+phase;
                event.setCanceled(true);
                return;
            }
            checkedCrossings++;
        } finally {
            nestedAttempt=false;
        }
    }

    private void teleport(EntityTeleportEvent.TeleportCommand event) {
        var actor=reader && !spawnStatus ? second : first;
        if (finished || actions || actor==null) return;
        if (discovery && (event.getEntity()==first || event.getEntity()==second)
                && event.getEntity().level()==prison) {
            if (reader && phase==Phase.SPAWN_RECOVERY && event.getEntity()==first) {
                var state=PrisonServer.returnStatus(first);
                var row=observe(first,"spawn-recovery-event");
                row.addProperty("target",event.getTargetX()+" "+event.getTargetY()+" "+event.getTargetZ());
                if (++recoveries==1 && !event.isCanceled() && first.hasPermissions(2)
                        && first.blockPosition().equals(approach) && state!=null && state.pending()
                        && state.search()==null && state.contact().isEmpty() && state.readiness().equals("ready")
                        && state.destination().equals(origin.toShortString())
                        && event.getTargetX()==origin.getX()+.5 && event.getTargetY()==origin.getY()
                        && event.getTargetZ()==origin.getZ()+.5) return;
            }
            invalidEvent="Unvisited contact or incorrect recovery reached the transfer event";
            event.setCanceled(true);
            return;
        }
        if (event.getEntity()!=actor) return;
        if (!reader && (phase==Phase.BLOCKED_ENTRY || phase==Phase.ENTRY_RACE || phase==Phase.TRAVEL_RACE)) {
            boolean late=phase==Phase.TRAVEL_RACE;
            var status=PrisonServer.returnStatus(first);
            if (phase==Phase.BLOCKED_ENTRY || ++entryEvents!=(late ? 2 : 1) || event.isCanceled()
                    || first.serverLevel()!=server.overworld() || !first.hasPermissions(2)
                    || status==null || !status.pending() || !status.readiness().equals("ready")
                    || !status.destination().equals(approach.toShortString())
                    || event.getTargetX()!=approach.getX()+.5 || event.getTargetY()!=approach.getY()
                    || event.getTargetZ()!=approach.getZ()+.5) {
                invalidEvent="Unexpected entry event in "+phase;
                event.setCanceled(true);
                return;
            }
            var entryEvent=observe(first,late ? "late-command" : "entry-event");
            if ((landingRace || late) && !destinationReady(entryEvent,prison,approach)) {
                invalidEvent="Entry approved before terrain and entities were available";
                event.setCanceled(true);
                return;
            }
            if (late) return;
            observe(second,"before-occupying");
            // A different player walks onto the approved floor during the
            // event. Leave it uncancelled and let the server recheck the box.
            try {
                second.walkTo(approach);
                observe(second,"now-occupying");
            } catch (RuntimeException failure) {
                invalidEvent="Could not occupy the entry during the event: "+failure;
                event.setCanceled(true);
            }
            return;
        }
        if (actor.serverLevel()!=prison) return;
        if (reader && landingRace && (phase==Phase.OCCUPIED_HOLD || phase==Phase.STEP_OUT)) {
            invalidEvent="Unexpected retry before fresh contact";
            event.setCanceled(true);
            return;
        }
        if (spawnStatus && (!reader || (phase!=Phase.SPAWN_RETURN && phase!=Phase.RETRY_RETURN)
                || transfers!=0 || first.hasPermissions(2))) {
            invalidEvent="Unexpected spawn crossing in "+phase;
            event.setCanceled(true);
            return;
        }
        if (reader && phase!=Phase.SETTLE && phase!=Phase.LANDING_RACE && !spawnStatus) return;
        var hook=observe(actor,"teleport-event");
        hook.addProperty("target",event.getTargetX()+" "+event.getTargetY()+" "+event.getTargetZ());
        hook.addProperty("alreadyCancelled",event.isCanceled());
        var status=PrisonServer.returnStatus(actor);
        if (event.isCanceled() || !authorizedTarget(actor,status,event)) {
            invalidEvent="Missing native authorization at "+phase+" "+hook;
            event.setCanceled(true);
            return;
        }
        if ((landingRace || spawnStatus) && !destinationReady(hook,server.overworld(),
                BlockPos.containing(event.getTargetX(),event.getTargetY(),event.getTargetZ()))) {
            invalidEvent="Return approved before terrain and entities were available";
            event.setCanceled(true);
            return;
        }
        if (spawnStatus) {
            observeArrival(hook,status);
            if (arrivalWatch!=null) {
                arrivalWatch.sample(server.getTickCount());
                closeArrivalWatch();
            }
        }
        if (reader && phase==Phase.LANDING_RACE) {
            try {
                if (!landingRace || ++landingEvents!=1 || transfers!=0 || actor.hasPermissions(2)
                        || first.hasPermissions(2) || first.serverLevel()!=server.overworld()
                        || !first.blockPosition().equals(landing.atY(main.maxY()+20))
                        || !status.destination().equals(landing.toShortString()))
                    throw new IllegalStateException("Expected the clear writer landing before occupation");
                // Compare actual players in the standing box on either side
                // of the move. Leave the event untouched for the server recheck.
                var box=actor.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(landing));
                var before=server.overworld().getEntitiesOfClass(ServerPlayer.class,box);
                hook.addProperty("playersBefore",before.size());
                if (!before.isEmpty()) throw new IllegalStateException("Landing already occupied");
                var data=PrisonData.get(server);
                var saved=data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess());
                occupyLanding();
                var after=server.overworld().getEntitiesOfClass(ServerPlayer.class,box);
                hook.addProperty("playersAfter",after.size());
                check(after.size()==1 && after.getFirst()==first && !event.isCanceled()
                        && status.equals(PrisonServer.returnStatus(second))
                        && saved.equals(data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess())),
                        "visitor-occupied-approved-box-without-redirection");
            } catch (RuntimeException failure) {
                invalidEvent="Could not occupy approved landing: "+failure;
                event.setCanceled(true);
            }
            return;
        }
        if (reader) { transfers++; return; }
        switch (phase) {
            case VETO -> { vetoes++; event.setCanceled(true); }
            case CORRECTION -> {
                // The destination is unchanged but this correction invalidates
                // the pending trip. It must not rearm a held contact.
                corrections++;
                first.connection.teleport(first.getX(),first.getY(),first.getZ(),first.getYRot(),first.getXRot());
            }
            case ARRIVAL -> transfers++;
            default -> {}
        }
    }

    // Check the actual event target independently of the trip's diagnostic
    // string. Active simulation and a loaded entity store are distinct.
    private static boolean destinationReady(JsonObject event,ServerLevel level,BlockPos target) {
        int x=target.getX()>>4, z=target.getZ()>>4;
        boolean visible=level.getChunkSource().getChunkNow(x,z)!=null;
        boolean loaded=level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x,z));
        var state=new JsonObject();
        state.addProperty("dimension",level.dimension().location().toString());
        state.addProperty("feet",target.toShortString());
        state.addProperty("chunkX",x);
        state.addProperty("chunkZ",z);
        state.addProperty("visible",visible);
        state.addProperty("entitiesLoaded",loaded);
        state.addProperty("entityTicking",level.isPositionEntityTicking(target));
        event.add("destinationState",state);
        return visible && loaded;
    }

    private boolean authorizedTarget(JourneyPlayer actor,PrisonServer.ReturnStatus status,
                                     EntityTeleportEvent.TeleportCommand event) {
        if (status==null || !status.pending() || !status.outcome().equals("event")
                || !status.readiness().equals("ready") || status.ticksLeft()<0
                || !status.contact().equals(exit.toShortString()) || !actor.blockPosition().equals(exit)
                || !ledger.eligible(actor.getUUID(),island)) return false;
        var search=status.search();
        if (search==null || search.selected()==null || search.chunks()>4 || search.examined()>1024
                || search.maxBatchSize()>16 || search.previews()>24) return false;
        return search.selected().x()+.5==event.getTargetX() && search.feetY()==event.getTargetY()
                && search.selected().z()+.5==event.getTargetZ();
    }

    private void tick(ServerTickEvent.Post event) {
        if (finished || server!=event.getServer()) return;
        try {
            boolean returning=phase==Phase.SPAWN_RETURN || phase==Phase.RETRY_RETURN;
            int limit=returning ? Math.max(220,preparationTicks+20) : actions ? 400 : 220;
            if (++ticks>1600 || age()>(phase==Phase.STAGE ? PrisonJourneySetup.LIMIT_TICKS : limit)) throw new IllegalStateException("Timed out in "+phase);
            if (watch!=null) watch.sample();
            if (first!=null) first.drain();
            if (second!=null) second.drain();
            if (invalidEvent!=null) throw new IllegalStateException(invalidEvent);
            if (phase==Phase.STAGE) {
                if (server.getPlayerCount()!=0) throw new IllegalStateException("Player joined during setup");
                stage();
                return;
            }
            if (phase!=Phase.START && (server.getPlayerCount()!=2 || !first.isAlive() || !second.isAlive()))
                throw new IllegalStateException("Unexpected player set");
            if (phase==Phase.START) start();
            else if (spawnStatus) spawnStep();
            else if (actions) {
                if (workshop.step(age())) {
                    if (!reader) {
                        var saved=identity();
                        workshop.record(saved);
                        var marker=saved.toString();
                        int bytes=marker.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                        report.addProperty("expectedBytes",bytes);
                        check(bytes<=MARKER_BYTE_LIMIT,"readable-action-marker");
                        Files.writeString(expected,marker,StandardOpenOption.CREATE_NEW);
                    }
                    stop(true);
                }
            } else {
                if (directory!=null && (phase==Phase.LISTING || phase==Phase.DISCOVERY_REOPEN)
                        && directory.step(age(),first,second))
                    checks.add("three-read-only-directory-pages");
                if (age()==1 || age()%10==0) observe(reader ? second : first,"waiting");
                if (discovery && (reader || phase==Phase.DISCOVERY_SAVE)) discoveryStep();
                else if (reader) readStep();
                else writeStep();
            }
        } catch (Throwable failure) {
            error(failure);
            if (admitted) try {
                if (actions) {
                    if (workshop!=null) workshop.transaction("failure");
                } else {
                    if (first!=null) report.add("firstFailure",observe(first,"failure"));
                    if (second!=null) report.add("secondFailure",observe(second,"failure"));
                }
                write();
            } catch (Throwable diagnostic) { error(diagnostic); }
            stop(false);
        }
    }

    private static JsonObject object(Path at) throws Exception {
        if (!Files.isRegularFile(at,LinkOption.NOFOLLOW_LINKS) || Files.size(at)>MARKER_BYTE_LIMIT)
            throw new IllegalStateException("Missing or oversized fixture input "+at);
        return JsonParser.parseString(Files.readString(at)).getAsJsonObject();
    }

    private void start() throws Exception {
        if (!output.isAbsolute() || !Files.isDirectory(output,LinkOption.NOFOLLOW_LINKS))
            throw new IllegalStateException("Fresh absolute output directory required");
        try (var files=Files.list(output)) {
            if (files.findAny().isPresent()) throw new IllegalStateException("Output already occupied");
        }
        admitted=true;
        began=System.nanoTime();
        var owner=object(server.getFile(fixture+"-fixture.json"));
        session=UUID.fromString(owner.get("session").getAsString()).toString();
        preparationTicks=owner.has("preparationTicks") ? owner.get("preparationTicks").getAsInt() : 100;
        check(preparationTicks==100 || preparationTicks==600,"declared-preparation-window");
        report.addProperty("preparationTicks",preparationTicks);
        String mode=owner.get("mode").getAsString();
        reader=mode.equals("read");
        report.addProperty("mode",mode);
        report.addProperty("session",session);
        check((reader || mode.equals("write")) && owner.get("owner").getAsString().equals(fixture)
                && server.getWorldData().getLevelName().equals(fixture) && server.getPlayerCount()==0,
                "isolated-owned-world");
        for (String id:List.of("skyweave_compat","skyweave_prison")) {
            String actual=net.neoforged.fml.ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString();
            report.addProperty(id,actual);
            check(actual.equals(owner.get(id).getAsString()),"native-version-"+id);
        }
        prison=Objects.requireNonNull(server.getLevel(PrisonContent.DIMENSION));
        generator=(SpatialPrisonGenerator)prison.getChunkSource().getGenerator();
        check(prison.getSeed()==42 && generator.layoutRevision==3 && generator.furnished()
                && generator.islands()!=null,"seed-42-furnished-islands");
        ledger=PrisonData.get(server).ledger();
        var profile=PrisonServer.profile(prison);
        check(profile.equals(generator.providerIdentity()),"bound-generator-profile");
        report.addProperty("profile",profile);
        report.addProperty("world",ledger.world().toString());
        if (owner.has("returnHeight")) {
            returnHeight=owner.get("returnHeight").getAsInt();
            check(!actions && (returnHeight==49 || returnHeight==73 || returnHeight==97)
                    && owner.get("constructionVersion").getAsInt()>=6,"valid-journey-height");
            report.addProperty("returnHeight",returnHeight);
        }
        choose();
        pinned=!actions && owner.has("expectedSocket");
        report.addProperty("pinned",pinned);
        if (pinned || actions || returnHeight!=0) {
            int version=owner.has("constructionVersion") ? owner.get("constructionVersion").getAsInt() : 3;
            report.addProperty("constructionVersion",generator.profile.construction().orElseThrow().version());
            check(((version>=3 && version<=8) || (version==15 || version==17) && !actions) && generator.profile.construction().orElseThrow().version()==version,
                    version==3 ? "connected-construction-three" : version==4 ? "high-gallery-construction-four" :
                    version==5 ? "housing-construction-five" : version==6 ? "return-construction-six" :
                    version==7 ? "paired-construction-seven" : version==17 ? "stock-construction-seventeen" : version==15 ? "braced-construction-fifteen" : "wall-tank-construction-eight");
        }
        if (pinned) {
            check(exit.toShortString().equals(owner.get("expectedSocket").getAsString())
                    && entry.equals(owner.get("expectedEntry").getAsString()),"original-seed-42-socket");
        }
        if (discovery) {
            report.addProperty("scenario",fixture);
            check(pinned && returnHeight==97 && owner.has("expectedVisit")
                    && generator.profile.construction().orElseThrow().version()>=7,"pinned-discovery-control");
        }
        if (owner.has("roomDirectory")) {
            check(discovery && owner.get("roomDirectory").getAsJsonPrimitive().isBoolean()
                    && owner.get("roomDirectory").getAsBoolean()
                    && profile.equals(owner.get("expectedProfile").getAsString()),"pinned-directory-review");
            directory=new PrisonRoomReview(socket,generator,report);
        }
        crossingControl=owner.has("crossingControl");
        if (crossingControl) check(directory!=null && owner.get("crossingControl").getAsJsonPrimitive().isBoolean()
                && owner.get("crossingControl").getAsBoolean(),"pinned-crossing-control");
        lateOccupant=owner.has("lateOccupant");
        if (lateOccupant) check(crossingControl && new JsonPrimitive(true).equals(owner.get("lateOccupant")),
                "pinned-late-occupant");
        landingRace=owner.has("landingRace");
        if (landingRace) {
            check(owner.get("landingRace").getAsJsonPrimitive().isBoolean() && owner.get("landingRace").getAsBoolean()
                    && !discovery && pinned && returnHeight==73
                    && generator.profile.construction().orElseThrow().version()>=7
                    && profile.equals(owner.get("expectedProfile").getAsString())
                    && exit.equals(new BlockPos(-140,73,-171)) && main.x()==-1115 && main.z()==-1361
                    && Boolean.getBoolean("neighbors.probe.prisonJourney.stageTrace"),"signed-middle-island");
            report.addProperty("scenario","prison-landing-race");
            report.add("acceptedMain",JSON.toJsonTree(main));
        }
        spawnStatus=owner.has("spawnStatus");
        leadCheck=owner.has("boatLead");
        if (leadCheck) check(spawnStatus && !reader && !traceArrival
                && new JsonPrimitive(true).equals(owner.get("boatLead")), "explicit-boat-lead-writer");
        recontact=owner.has("recontact");
        if (recontact) check(reader && spawnStatus && traceArrival && new JsonPrimitive(true).equals(owner.get("recontact")),
                "explicit-recontact-reader");
        previewRecontact=owner.has("previewRecontact");
        if (previewRecontact)
            check(recontact && new JsonPrimitive(true).equals(owner.get("previewRecontact")),
                    "explicit-preview-recontact");
        if (traceArrival || owner.has("arrivalTrace"))
            check(traceArrival && spawnStatus && new JsonPrimitive(true).equals(owner.get("arrivalTrace"))
                    && !Boolean.getBoolean("neighbors.probe.prisonJourney.stageTrace"),"arrival-trace-only");
        if (spawnStatus) {
            check(!actions && !discovery && !landingRace && pinned && returnHeight==73
                    && owner.get("spawnStatus").getAsJsonPrimitive().isBoolean() && owner.get("spawnStatus").getAsBoolean()
                    && profile.equals(owner.get("expectedProfile").getAsString())
                    && generator.profile.construction().orElseThrow().version()>=7
                    && exit.equals(new BlockPos(-140,73,-171)) && main.x()==-1115 && main.y()==375 && main.z()==-1361
                    && main.key().equals(new MainIslands.Key(-1,-1,-8873030937532691034L)),
                    "signed-native-spawn-control");
            report.addProperty("scenario",leadCheck ? "prison-boat-lead" : "prison-spawn-status");
            report.addProperty("previewDispatch","on-miss");
            report.addProperty("previewSteps","operations-v1");
            report.addProperty("timeoutAdvice","private-v1");
            if (leadCheck) report.addProperty("boatLead","native-v1");
            else report.addProperty("cancelControl","personal-v1");
            report.add("preparation",preparation);
            report.add("acceptedMain",JSON.toJsonTree(main));
        }
        expected=server.getFile(fixture+"-expected.json");
        check(Files.exists(expected,LinkOption.NOFOLLOW_LINKS)==reader,"writer-or-owned-cold-reader");
        UUID a,b;
        var source=reader ? object(expected) : null;
        if (reader) {
            check(source.get("session").getAsString().equals(session)
                    && source.get("pid").getAsLong()!=ProcessHandle.current().pid()
                    && source.get("world").getAsString().equals(ledger.world().toString())
                    && source.get("profile").getAsString().equals(profile)
                    && source.get("exit").getAsLong()==exit.asLong(),"matching-writer-new-process");
            a=UUID.fromString(source.get("first").getAsString());
            b=UUID.fromString(source.get("second").getAsString());
            if (!actions) {
                if (returnHeight!=0 || source.has("entry"))
                    check(source.get("entry").getAsString().equals(entry)
                            && source.get("waiting").getAsLong()==waiting.asLong(),"same-chamber-approach");
                if (spawnStatus) {
                    if (source.has("arrivalTrace")!=traceArrival
                            || traceArrival && !new JsonPrimitive(true).equals(source.get("arrivalTrace")))
                        throw new IllegalStateException("Mismatched arrival trace");
                    check("prison-spawn-status".equals(source.get("scenario").getAsString()) && !source.has("landing")
                            && report.get("previewDispatch").equals(source.get("previewDispatch"))
                            && report.get("previewSteps").equals(source.get("previewSteps"))
                            && report.get("timeoutAdvice").equals(source.get("timeoutAdvice"))
                            && report.get("cancelControl").equals(source.get("cancelControl"))
                            && report.get("acceptedMain").equals(source.get("acceptedMain"))
                            && source.get("approach").getAsLong()==approach.asLong()
                            && ledger.eligible(a,island) && ledger.earned(b,island,VISIT)
                            && !ledger.earned(b,island,DISCOVERY),"spawn-facts-before-login");
                } else if (discovery) {
                    if (source.has("roomDirectory")!=(directory!=null)
                            || directory!=null && !source.get("roomDirectory").getAsBoolean())
                        throw new IllegalStateException("Mismatched directory review");
                    if (source.has("crossingControl")!=crossingControl
                            || crossingControl && !source.get("crossingControl").getAsBoolean())
                        throw new IllegalStateException("Mismatched crossing control");
                    if (source.has("lateOccupant")!=lateOccupant
                            || lateOccupant && !new JsonPrimitive(true).equals(source.get("lateOccupant")))
                        throw new IllegalStateException("Mismatched late occupant control");
                    origin=BlockPos.of(source.get("spawn").getAsLong());
                    report.addProperty("spawnOrigin",origin.toShortString());
                    check(fixture.equals(source.get("scenario").getAsString()) && !source.has("landing")
                            && approach.asLong()==source.get("approach").getAsLong()
                            && !ledger.earned(a,island,VISIT) && !ledger.earned(b,island,VISIT)
                            && !ledger.earned(a,island,DISCOVERY) && ledger.earned(b,island,DISCOVERY),
                            "only-second-discovered-before-login");
                } else {
                    if (landingRace || source.has("scenario"))
                        check(landingRace && "prison-landing-race".equals(source.get("scenario").getAsString())
                                && report.get("acceptedMain").equals(source.get("acceptedMain")),
                                "same-signed-landing-race");
                    landing=BlockPos.of(source.get("landing").getAsLong());
                    check(ledger.eligible(a,island) && ledger.earned(b,island,DISCOVERY)
                            && !ledger.earned(b,island,VISIT) && !ledger.eligible(b,island),"independent-cold-records-before-login");
                }
            }
        } else {
            var directory=server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
            if (Files.exists(directory)) try (var files=Files.list(directory)) {
                check(files.findAny().isEmpty(),"empty-player-directory");
            }
            check(ledger.nodes().isEmpty() && ledger.visits().isEmpty() && ledger.personal().isEmpty(),"unused-writer-ledger");
            a=UUID.randomUUID();
            b=UUID.randomUUID();
        }
        check(!a.equals(b),"distinct-actors");
        report.addProperty("first",a.toString());
        report.addProperty("second",b.toString());
        visitorId=a;
        discovererId=b;
        if (spawnStatus) {
            check(!Boolean.getBoolean("neighbors.probe.prisonJourney.stageTrace") && !owner.has("expectedVisit"),
                    "native-spawn-without-staging");
            login();
            if (reader) next(Phase.BESIDE);
            else {
                first.equipAtSpawn(17);
                second.equipAtSpawn(31);
                checkCourtCommand();
                next(Phase.SPAWN_VISIT);
            }
            return;
        }
        if (!actions) {
            report.addProperty("visitPosition",above(20).toShortString());
            report.addProperty("overflightPosition",above(100).toShortString());
            if (owner.has("expectedVisit")) check(above(20).toShortString().equals(owner.get("expectedVisit").getAsString()),
                    "original-visit-position");
        }
        if (discovery) {
            watch=new PrisonDiscoveryWatch(server,above(20),ledger,island,a,b,report);
            watch.sample();
            login();
            if (reader) {
                if (directory!=null) checkCourtCommand();
                next(Phase.DISCOVERY_REOPEN);
            }
            else {
                first.equipAtSpawn(17);
                second.equipAtSpawn(31);
                gear();
                checkCourtCommand();
                next(Phase.LISTING);
            }
            return;
        }
        if(actions && !reader && owner.has("prepareActions")) {
            check(owner.get("prepareActions").isJsonPrimitive()
                    && owner.get("prepareActions").getAsJsonPrimitive().isBoolean()
                    && owner.get("prepareActions").getAsBoolean(),"explicit-actions-setup");
            actionOwner=owner;
            setup=new PrisonJourneySetup(prison,UUID.fromString(session),exit,exit.above(80),report);
            report.addProperty("setupPurpose","native-interaction-environment-only");
            report.addProperty("setupDimension",prison.dimension().location().toString());
            next(Phase.STAGE);setup.acquire();return;
        }
        if (!actions && !reader) {
            setup=new PrisonJourneySetup(server.overworld(),UUID.fromString(session),above(20),above(100),report);
            next(Phase.STAGE);
            milestone("request-setup");
            setup.acquire();
            milestone("ticket-held");
            return;
        }
        login();
        if (actions) {
            workshop=new PrisonActionProbe(prison,socket,first,second,entry,report,source,owner,replacement->first=replacement);
            next(Phase.ACTIONS);
        } else next(Phase.REOPEN);
    }

    private void login() {
        milestone("login-visitor");
        first=JourneyPlayer.login(server,"PrisonVisit",visitorId);
        milestone("login-discoverer");
        second=JourneyPlayer.login(server,"PrisonDiscover",discovererId);
        check(first.connection.hasChannel(PrisonChannel.TYPE) && second.connection.hasChannel(PrisonChannel.TYPE),
                "both-native-mock-channels");
        if (pinned || returnHeight!=0) check(PrisonServer.returnStatus(first).policy().equals(new LandingPolicy(3,64)),
                "pack-landing-policy");
    }

    private void stage() throws Exception {
        if (!setup.ready()) {
            if (age()==1 || age()%10==0) write();
            return;
        }
        try {
            if(actions) {
                check(actionOwner!=null && ledger.nodes().isEmpty() && ledger.visits().isEmpty()
                        && ledger.personal().isEmpty(),"actions-setup-without-player-progress");
                login();
                workshop=new PrisonActionProbe(prison,socket,first,second,entry,report,null,actionOwner,replacement->first=replacement);
                next(Phase.ACTIONS);return;
            }
            milestone("setup-ready");
            check(ledger.nodes().isEmpty() && ledger.visits().isEmpty() && ledger.personal().isEmpty()
                    && generator.providerIdentity().equals(report.get("profile").getAsString())
                    && main.equals(generator.mainAt(exit)),"no-setup-progress-or-owner-change");
            login();
            milestone("position-visitor");
            first.prepare(above(20),17);
            milestone("position-discoverer");
            second.prepare(above(100),31);
            first.endArrangement();
            second.endArrangement();
            check(first.blockPosition().equals(above(20)) && second.blockPosition().equals(above(100))
                    && !ledger.earned(visitorId,island,VISIT) && !ledger.earned(discovererId,island,VISIT)
                    && !ledger.earned(visitorId,island,DISCOVERY) && !ledger.earned(discovererId,island,DISCOVERY),
                    "staged-positions-without-credit");
            gear();
            milestone("both-positioned");
        } finally {
            releaseSetup();
        }
        if (returnHeight!=0) checkCourtCommand();
        next(Phase.VISIT);
    }

    private void releaseSetup() {
        if (setup==null) return;
        setup.close();
        setup=null;
        milestone("ticket-released");
    }

    // Record the last boundary crossed even if the native watchdog stops a call.
    private void milestone(String name) {
        if (actions) return;
        var row=new JsonObject();
        row.addProperty("name",name);
        row.addProperty("tick",ticks);
        row.addProperty("serverTick",server.getTickCount());
        row.addProperty("elapsedMs",(System.nanoTime()-began)/1_000_000L);
        row.addProperty("players",server.getPlayerCount());
        if (first!=null) row.addProperty("visitor",first.blockPosition().toShortString());
        if (second!=null) row.addProperty("discoverer",second.blockPosition().toShortString());
        milestones.add(row);
        write();
    }

    private static String command(BlockPos pos) {
        return "skyweave prison enter court "+pos.getX()+" "+pos.getY()+" "+pos.getZ();
    }

    private void checkCourtCommand() throws Exception {
        var dispatcher=server.getCommands().getDispatcher();
        var ordinary=first.createCommandSourceStack();
        var data=PrisonData.get(server);
        var before=data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess());
        check(!ordinary.hasPermission(2) && denied(entry,ordinary),
                "court-entry-requires-operator");
        check(denied(entry,ordinary.withPermission(2)),"no-delegated-entry");
        first.beginOperator();
        var author=first.createCommandSourceStack();
        var sky=dispatcher.getRoot().getChild("skyweave");
        for (var root:java.util.List.of(sky.getChild("prison"),dispatcher.getRoot().getChild("prison"))) {
            if (root.getChild("node")!=null || root.getChild("test-return")!=null
                    || root.getChild("exit").getChildren().size()!=1
                    || root.getChild("exit").getChild("entry")==null
                    || root.getChild("test").canUse(author)
                    || !root.getChild("status").canUse(author)
                    || !root.getChild("exit").canUse(author))
                throw new IllegalStateException("Prison command scope changed");
        }
        for (var root:java.util.List.of(sky.getChild("islands"),dispatcher.getRoot().getChild("islands"))) {
            for (String name:java.util.List.of("ores","details","cluster","inspect","nearby")) {
                if (root.getChild(name).canUse(ordinary) || !root.getChild(name).canUse(author))
                    throw new IllegalStateException("Island permission mismatch for "+name);
            }
        }
        report.addProperty("commandScopeChecked",true);
        check(dispatcher.execute(command(exit.atY(returnHeight==49 ? 73 : 49)),author)==0
                && dispatcher.execute(command(approach),author)==0
                && !PrisonServer.returnStatus(first).pending()
                && before.equals(data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess())),
                "wrong-floor-and-adjacent-position-refused-without-progress");
        String listing="skyweave prison guide courts "+(exit.getX()>>8)+" "+(exit.getZ()>>8)+" housing";
        check(dispatcher.execute(listing,author)==1
                && before.equals(data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess())),
                "chamber-listing-preserved-ledger");
        report.addProperty("listing",listing);
        first.endArrangement();
    }

    private boolean denied(String command,net.minecraft.commands.CommandSourceStack source) throws Exception {
        var dispatcher=server.getCommands().getDispatcher();
        var before=PrisonData.get(server).save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess());
        boolean syntax=PrisonCommandAssertions.denied(dispatcher,command,source);
        return syntax && !PrisonServer.returnStatus(first).pending()
                && before.equals(PrisonData.get(server).save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess()));
    }

    private void choose() {
        // Same ring order as the spatial survey. Never reroll on landing failure.
        int regions=0, limit=returnHeight==0 ? 2 : 3;
        search: for (int r=0;r<=limit;r++) for (int x=-r;x<=r;x++) for (int z=-r;z<=r;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=r) continue;
            regions++;
            for (var candidate:generator.district(x,z).sockets()) {
                if (returnHeight!=0 && candidate.exitY()!=returnHeight) continue;
                socket=candidate;
                main=socket.main();
                entry="skyweave prison enter "+x+" "+z;
                break search;
            }
        }
        report.addProperty("regions",regions);
        Objects.requireNonNull(main,"No chamber in bounded search");
        exit=new BlockPos(main.blockX(),socket.exitY(),main.blockZ());
        if (returnHeight!=0) entry=command(exit);
        int dx=returnHeight!=0 && (exit.getX()&15)>=14 ? -2 : 2;
        approach=exit.offset(dx,0,0);
        // The old north waiting area can be inside the stair enclosure.
        waiting=generator.profile.construction().orElseThrow().version()>=6
                ? exit.offset(-dx,0,0) : exit.north(3);
        report.addProperty("approach",approach.toShortString());
        report.addProperty("waiting",waiting.toShortString());
        island=new NodeLedger.Island(generator.providerIdentity(),main.key());
        check(main.equals(generator.mainAt(exit)),"generated-socket");
        report.addProperty("exit",exit.toShortString());
        report.addProperty("entry",entry);
        report.addProperty("main",main.toString());
    }

    private BlockPos above(int margin) {
        // A transformed bounding box can extend far above the rock in this column.
        int top = main.maxY();
        if (main.witness()!=null)
            top=generator.islands().surface().feet(main,main.x(),main.z()).orElseThrow()-1;
        return new BlockPos(main.x(),top+margin,main.z());
    }

    private boolean entered(JourneyPlayer actor) {
        if (actor.serverLevel()!=prison) return false;
        actor.endArrangement();
        actor.setNoGravity(false);
        check(actor.blockPosition().equals(approach) && prison.getBlockState(exit).is(PrisonContent.EXIT.get()),
                "native-arrival-"+actor.getScoreboardName());
        return true;
    }

    private void gear() {
        first.verifyGear(17);
        second.verifyGear(31);
    }

    // Temporary bed in the owned fixture. The actor has completed ordinary entry.
    private void rest(JourneyPlayer player) {
        player.endArrangement();
        check(PrisonRest.active(prison) && server.getPlayerList().getPlayer(player.getUUID())==player,
                "active-survival-rest");
        var foot=approach.south();
        var head=foot.south();
        var spawn=player.getRespawnPosition();
        var dimension=player.getRespawnDimension();
        var position=player.position();
        long time=prison.getDayTime();
        for(var pos:List.of(head,foot))
            check(prison.getBlockState(pos).isAir() && prison.getBlockState(pos.above()).isAir()
                    && prison.getBlockState(pos.below()).isFaceSturdy(prison,pos.below(),Direction.UP),"clear-rest-"+pos);
        var state=Blocks.GRAY_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
        prison.setBlock(foot,state.setValue(BedBlock.PART,BedPart.FOOT),2);
        prison.setBlock(head,state.setValue(BedBlock.PART,BedPart.HEAD),2);
        var result=player.gameMode.useItemOn(player,prison,player.getMainHandItem(),net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(foot),Direction.UP,foot,false));
        report.addProperty("bedUse",result.toString());
        check(player.isSleeping(),"native-bed-rest");
        player.setRespawnPosition(prison.dimension(),head,0,true,false);
        player.stopSleepInBed(true,true);
        check(!player.isSleeping() && Objects.equals(spawn,player.getRespawnPosition()) &&
                dimension.equals(player.getRespawnDimension()) && time==prison.getDayTime(),"rest-no-respawn-or-immediate-clock-change");
        for(var pos:List.of(head,foot)) prison.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
        player.teleportTo(position.x,position.y,position.z);
        prison.getChunkSource().move(player);
        player.drain();
    }

    private void writeStep() throws Exception {
        var a=first.getUUID();
        var b=second.getUUID();
        switch (phase) {
            case LISTING, VISIT -> {
                if (age()<30) return;
                if (discovery) {
                    check(phase==Phase.LISTING && first.serverLevel()==server.overworld()
                            && second.serverLevel()==server.overworld()
                            && !ledger.earned(a,island,DISCOVERY) && !ledger.earned(b,island,DISCOVERY),
                            "both-at-spawn-without-target-progress");
                    check(PrisonDiscoveryWatch.samplingVisits(first) && PrisonDiscoveryWatch.samplingVisits(second),
                            "both-visit-detectors-active-at-spawn");
                    observe(first,"spawn-sampled");
                    observe(second,"spawn-sampled");
                    origin=first.blockPosition().immutable();
                    report.addProperty("spawnOrigin",origin.toShortString());
                    check(PrisonServer.safe(server.overworld(),first,origin),"supported-spawn-before-entry");
                } else {
                    if (!ledger.earned(a,island,VISIT)) return;
                    check(!ledger.eligible(a,island) && !ledger.earned(a,island,DISCOVERY)
                            && !ledger.earned(b,island,VISIT),"visit-before-contact-personal-and-height-bounded");
                }
                if (returnHeight!=0) {
                    var rows=directory==null ? first.authorResult() : directory.listing();
                    report.addProperty("courtFeedback",rows.getString());
                    var links=rows.getSiblings().stream().filter(row->row.getString().equals("/"+entry)).toList();
                    check(links.size()==1,"unique-entry-in-court-feedback");
                    var click=links.getFirst().getStyle().getClickEvent();
                    check(click!=null && click.getAction()==net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND
                            && click.getValue().equals("/"+entry),"entry-suggested-without-execution");
                    report.addProperty("suggestion",click.getValue());
                    entry=click.getValue().substring(1);
                }
                second.arrange(entry);
                next(Phase.FIRST_ENTRY);
            }
            case FIRST_ENTRY -> {
                if (!entered(second)) return;
                if (Boolean.getBoolean("neighbors.probe.prisonJourney.rest")) rest(second);
                if (returnHeight!=0) {
                    first.arrange(entry);
                    next(Phase.BLOCKED_ENTRY);
                } else {
                    second.walkTo(exit);
                    next(Phase.REFUSAL);
                }
            }
            case BLOCKED_ENTRY, ENTRY_RACE, TRAVEL_RACE -> {
                if (PrisonServer.returnStatus(first).pending()) return;
                first.endArrangement();
                boolean race=phase==Phase.ENTRY_RACE;
                boolean late=phase==Phase.TRAVEL_RACE;
                refusedEntries++;
                check(first.serverLevel()==server.overworld() && first.blockPosition().equals(discovery ? origin : above(20))
                        && second.serverLevel()==prison && second.blockPosition().equals(approach)
                        && (first.count("arrived")+first.count("entered"))==0 && (first.count("preparing")+first.count("entering"))==refusedEntries
                        && first.count("occupied")==refusedEntries && first.count("return_occupied")==0
                        && first.count("stale")==0
                        && entryEvents==(late ? 2 : race ? 1 : 0) && lateEvents==(late ? 1 : 0)
                        && ledger.earned(a,island,VISIT)!=discovery && !ledger.earned(b,island,VISIT)
                        && !ledger.earned(a,island,DISCOVERY) && !ledger.earned(b,island,DISCOVERY),
                        late ? "new-occupant-rechecked-after-native-travel" :
                        race ? "new-occupant-rechecked-after-entry-event" : "occupied-entry-refused-before-event");
                gear();
                if (late) check(first.respawns()==beforeRespawns && first.acknowledgements()==beforeCorrections,
                        "no-respawn-or-position-on-late-refusal");
                if (phase==Phase.BLOCKED_ENTRY || race && lateOccupant) {
                    second.walkTo(exit.offset(Integer.signum(approach.getX()-exit.getX()),0,0));
                    if (race) {
                        beforeRespawns=first.respawns();
                        beforeCorrections=first.acknowledgements();
                    }
                    first.arrange(entry);
                    next(race ? Phase.TRAVEL_RACE : Phase.ENTRY_RACE);
                } else {
                    second.walkTo(exit);
                    next(Phase.REFUSAL);
                }
            }
            case REFUSAL -> {
                if (discovery && age()==10) queryRefusal(second,1);
                if (age()<18) return;
                check(ledger.earned(b,island,DISCOVERY) && !ledger.earned(b,island,VISIT)
                        && !ledger.eligible(b,island) && !ledger.eligible(a,island),"discovery-did-not-share-visit");
                check(second.serverLevel()==prison && second.blockPosition().equals(exit)
                        && second.refusals()==1 && second.count("unvisited")==1,"held-unvisited-refused-once");
                if (discovery) {
                    check(PrisonDiscoveryWatch.refused(second,exit,1),"no-search-for-unvisited-exit");
                    observe(second,"unvisited-held");
                    requireReplies(second,1);
                }
                second.walkTo(waiting);
                first.arrange(entry);
                next(Phase.SECOND_ENTRY);
            }
            case SECOND_ENTRY -> {
                if (!entered(first)) return;
                if (discovery) {
                    if (lateOccupant) check(first.respawns()==beforeRespawns+1
                            && first.acknowledgements()>beforeCorrections,"fresh-entry-after-late-refusal");
                    check(first.count("entered")==1 && first.count("arrived")==0 && (first.count("preparing")+first.count("entering"))==1+refusedEntries && (first.count("arrived")+first.count("entered"))==1
                            && !ledger.earned(a,island,DISCOVERY),"clear-entry-without-discovery");
                    next(Phase.DISCOVERY_SAVE);
                    return;
                }
                var status=PrisonServer.returnStatus(first);
                check(status!=null && !status.pending() && status.contact().isEmpty()
                        && first.connection.hasChannel(PrisonChannel.TYPE)
                        && !ledger.earned(a,island,DISCOVERY) && ledger.earned(a,island,VISIT),
                        "entry-retired-trigger-clear-personal-visit");
                observe(first,"before-first-contact");
                first.walkTo(exit);
                next(Phase.VETO);
            }
            case VETO -> {
                if (vetoes==0) { awaitingEvent(first); return; }
                check(ledger.eligible(a,island) && !ledger.eligible(b,island),"only-visitor-can-return");
                check(vetoes==1 && first.count("denied")==1 && first.serverLevel()==prison
                        && first.blockPosition().equals(exit),"veto-preserved-traveller");
                gear();
                first.walkTo(approach);
                next(Phase.LEAVE);
            }
            case LEAVE -> {
                if (age()<3) return;
                first.walkTo(exit);
                next(Phase.CORRECTION);
            }
            case CORRECTION -> {
                if (corrections==0) { awaitingEvent(first); return; }
                check(corrections==1 && first.count("cancelled")==1
                        && first.serverLevel()==prison,"same-position-correction-invalidated-transfer");
                next(Phase.RETRY);
            }
            case RETRY -> {
                if (age()==18) {
                    check(first.serverLevel()==prison && first.blockPosition().equals(exit)
                            && (first.count("preparing")+first.count("entering"))==3+refusedEntries,"no-retry-while-held");
                    first.walkTo(approach);
                }
                if (age()<21) return;
                first.walkTo(exit);
                next(Phase.ARRIVAL);
            }
            case ARRIVAL -> {
                if (first.serverLevel()!=server.overworld()) { awaitingEvent(first); return; }
                check(transfers==1 && (first.count("arrived")+first.count("entered"))==2 && (first.count("preparing")+first.count("entering"))==4+refusedEntries,
                        "one-return-after-fresh-contact");
                landing=first.blockPosition().immutable();
                validateLanding(first);
                report.addProperty("firstLanding",landing.toShortString());
                next(Phase.SETTLE);
            }
            case SETTLE -> {
                if (age()<20) return;
                check(first.serverLevel()==server.overworld() && first.blockPosition().equals(landing)
                        && second.serverLevel()==prison && transfers==1 && !ledger.eligible(b,island),
                        "stable-return-with-independent-discovery");
                gear();
                var saved=identity();
                if (landingRace) {
                    saved.add("scenario",report.get("scenario"));
                    saved.add("acceptedMain",report.get("acceptedMain"));
                }
                saved.addProperty("landing",landing.asLong());
                saved.addProperty("entry",entry);
                saved.addProperty("waiting",waiting.asLong());
                var marker=saved.toString();
                check(marker.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=MARKER_BYTE_LIMIT,
                        "readable-journey-marker");
                Files.writeString(expected,marker,StandardOpenOption.CREATE_NEW);
                stop(true);
            }
            default -> throw new IllegalStateException("Unexpected writer phase");
        }
    }

    // Only the operator recovery goes back to spawn. No island landing is attempted.
    // Keep its saved marker and outcomes distinct from a completed journey.
    // This control uses actual spawn positions. No setup tickets, remote
    // positioning, visit grants, or retry after a failed reader crossing.
    // An asynchronous request can progress between the two reads. Its
    // completion alone must not change any authority or search fields.
    private static boolean unchanged(PrisonServer.ReturnStatus a,PrisonServer.ReturnStatus b) {
        return a.activeTrips()==b.activeTrips() && unchangedPersonalTrip(a,b);
    }

    private static boolean unchangedPersonalTrip(PrisonServer.ReturnStatus a,PrisonServer.ReturnStatus b) {
        return a.contact().equals(b.contact()) && a.outcome().equals(b.outcome())
                && a.pending()==b.pending() && a.ticketRadius()==b.ticketRadius()
                && a.destination().equals(b.destination()) && a.ticksLeft()==b.ticksLeft()
                && a.policy().equals(b.policy()) && Objects.equals(a.search(),b.search());
    }

    // Execute on the real dispatcher. Observe replies through each
    // connection on subsequent ticks, without forcing a packet drain.
    private void cancelAs(JourneyPlayer actor,boolean shouldCancel) throws Exception {
        var owner=PrisonServer.returnStatus(first);
        var peer=PrisonServer.returnStatus(second);
        var data=PrisonData.get(server);
        var saved=data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess());
        int result=server.getCommands().getDispatcher().execute("skyweave prison cancel",actor.createCommandSourceStack());
        var after=PrisonServer.returnStatus(first);
        var row=observe(actor,"cancel-command");
        row.addProperty("result",result);
        row.add("ownerBefore",JSON.toJsonTree(owner));
        row.add("ownerAfter",JSON.toJsonTree(after));
        if (actor.hasPermissions(2) || result!=(shouldCancel ? 1 : 0)
                || !saved.equals(data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess()))
                || !unchangedPersonalTrip(peer,PrisonServer.returnStatus(second))
                || (shouldCancel ? !owner.pending() || after.pending() || !"cancelled".equals(after.outcome())
                                 : !unchanged(owner,after)))
            throw new IllegalStateException("Cancel changed the wrong crossing or saved facts");
    }

    private void askStatus(String reply) throws Exception {
        askStatus(first,reply);
        expectedReplies.add(reply);
    }

    private void askStatus(JourneyPlayer actor,String reply) throws Exception {
        var before=PrisonServer.returnStatus(actor);
        var data=PrisonData.get(server);
        var saved=data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess());
        if (actor.hasPermissions(2) || server.getCommands().getDispatcher()
                .execute("skyweave prison status",actor.createCommandSourceStack())!=1
                || !saved.equals(data.save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess()))
                || !unchanged(before,PrisonServer.returnStatus(actor)))
            throw new IllegalStateException("Personal status affected authority or transfer");
        observe(actor,"ask-status").addProperty("expectedReply",reply);
    }

    private void queryRefusal(JourneyPlayer actor,int count) throws Exception {
        if (!PrisonDiscoveryWatch.refused(actor,exit,count) || actor.statusReplies().size()!=count-1)
            throw new IllegalStateException("Missing refusal before status query");
        askStatus(actor,"discovered");
    }

    private void requireReplies(JourneyPlayer actor,int count) {
        var expected=List.of("travel.unvisited","status.discovered","travel.visit_required","status.discovered");
        var peer=actor==first ? second : first;
        if (!actor.exitReplies().equals(expected.subList(0,count*2)) || !peer.exitReplies().isEmpty())
            throw new IllegalStateException("Wrong personal feedback order or audience");
    }

    // Sample existing holders only. The outer ring can reflect unrelated
    // tickets or partial generation dependencies. Never request promotion.
    private void observeArrival(JsonObject row,PrisonServer.ReturnStatus state) {
        row.addProperty("ticketRadius",state.ticketRadius());
        if (state.search().centers().isEmpty()) {
            if (state.ticketRadius()!=0) throw new IllegalStateException("Ticket before terrain selection");
            return;
        }
        var at=state.search().centers().getLast();
        var chunk=new ChunkPos(at.x()>>4,at.z()>>4);
        var world=server.overworld();
        var source=world.getChunkSource();
        var cache=(JourneyChunkView)(Object)source;
        var evidence=new JsonObject();
        row.add("arrival",evidence);
        evidence.addProperty("chunkX",chunk.x);
        evidence.addProperty("chunkZ",chunk.z);
        PrisonJourneySetup.observeCenter(evidence,cache,chunk,true);
        var cells=new StringBuilder(25);
        int visible=0,entities=0;
        for (int dz=-2;dz<=2;dz++) for (int dx=-2;dx<=2;dx++) {
            int x=chunk.x+dx,z=chunk.z+dz;
            long key=ChunkPos.asLong(x,z);
            int bit=1<<cells.length();
            cells.append(PrisonGenerationWatch.code(cache,key));
            if (source.getChunkNow(x,z)!=null) visible|=bit;
            if (world.areEntitiesLoaded(key)) entities|=bit;
        }
        evidence.addProperty("cells",cells.toString());
        evidence.addProperty("visibleMask",visible);
        evidence.addProperty("entityMask",entities);
        if (state.ticketRadius()!=1) throw new IllegalStateException("Unexpected automatic ticket radius");
    }

    // Arm before movement. Changing the watch when a ticket appears would
    // miss the first task submissions and orphan work across area changes.
    private void beginArrivalWatch() {
        int reach=PrisonServer.returnStatus(first).policy().reach();
        var center=new ChunkPos(main.x()>>4,main.z()>>4);
        var window=new JsonObject();
        report.add("arrivalTrace",window);
        window.addProperty("chunkX",center.x);
        window.addProperty("chunkZ",center.z);
        window.addProperty("reach",reach);
        // One outer ring retained by personal single-chunk travel.
        arrivalWatch=new PrisonGenerationWatch(server.overworld(),center,1+reach/16,window);
        arrivalWatch.sample(server.getTickCount());
    }

    private void closeArrivalWatch() {
        if (arrivalWatch==null) return;
        arrivalWatch.close();
        arrivalWatch=null;
        var owner=retry!=null && retry.has("arrivalTrace") ? retry : report;
        var interval=owner.getAsJsonObject("arrivalTrace");
        if (!interval.has("closedAt")) interval.addProperty("closedAt",server.getTickCount());
    }

    private void resumeArrivalWatch() {
        var prior=report.getAsJsonObject("arrivalTrace");
        var interval=new JsonObject();
        for (var key:List.of("chunkX","chunkZ","reach")) interval.add(key,prior.get(key));
        retry.add("arrivalTrace",interval);
        arrivalWatch.interval(interval);
        observedAreas=0;
        arrivalWatch.sample(server.getTickCount());
    }

    // One row per pending server tick, including the cancellation tick.
    private void preparation(PrisonServer.ReturnStatus state,LandingSearch.Report search) {
        var samples=retry==null ? preparation : retryTicks;
        if (samples.size()>=preparationTicks+1) throw new IllegalStateException("Extended return deadline");
        var row=new JsonObject();
        row.addProperty("serverTick",server.getTickCount());
        row.addProperty("elapsedMs",(System.nanoTime()-began)/1_000_000L);
        row.addProperty("ticksLeft",state.ticksLeft());
        row.addProperty("previewStage",state.previewStage());
        if (state.previewStage().equals("running")) {
            // The worker can advance while this tick is sampled. Record
            // only the last operation entered on the same submission.
            var step=PrisonServer.previewStep(first);
            if (step==null || search.pending()==null) throw new IllegalStateException("Lost running preview");
            row.addProperty("providerStep",step.name());
        }
        row.addProperty("readiness",state.readiness());
        row.addProperty("predictions",search.predictions().size());
        row.addProperty("chunks",search.chunks());
        row.addProperty("examined",search.examined());
        row.add("requests",JSON.toJsonTree(state.requests()));
        samples.add(row);
        observeArrival(row,state);
        if (arrivalWatch!=null) {
            arrivalWatch.samplePreview(row);
            boolean last=reader ? state.ticksLeft()==0 : age()==4;
            if (last && reader) taskReleases.add(arrivalWatch.sample(server.getTickCount(),true));
            else if (last || state.ticksLeft()%10==0 || search.chunks()!=observedAreas)
                arrivalWatch.sample(server.getTickCount());
            observedAreas=search.chunks();
            if (last && recontact && retry==null) {
                // Close just the first observation interval. Keep collecting
                // counters without retaining a ticket or requesting terrain.
                report.getAsJsonObject("arrivalTrace").addProperty("closedAt",server.getTickCount());
            } else if (last) closeArrivalWatch();
        }
    }

    // Derive the expected response from the retired search. The fixture
    // stays at this door and asks well inside the 100-tick hint lifetime.
    private String heldAdvice() {
        var search=PrisonServer.returnStatus(first).search();
        if (search.examined()!=0) return "held_timeout";
        if (search.chunks()==0) return "held_preview_timeout";
        if (search.chunks()==1 && !search.priority().isEmpty()) {
            var center=search.centers().getFirst();
            var last=search.priority().getLast();
            if (last.dry() && last.column().equals(center)
                    && (center.x()!=main.x() || center.z()!=main.z())) return "held_retry";
        }
        return "held_loading_timeout";
    }

    // Writer-only control. Use a real non-mob lead holder relationship, never
    // mock the plugin or the travel methods. No save is admitted as a reader.
    private void attachBoat() {
        boat=Objects.requireNonNull(net.minecraft.world.entity.EntityType.BOAT.create(prison));
        // Keep the 1.375-wide hull on the upper landing, clear of both
        // the approach along X and the piers in every tower rotation.
        var position=Vec3.atBottomCenterOf(exit).add(0,0,1.5);
        boat.setPos(position);
        boat.setNoGravity(true);
        check(prison.noCollision(boat) && prison.addFreshEntity(boat),"clear-approach-boat");
        boat.setLeashedTo(first,true);
        report.addProperty("boat",boat.getUUID().toString());
        verifyBoat("attached",true);
    }

    private void verifyBoat(String stage,boolean held) {
        var row=observe(first,"boat-"+stage);
        row.addProperty("boat",boat.getUUID().toString());
        row.addProperty("boatAlive",boat.isAlive());
        row.addProperty("lead",boat.getLeashHolder()==first);
        row.addProperty("distance",boat.distanceTo(first));
        check(boat.isAlive() && prison.getEntity(boat.getUUID())==boat && boat.distanceTo(first)<6
                && boat.isLeashed()==held && boat.getLeashHolder()==(held ? first : null)
                && first.serverLevel()==prison && !first.hasPermissions(2) && transfers==0,
                "same-boat-"+stage);
    }

    private void spawnStep() throws Exception {
        var a=first.getUUID();
        var b=second.getUUID();
        if (second.serverLevel()!=server.overworld() || second.hasPermissions(2)
                || ledger.earned(b,island,DISCOVERY) || !second.statusReplies().isEmpty())
            throw new IllegalStateException("Peer received a reply, discovery or transfer");
        if (first.statusReplies().size()>expectedReplies.size()
                || !expectedReplies.subList(0,first.statusReplies().size()).equals(first.statusReplies()))
            throw new IllegalStateException("Unexpected personal reply order");
        if (age()==1 || age()%10==0) observe(first,"waiting");
        if (phase==Phase.CANCEL_PENDING || phase==Phase.SPAWN_RETURN || phase==Phase.RETRY_RETURN) {
            var state=PrisonServer.returnStatus(first);
            var search=state.search();
            if (state.pending() && search!=null) preparation(state,search);
            // A prediction may span many ticks. A wet result and submission
            // of its successor share one observation before cancellation.
            if (!firstTicket && state.pending() && search!=null &&
                    (search.previews()!=submitted || search.priority().size()!=consumed)) {
                submitted=search.previews();
                consumed=search.priority().size();
                firstTicket=search.chunks()==1;
                observe(first,"prediction");
                if (firstTicket) write();
            }
        }
        switch (phase) {
            case SPAWN_VISIT -> {
                if (age()<30 || !ledger.earned(a,island,VISIT) || !ledger.earned(b,island,VISIT)) return;
                for (var player:List.of(first,second)) {
                    var pos=player.blockPosition();
                    check(player.serverLevel()==server.overworld() && !player.hasPermissions(2)
                            && PrisonDiscoveryWatch.samplingVisits(player)
                            && main.minX()<=pos.getX() && pos.getX()<=main.maxX()
                            && main.minY()<=pos.getY() && pos.getY()<=main.maxY()
                            && main.minZ()<=pos.getZ() && pos.getZ()<=main.maxZ()
                            && !ledger.earned(player.getUUID(),island,DISCOVERY)
                            && server.overworld().getChunkSource().getChunkNow(main.x()>>4,main.z()>>4)==null,
                            "earned-at-spawn-"+player.getScoreboardName());
                    observe(player,"spawn-sampled");
                }
                gear();
                askStatus("idle");
                first.arrange(entry);
                next(Phase.SPAWN_ENTRY);
            }
            case SPAWN_ENTRY -> {
                if (!entered(first)) return;
                next(Phase.BESIDE);
            }
            case BESIDE -> {
                if (age()<15) return;
                first.endArrangement();
                gear();
                check(first.serverLevel()==prison && first.blockPosition().equals(approach)
                        && ledger.earned(a,island,VISIT) && ledger.eligible(a,island)==reader
                        && ledger.earned(b,island,VISIT) && !PrisonServer.returnStatus(first).pending()
                        && prison.getChunkSource().getChunkNow(exit.getX()>>4,exit.getZ()>>4)!=null
                        && prison.getBlockState(exit).is(PrisonContent.EXIT.get()),"personal-status-before-contact");
                if (leadCheck) {
                    attachBoat();
                    askStatus("before_lead");
                    first.walkTo(exit);
                    next(Phase.LEAD_HELD);
                    return;
                }
                askStatus(reader ? "eligible" : "visited");
                if (traceArrival) beginArrivalWatch();
                first.walkTo(exit);
                next(reader ? Phase.SPAWN_RETURN : Phase.CANCEL_PENDING);
            }
            case LEAD_HELD -> {
                if (age()<4) return;
                var state=PrisonServer.returnStatus(first);
                check(first.blockPosition().equals(exit) && ledger.eligible(a,island)
                        && state.contact().equals(exit.toShortString()) && state.outcome().equals("lead")
                        && state.activeTrips()==0 && state.search()==null && first.count("lead")==1
                        && (first.count("preparing")+first.count("entering"))==1,"lead-refused-with-discovery");
                verifyBoat("refused",true);
                askStatus("inside_lead");
                boat.dropLeash(true,false);
                verifyBoat("detached",false);
                askStatus("held");
                first.walkTo(approach);
                next(Phase.LEAD_CLEAR);
            }
            case LEAD_CLEAR -> {
                if (age()<3) return;
                askStatus("eligible");
                boat.setLeashedTo(first,true);
                verifyBoat("beside",true);
                askStatus("beside_lead");
                boat.dropLeash(true,false);
                first.walkTo(exit);
                next(Phase.LEAD_PENDING);
            }
            case LEAD_PENDING -> {
                var state=PrisonServer.returnStatus(first);
                check(age()==1 && state.pending() && state.activeTrips()==1 && (first.count("preparing")+first.count("entering"))==2
                        && state.contact().equals(exit.toShortString()),"released-lead-started-one-search");
                boat.setLeashedTo(first,true);
                verifyBoat("pending",true);
                askStatus("preparing");
                next(Phase.LEAD_CANCELLED);
            }
            case LEAD_CANCELLED -> {
                if (age()<4) return;
                var state=PrisonServer.returnStatus(first);
                verifyBoat("cancelled",true);
                check(first.blockPosition().equals(exit) && state.activeTrips()==0 && state.outcome().equals("cancelled")
                        && ledger.eligible(a,island) && first.count("cancelled")==1
                        && first.count("lead")==1 && (first.count("arrived")+first.count("entered"))==1
                        && second.count("lead")==0 && second.count("cancelled")==0,"lead-interrupted-only-owner");
                askStatus("inside_lead");
                boat.dropLeash(true,false);
                first.walkTo(approach);
                next(Phase.LEAD_DONE);
            }
            case LEAD_DONE -> {
                if (age()==3) askStatus("eligible");
                if (age()<7) return;
                verifyBoat("released",false);
                check(PrisonServer.returnStatus(first).contact().isEmpty() && first.blockPosition().equals(approach)
                        && ledger.eligible(a,island) && ledger.earned(b,island,VISIT),"lead-released-both-visits");
                boat.discard();
                finishStatus();
                stop(true);
            }
            case CANCEL_PENDING -> {
                if (age()==2) {
                    cancelAs(second,false);
                    askStatus("preparing");
                }
                if (age()<4) return;
                var state=PrisonServer.returnStatus(first);
                check(ledger.eligible(a,island) && state.pending() && state.contact().equals(exit.toShortString())
                        && state.ticksLeft()==preparationTicks-3 && !first.hasPermissions(2)
                        && second.count("idle")==1 && first.count("idle")==0,
                        "peer-cancel-left-owner-pending");
                cancelAs(first,true);
                check(first.count("cancelled")==0 && !PrisonServer.returnStatus(first).pending(),
                        "ordinary-cancel-after-discovery");
                next(Phase.CANCEL_HELD);
            }
            case CANCEL_HELD -> {
                if (age()==3) {
                    cancelAs(first,false);
                    askStatus("held");
                }
                if (age()<18) return;
                var state=PrisonServer.returnStatus(first);
                check(first.blockPosition().equals(exit) && first.serverLevel()==prison && ledger.eligible(a,island)
                        && state.contact().equals(exit.toShortString()) && state.outcome().equals("cancelled")
                        && state.activeTrips()==0 && first.count("cancelled")==1 && (first.count("preparing")+first.count("entering"))==2
                        && (first.count("arrived")+first.count("entered"))==1 && transfers==0,"no-held-retry-after-cancel");
                first.walkTo(approach);
                next(Phase.CANCEL_RELEASE);
            }
            case CANCEL_RELEASE -> {
                if (age()==3) askStatus("eligible");
                if (age()<8) return;
                check(PrisonServer.returnStatus(first).contact().isEmpty() && ledger.eligible(a,island)
                        && first.blockPosition().equals(approach) && (first.count("preparing")+first.count("entering"))==2
                        && ledger.earned(b,island,VISIT),"cancel-release-preserved-both-visits");
                check(first.count("idle")==1 && first.count("cancelled")==1
                        && second.count("idle")==1 && second.count("cancelled")==0,
                        "private-idle-and-owner-cancel-packets");
                finishStatus();
                var saved=identity();
                saved.addProperty("scenario","prison-spawn-status");
                saved.add("previewDispatch",report.get("previewDispatch"));
                saved.add("previewSteps",report.get("previewSteps"));
                saved.add("timeoutAdvice",report.get("timeoutAdvice"));
                saved.add("cancelControl",report.get("cancelControl"));
                if (traceArrival) saved.addProperty("arrivalTrace",true);
                saved.addProperty("entry",entry);
                saved.addProperty("waiting",waiting.asLong());
                saved.addProperty("approach",approach.asLong());
                saved.add("acceptedMain",report.get("acceptedMain"));
                String marker=saved.toString();
                check(marker.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=MARKER_BYTE_LIMIT,
                        "readable-spawn-marker");
                Files.writeString(expected,marker,StandardOpenOption.CREATE_NEW);
                stop(true);
            }
            case SPAWN_RETURN -> {
                if (first.serverLevel()==prison) {
                    if (age()>1 && !PrisonServer.returnStatus(first).pending()) {
                        observe(first,"return-failed");
                        var reason=PrisonServer.returnStatus(first).outcome();
                        if (!reason.equals("timeout")) throw new IllegalStateException("Native return ended with "+reason);
                        check(age()==preparationTicks+2,"original-return-deadline");
                        next(Phase.SPAWN_TIMEOUT);
                    }
                    return;
                }
                check(transfers==1 && first.serverLevel()==server.overworld(),"one-spawn-return");
                validateLanding(first);
                landing=first.blockPosition().immutable();
                next(Phase.SPAWN_LANDED);
            }
            case SPAWN_TIMEOUT -> {
                if (age()==3) askStatus(heldAdvice());
                if (age()<18) return;
                check(first.serverLevel()==prison && first.blockPosition().equals(exit)
                        && PrisonServer.returnStatus(first).outcome().equals("timeout")
                        && first.count("return_timeout")==1 && (first.count("preparing")+first.count("entering"))==1
                        && (first.count("arrived")+first.count("entered"))==0 && transfers==0 && ledger.eligible(a,island),
                        "no-held-retry-after-timeout");
                finishStatus();
                if (!recontact) throw new IllegalStateException("Cold return timed out without crossing");
                // Keep the failed crossing and its observations intact. The
                // ordinary cold verifier must still reject this reader.
                report.addProperty("coldFailure","timeout");
                write();
                var previous=PrisonServer.returnStatus(first).search();
                if (previewRecontact && previous.chunks()==0) {
                    check(previous.examined()==0 && previous.centers().isEmpty() && previous.pending()!=null
                            && previous.previews()==previous.predictions().size()+1
                            && previous.priority().size()==previous.predictions().size()
                            && previous.priority().stream().noneMatch(LandingSearch.Hint::dry)
                            && previous.selected()==null,"unresolved-preview-at-timeout");
                } else {
                    check(previous.examined()==0 && previous.chunks()==1 && !previous.priority().isEmpty()
                            && previous.priority().getLast().dry()
                            && previous.priority().getLast().column().equals(previous.centers().getFirst())
                            && (previous.centers().getFirst().x()!=main.x() || previous.centers().getFirst().z()!=main.z()),
                            "uninspected-dry-area-at-timeout");
                }
                retry=new JsonObject();
                retry.add("observations",retryObservations);
                retry.add("preparation",retryTicks);
                report.add("recontact",retry);
                first.walkTo(approach);
                next(Phase.RETRY_RELEASE);
            }
            case RETRY_RELEASE -> {
                if (age()==3) askStatus("held_retry".equals(expectedReplies.getLast()) ? "retry" : "eligible");
                if (age()<8) return;
                var state=PrisonServer.returnStatus(first);
                check(first.serverLevel()==prison && first.blockPosition().equals(approach)
                        && state.contact().isEmpty() && !state.pending() && state.activeTrips()==0
                        && (first.count("preparing")+first.count("entering"))==1 && (first.count("arrived")+first.count("entered"))==0 && transfers==0
                        && first.statusReplies().equals(expectedReplies) && ledger.eligible(a,island),
                        "fresh-approach-after-timeout");
                // Preserve actual packet evidence even if the second contact
                // fails before finishStatus can record the final replies.
                retry.add("releaseReplies",JSON.toJsonTree(first.statusReplies()));
                retry.add("releasePeerReplies",JSON.toJsonTree(second.statusReplies()));
                gear();
                submitted=consumed=0;
                firstTicket=false;
                resumeArrivalWatch();
                first.walkTo(exit);
                next(Phase.RETRY_RETURN);
            }
            case RETRY_RETURN -> {
                if (first.serverLevel()==prison) {
                    if (age()>1 && !PrisonServer.returnStatus(first).pending()) {
                        observe(first,"return-failed");
                        retry.addProperty("outcome",PrisonServer.returnStatus(first).outcome());
                        throw new IllegalStateException("Fresh contact also failed");
                    }
                    return;
                }
                check(transfers==1 && first.serverLevel()==server.overworld(),"one-fresh-contact-return");
                validateLanding(first);
                landing=first.blockPosition().immutable();
                next(Phase.RETRY_LANDED);
            }
            case RETRY_LANDED -> {
                if (age()<20) return;
                check(first.blockPosition().equals(landing) && first.serverLevel()==server.overworld()
                        && (first.count("preparing")+first.count("entering"))==2 && (first.count("arrived")+first.count("entered"))==1
                        && first.count("return_timeout")==1 && transfers==1
                        && ledger.eligible(a,island) && ledger.earned(b,island,VISIT),"stable-fresh-contact-return");
                finishStatus();
                retry.addProperty("outcome","arrived");
                stop(false);
            }
            case SPAWN_LANDED -> {
                if (age()<20) return;
                check(first.blockPosition().equals(landing) && first.serverLevel()==server.overworld()
                        && (first.count("preparing")+first.count("entering"))==1 && (first.count("arrived")+first.count("entered"))==1 && transfers==1
                        && ledger.eligible(a,island) && ledger.earned(b,island,VISIT),"stable-spawn-return");
                finishStatus();
                stop(true);
            }
            default -> throw new IllegalStateException("Unexpected spawn status phase");
        }
    }

    private void finishStatus() {
        gear();
        var evidence=retry==null ? report : retry;
        evidence.add("statusReplies",JSON.toJsonTree(first.statusReplies()));
        evidence.add("peerReplies",JSON.toJsonTree(second.statusReplies()));
        check(first.statusReplies().equals(expectedReplies) && second.statusReplies().isEmpty()
                && PrisonServer.returnStatus(first).activeTrips()==0,"private-status-packets-and-clean-retirement");
        observe(first,"status-complete");
        observe(second,"status-complete");
    }

    private void discoveryStep() throws Exception {
        var a=first.getUUID();
        var b=second.getUUID();
        if ((phase!=Phase.SPAWN_RECOVERY && phase!=Phase.HOME && first.serverLevel()!=prison)
                || second.serverLevel()!=prison || !second.blockPosition().equals(waiting) || !ledger.earned(b,island,DISCOVERY)
                || ledger.eligible(a,island) || ledger.eligible(b,island)
                || second.refusals()!=(reader ? 0 : 1))
            throw new IllegalStateException("Unvisited exit changed owner, location or eligibility");
        switch (phase) {
            case DISCOVERY_SAVE, DISCOVERY_REOPEN -> {
                if (age()<20) return;
                first.endArrangement();
                second.endArrangement();
                gear();
                check(first.blockPosition().equals(approach) && !ledger.earned(a,island,DISCOVERY)
                        && PrisonServer.returnStatus(first).activeTrips()==0
                        && first.refusals()==0 && prison.getChunkSource().getChunkNow(exit.getX()>>4,exit.getZ()>>4)!=null
                        && prison.getBlockState(exit).is(PrisonContent.EXIT.get()),
                        reader ? "reopened-opposite-sides-with-gear" : "stable-opposite-sides-with-gear");
                if (reader) {
                    first.walkTo(exit);
                    next(Phase.HELD);
                } else {
                    requireReplies(second,1);
                    observe(second,"feedback-complete");
                    checkGuideDelivery();
                    var saved=identity();
                    saved.addProperty("scenario",fixture);
                    if (directory!=null) saved.addProperty("roomDirectory",true);
                    if (crossingControl) {
                        check(checkedCrossings==2,"two-single-use-entries");
                        saved.addProperty("crossingControl",true);
                        if (lateOccupant) saved.addProperty("lateOccupant",true);
                    }
                    saved.addProperty("entry",entry);
                    saved.addProperty("approach",approach.asLong());
                    saved.addProperty("spawn",origin.asLong());
                    saved.addProperty("waiting",waiting.asLong());
                    String marker=saved.toString();
                    check(marker.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=MARKER_BYTE_LIMIT,
                            "readable-discovery-marker");
                    Files.writeString(expected,marker,StandardOpenOption.CREATE_NEW);
                    stop(true);
                }
            }
            case HELD, HELD_AGAIN -> {
                boolean again=phase==Phase.HELD_AGAIN;
                if (age()==10) queryRefusal(first,again ? 2 : 1);
                if (age()<18) return;
                check(ledger.earned(a,island,DISCOVERY) && PrisonDiscoveryWatch.refused(first,exit,again ? 2 : 1)
                        && (first.count("preparing")+first.count("entering"))==0 && (first.count("arrived")+first.count("entered"))==0,
                        again ? "one-fresh-refusal" : "first-personal-discovery-after-reopen");
                observe(first,"unvisited-held");
                requireReplies(first,again ? 2 : 1);
                gear();
                var data=PrisonData.get(server).save(new net.minecraft.nbt.CompoundTag(),prison.registryAccess());
                if (again) {
                    check(data.equals(discovered),"repeated-discovery-kept-ledger");
                    first.walkTo(approach);
                    next(Phase.RELEASE);
                } else {
                    discovered=data;
                    first.walkTo(approach);
                    next(Phase.REARM);
                }
            }
            case REARM -> {
                if (age()<3) return;
                check(PrisonServer.returnStatus(first).contact().isEmpty() && first.refusals()==1,
                        "leaving-cleared-contact");
                first.walkTo(exit);
                next(Phase.HELD_AGAIN);
            }
            case RELEASE -> {
                if (age()<3) return;
                var command="skyweave prison test return "+origin.getX()+" "+origin.getY()+" "+origin.getZ();
                check(PrisonServer.returnStatus(first).contact().isEmpty() && first.refusals()==2
                        && !first.hasPermissions(2) && denied(command,first.createCommandSourceStack()),
                        "recovery-requires-operator-after-release");
                report.addProperty("recovery",command);
                first.arrange(command);
                next(Phase.SPAWN_RECOVERY);
            }
            case SPAWN_RECOVERY -> {
                if (first.serverLevel()==prison && PrisonServer.returnStatus(first).pending()) return;
                first.endArrangement();
                check(first.serverLevel()==server.overworld() && first.blockPosition().equals(origin)
                        && (first.count("preparing")+first.count("entering"))==1 && (first.count("arrived")+first.count("entered"))==1
                        && first.refusals()==2 && recoveries==1 && transfers==0
                        && PrisonServer.safe(server.overworld(),first,origin),"one-authorized-spawn-recovery");
                gear();
                next(Phase.HOME);
            }
            case HOME -> {
                if (age()<20) return;
                check(first.serverLevel()==server.overworld() && first.blockPosition().equals(origin)
                        && ledger.earned(a,island,DISCOVERY) && !first.hasPermissions(2)
                        && PrisonServer.returnStatus(first).activeTrips()==0 && recoveries==1,
                        "stable-recovery-without-island-visit");
                checkGuideDelivery();
                if (crossingControl) check(checkedCrossings==1,"single-use-recovery");
                requireReplies(first,2);
                observe(first,"feedback-complete");
                gear();
                stop(true);
            }
            default -> throw new IllegalStateException("Unexpected discovery phase");
        }
    }

    private void checkGuideDelivery() {
        if (directory==null) return;
        report.addProperty("guidePackets",first.guides());
        report.addProperty("peerGuidePackets",second.guides());
        check(first.guides()==3 && second.guides()==0,"three-private-guides");
    }

    private JsonObject identity() {
        var saved=new JsonObject();
        for (String field:List.of("pid","session","world","profile","first","second")) saved.add(field,report.get(field));
        saved.addProperty("exit",exit.asLong());
        return saved;
    }

    private void readStep() throws Exception {
        switch (phase) {
            case REOPEN -> {
                if (age()<10) return;
                first.endArrangement();
                second.endArrangement();
                gear();
                check(first.serverLevel()==server.overworld() && first.blockPosition().equals(landing)
                        && second.serverLevel()==prison && second.blockPosition().equals(waiting),
                        "both-native-players-reopened-with-gear");
                // Controlled recovery is the only author action needed to get
                // the unvisited actor back into the Overworld.
                // Stay in the saved landing column. The reader must not
                // acquire a fixture ticket or load a different center.
                milestone("lift-at-landing");
                first.setNoGravity(true);
                first.positionInOverworld(landing.atY(main.maxY()+20));
                milestone("landing-clear");
                second.arrange("skyweave prison test return "+landing.getX()+" "+landing.getY()+" "+landing.getZ());
                next(Phase.RECOVERY);
            }
            case RECOVERY -> {
                if (second.serverLevel()!=server.overworld()) return;
                second.endArrangement();
                check(second.blockPosition().equals(landing),"temporary-recovery-arrived");
                next(Phase.DISCOVERY_FIRST);
            }
            case DISCOVERY_FIRST -> {
                if (!ledger.eligible(second.getUUID(),island)) return;
                check(ledger.earned(second.getUUID(),island,VISIT) && ledger.earned(second.getUUID(),island,DISCOVERY),
                        "discovery-before-visit-joined-after-reopen");
                second.arrange(entry);
                next(Phase.RETURN);
            }
            case RETURN -> {
                if (!entered(second)) return;
                if (!landingRace) occupyLanding();
                second.walkTo(exit);
                next(landingRace ? Phase.LANDING_RACE : Phase.SETTLE);
            }
            case LANDING_RACE -> {
                if (landingEvents==0) { awaitingEvent(second); return; }
                check(heldAfterRace(),"occupied-return-refused-after-event");
                gear();
                next(Phase.OCCUPIED_HOLD);
            }
            case OCCUPIED_HOLD -> {
                if (age()<18) {
                    if (!heldAfterRace()) throw new IllegalStateException("Occupied contact retried or changed");
                    return;
                }
                check(heldAfterRace(),"no-held-return-after-occupation");
                observe(second,"end-occupied-hold");
                second.walkTo(approach);
                next(Phase.STEP_OUT);
            }
            case STEP_OUT -> {
                if (age()<3) return;
                check(PrisonServer.returnStatus(second).contact().isEmpty()
                        && second.blockPosition().equals(approach) && second.count("return_occupied")==1
                        && first.blockPosition().equals(landing),"occupied-return-rearmed-away-from-trigger");
                observe(second,"rearmed-return");
                second.walkTo(exit);
                next(Phase.SETTLE);
            }
            case SETTLE -> {
                if (second.serverLevel()!=server.overworld()) { awaitingEvent(second); return; }
                if (age()<20) return;
                validateLanding(second);
                check(first.blockPosition().equals(landing) && !second.blockPosition().equals(landing)
                        && !first.getBoundingBox().intersects(second.getBoundingBox()),"occupied-landing-excluded");
                check(transfers==1 && (second.count("arrived")+second.count("entered"))==3 && ledger.eligible(first.getUUID(),island)
                        && ledger.eligible(second.getUUID(),island),"both-orders-returned");
                gear();
                if (landingRace)
                    check(landingEvents==1 && second.count("return_occupied")==1 && second.count("occupied")==0
                            && (second.count("preparing")+second.count("entering"))==4
                            && PrisonServer.returnStatus(second).search().total().getOrDefault(LandingSearch.Reason.OCCUPIED,0)>0,
                            "fresh-search-rejected-occupied-column");
                report.addProperty("secondLanding",second.blockPosition().toShortString());
                stop(true);
            }
            default -> throw new IllegalStateException("Unexpected reader phase");
        }
    }

    private void occupyLanding() {
        milestone("occupy-landing");
        first.positionInOverworld(landing);
        milestone("landing-occupied");
        first.setNoGravity(false);
    }

    private boolean heldAfterRace() {
        var status=PrisonServer.returnStatus(second);
        return landingEvents==1 && transfers==0 && first.serverLevel()==server.overworld()
                && first.blockPosition().equals(landing) && second.serverLevel()==prison
                && second.blockPosition().equals(exit) && !status.pending() && status.activeTrips()==0
                && status.contact().equals(exit.toShortString()) && status.outcome().equals("occupied")
                && second.count("return_occupied")==1 && second.count("occupied")==0
                && (second.count("arrived")+second.count("entered"))==2 && (second.count("preparing")+second.count("entering"))==3
                && ledger.eligible(first.getUUID(),island) && ledger.eligible(second.getUUID(),island);
    }

    private void validateLanding(JourneyPlayer actor) {
        actor.endArrangement();
        var at=actor.blockPosition();
        var result=PrisonServer.returnStatus(actor);
        check(result!=null && !result.pending() && result.outcome().equals("arrived")
                && result.search()!=null && result.search().selected()!=null
                && result.search().selected().x()==at.getX() && result.search().selected().z()==at.getZ()
                && result.search().feetY()==at.getY(),"arrived-at-approved-column");
        check(at.getX()>=main.minX() && at.getX()<=main.maxX() && at.getZ()>=main.minZ() && at.getZ()<=main.maxZ()
                && at.getY()-1>=main.minY() && at.getY()-1<=main.maxY()
                && generator.islands().surface().belongs(main,at.getX(),at.getZ())
                && (main.witness()==null || generator.islands().surface().feet(main,at.getX(),at.getZ()).orElseThrow()==at.getY())
                && PrisonServer.safe(server.overworld(),actor,at) && actor.fallDistance==0,
                "supported-main-landing-"+actor.getScoreboardName());
        gear();
        observe(actor,"landing");
    }

    private JsonObject observe(JourneyPlayer actor,String why) {
        var row=new JsonObject();
        row.addProperty("tick",ticks);
        // Teleport events run before this observer's low-priority tick callback.
        row.addProperty("serverTick",server.getTickCount());
        row.addProperty("elapsedMs",(System.nanoTime()-began)/1_000_000L);
        row.addProperty("phase",phase.name());
        row.addProperty("why",why);
        row.addProperty("actor",actor.getScoreboardName());
        row.addProperty("dimension",actor.level().dimension().location().toString());
        row.addProperty("position",actor.position().toString());
        row.addProperty("block",actor.blockPosition().toShortString());
        row.addProperty("alive",actor.isAlive());
        row.addProperty("channel",actor.connection.hasChannel(PrisonChannel.TYPE));
        row.addProperty("operator",actor.hasPermissions(2));
        row.addProperty("spectator",actor.isSpectator());
        row.addProperty("passenger",actor.isPassenger());
        row.addProperty("vehicle",actor.isVehicle());
        row.addProperty("sleeping",actor.isSleeping());
        row.addProperty("removed",actor.isRemoved());
        row.addProperty("changingDimension",actor.isChangingDimension());
        row.addProperty("portalCooldown",actor.getPortalCooldown());
        row.addProperty("acks",actor.acknowledgements());
        if (lateOccupant) row.addProperty("respawns",actor.respawns());
        row.addProperty("messages",actor.feedback());
        if (landingRace) {
            row.addProperty("landingEvents",landingEvents);
            row.addProperty("occupiedReturns",actor.count("return_occupied"));
        }
        if (spawnStatus) {
            row.addProperty("cancelled",actor.count("cancelled"));
            row.addProperty("returnTimeouts",actor.count("return_timeout"));
        }
        if (discovery || landingRace || spawnStatus) {
            row.addProperty("unvisited",actor.refusals());
            if (discovery && (why.equals("ask-status") || why.equals("unvisited-held") || why.equals("feedback-complete"))) {
                row.add("exitReplies",JSON.toJsonTree(actor.exitReplies()));
                row.add("peerExitReplies",JSON.toJsonTree((actor==first ? second : first).exitReplies()));
            }
            row.addProperty("arrived",actor.count("arrived"));
            row.addProperty("preparing",actor.count("preparing"));
            row.addProperty("occupied",actor.count("occupied"));
        }
        row.addProperty("vetoes",vetoes);
        row.addProperty("corrections",corrections);
        row.addProperty("transfers",transfers);
        row.addProperty("entryEvents",entryEvents);
        row.addProperty("refusedEntries",refusedEntries);
        if (island!=null) {
            row.addProperty("visited",ledger.earned(actor.getUUID(),island,VISIT));
            row.addProperty("discovered",ledger.earned(actor.getUUID(),island,DISCOVERY));
            var chunk=prison.getChunkSource().getChunkNow(exit.getX()>>4,exit.getZ()>>4);
            row.addProperty("loadedExit",chunk!=null && chunk.getBlockState(exit).is(PrisonContent.EXIT.get()));
            row.addProperty("atTrigger",actor.serverLevel()==prison && actor.blockPosition().equals(exit));
            row.addProperty("mainCenterLoaded",server.overworld().getChunkSource().getChunkNow(main.x()>>4,main.z()>>4)!=null);
        }
        row.add("queue",JSON.toJsonTree(PrisonServer.visitMetrics(actor)));
        row.add("travel",JSON.toJsonTree(PrisonServer.returnStatus(actor)));
        var samples=retry==null ? observations : retryObservations;
        if (samples.size()<256) samples.add(row);
        return row;
    }

    private void awaitingEvent(JourneyPlayer actor) {
        if (age()<2) return;
        var state=PrisonServer.returnStatus(actor);
        if (!actor.blockPosition().equals(exit) || actor.serverLevel()!=prison || state==null
                || !exit.toShortString().equals(state.contact()) || !state.pending()) {
            throw new IllegalStateException("Return stopped before "+phase+" at "+actor.position()
                    +" messages="+actor.feedback()+" state="+state);
        }
    }

    private int age() { return ticks-since; }
    private void next(Phase step) {
        phase=step;
        since=ticks;
        trace.add(ticks+" "+phase);
        if (!actions && step!=Phase.STAGE) {
            observe(first,"phase");
            observe(second,"phase");
        }
        write();
    }

    private void check(boolean ok,String name) {
        if (!ok) throw new IllegalStateException(name);
        checks.add(name);
    }

    private void error(Throwable failure) {
        failure.printStackTrace();
        if (!report.has("error")) report.addProperty("error",failure.toString());
    }

    private void stop(boolean success) {
        if (finished) return;
        finished=true;
        try {
            closeArrivalWatch();
            try { releaseSetup(); }
            catch (Throwable failure) { error(failure); success=false; }
            for (var actor:new JourneyPlayer[]{first,second}) {
                if (actor==null) continue;
                report.addProperty(actor.getScoreboardName(),actor.serverLevel().dimension().location()+" "
                        +actor.position()+" "+actor.feedback());
                report.add(actor.getScoreboardName()+"Metrics",new Gson().toJsonTree(PrisonServer.visitMetrics(actor)));
                try {
                    boolean watch=actions && report.has("expectedChalk") && actor==second;
                    boolean active;
                    try { active=watch && MarkAccess.current(actor,prison); }
                    finally { actor.logOut(); }
                    if (watch) {
                        report.addProperty("markAccessBeforeLogout",active);
                        boolean stale=MarkAccess.current(actor,prison);
                        report.addProperty("markAccessAfterLogout",stale);
                        check(!stale,"logout-retired-mark-authority");
                        if (success) check(active,"live-mark-owner-before-logout");
                    }
                }
                catch (Throwable failure) { error(failure); success=false; }
            }
            report.addProperty("remainingPlayers",server.getPlayerCount());
            report.addProperty("passed",success && server.getPlayerCount()==0);
            if (admitted) write();
        } finally {
            server.halt(false);
        }
    }

    private void write() {
        report.add("landingCosts",PrisonLandingCosts.snapshot());
        report.addProperty("tick",ticks);
        report.addProperty("phase",phase.name());
        try {
            var file=output.resolve(fixture+".json");
            if (actions) {
                Files.writeString(file,report.toString());
                return;
            }
            // Keep the last completed boundary if the process stops mid-write.
            var next=output.resolve(fixture+".json.next");
            Files.writeString(next,report.toString(),StandardOpenOption.CREATE_NEW);
            Files.move(next,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception failure) { throw new IllegalStateException("Could not retain journey report",failure); }
    }
}
