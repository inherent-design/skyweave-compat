package design.inherent.skyweaveprison;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.serialization.JsonOps;
import design.inherent.skyweaveprison.state.*;
import design.inherent.skyweaveprison.world.CourtNetwork;
import design.inherent.skyweaveprison.world.RoomDirectory;
import design.inherent.skyweaveprison.world.PrisonTerrain;
import design.inherent.skyweaveprison.world.LandingColumns;
import design.inherent.skyweaveprison.world.LandingPolicy;
import design.inherent.skyweaveprison.world.LandingSearch;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.LandingSearch.Reason;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Server-only authoring, physical exit interaction, and one bounded destination request per player. */
public final class PrisonServer {
    private PrisonServer() {}
    private static final TicketType<UUID> TICKET=TicketType.create("skyweave_prison_crossing",Comparator.comparing(UUID::toString),120);
    private static final TicketType<UUID> COLD_TICKET=TicketType.create("skyweave_prison_cold_crossing",
            Comparator.comparing(UUID::toString),PrisonChunkRequest.preparationTicks(true,false)+20);
    private static final Map<MinecraftServer,State> SERVERS=new IdentityHashMap<>();
    private static final CrossingGate<ServerPlayer,ServerLevel,DimensionTransition> CROSSINGS=new CrossingGate<>();
    static boolean admitTravel(ServerPlayer player,ResourceKey<Level> target) {
        return CROSSINGS.travel(player,player.serverLevel(),player.server.getLevel(target));
    }
    // Direct teleport overloads never carry the approved DimensionTransition.
    public static boolean crossingDenied(net.minecraft.world.entity.Entity entity,ServerLevel destination) {
        return entity.level()!=destination && (entity.level().dimension().equals(PrisonContent.DIMENSION)
                || destination.dimension().equals(PrisonContent.DIMENSION));
    }
    public static boolean transitionDenied(net.minecraft.world.entity.Entity entity,DimensionTransition transition) {
        return crossingDenied(entity,transition.newLevel()) && (!(entity instanceof ServerPlayer player)
                || !CROSSINGS.enter(player,player.serverLevel(),transition.newLevel(),transition));
    }
    public static boolean afterTravel(ServerPlayer player,DimensionTransition transition,boolean allowed) {
        return CROSSINGS.afterTravel(player,player.serverLevel(),transition.newLevel(),transition,
                crossingDenied(player,transition.newLevel()),allowed);
    }
    private static final int MAX_TRIPS=4;
    // Only an existing personal trip can be cancelled. Never suggest
    // cancelling when the player was refused at the server limit.
    static String admissionRefusal(String restriction,boolean pending,int active) {
        if (restriction!=null) return restriction;
        if (pending) return "busy";
        return active>=MAX_TRIPS ? "capacity" : null;
    }

    private static final class State {
        final Map<UUID,Trip> trips=new HashMap<>();
        final ExecutorService loader=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"prison-destination");t.setDaemon(true);return t;});
        // One independent metadata worker. A slow water sample must not
        // block visits, ticket dispatch or the server. Never run on rejection.
        final ExecutorService previews=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(MAX_TRIPS),r->Thread.ofPlatform().daemon().name("prison-preview").unstarted(r));
        final IslandTravel islands=new IslandTravel();
        long tick;
    }
    private static final class Trip {
        final UUID id=UUID.randomUUID();final ServerPlayer player;final ServerLevel source,destination;final Vec3 origin;
        BlockPos landing;final IslandTravel.Contact contact;final int requiredLevel;final long deadline;Set<ChunkPos> chunks;
        final EntryOrigin departure,returning;
        Vec3 arrival(){return returning==null?Vec3.atBottomCenterOf(landing):returning.point();}
        final LandingSearch search;
        final List<PrisonChunkRequest.Progress> requests=new ArrayList<>();
        final CourtNetwork.Socket entrance;
        final LandingPolicy policy;
        final LandingOwnership ownership;
        final net.minecraft.server.packs.resources.ResourceManager resources;
        final int ticketRadius;
        final TicketType<UUID> ticket;
        boolean ticketsHeld;volatile boolean active=true;CompletableFuture<?> loaded;
        Trip(ServerPlayer player,ServerLevel destination,BlockPos landing,int requiredLevel,long started,
             IslandTravel.Contact contact,LandingPolicy policy,CourtNetwork.Socket entrance,LandingColumns.Column retry,EntryOrigin returning) {
            this.contact=contact;this.requiredLevel=requiredLevel;
            resources=player.server.getResourceManager();
            if(contact==null)ownership=null;
            else {
                var g=(SpatialPrisonGenerator)player.serverLevel().getChunkSource().getGenerator();
                ownership=new LandingOwnership(g.islands(),g.providerIdentity(),contact.main());
            }
            this.entrance=entrance;
            this.player=player;source=player.serverLevel();origin=player.position();this.destination=destination;
            this.returning=returning;
            this.departure=contact==null && source!=destination && destination.dimension().equals(PrisonContent.DIMENSION)
                    ? EntryOrigin.capture(player,id):null;
            this.landing=landing;chunks=footprintChunks(player,arrival());
            boolean loaded=destination.getChunkSource().getChunkNow(landing.getX()>>4,landing.getZ()>>4)!=null;
            int preparation=PrisonChunkRequest.preparationTicks(contact!=null,loaded);
            this.deadline=Math.addExact(started,preparation);
            ticket=preparation>100 ? COLD_TICKET : TICKET;
            this.policy=policy;
            // Freeze before cold selection temporarily removes the footprint.
            // A later area must still fit a single chunk.
            ticketRadius=PrisonChunkRequest.radius(contact!=null,chunks.size());
            // Only an eligible, single-footprint return with extra areas
            // can defer the first ticket. Never generate terrain to decide.
            boolean cold=contact!=null && chunks.size()==1 && policy.additionalChunks()>0
                    && !loaded;
            search=contact==null ? null : new LandingSearch(contact.main(),
                    chunks.size()==1 ? policy : LandingPolicy.CENTER,cold,retry);
            if (cold) chunks=Set.of();
        }
    }
    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent e)->SERVERS.put(e.getServer(),new State()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Load e)->{
            if(e.getLevel() instanceof ServerLevel level&&level.dimension().equals(PrisonContent.DIMENSION))verifyGeneration(level);
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e)->{
            var level=e.getServer().getLevel(PrisonContent.DIMENSION);
            if(level!=null) {
                verifyGeneration(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e)->{
            var s=SERVERS.remove(e.getServer());
            if(s!=null)try {
                PrisonTicketRelease.runAllThen(List.copyOf(s.trips.values()),trip->finish(s,trip,"cancelled"),
                        ()->PrisonTicketRelease.run(List.<Runnable>of(s.loader::shutdownNow,s.previews::shutdownNow,s.islands::close),Runnable::run));
            } catch(RuntimeException failure) {
                com.mojang.logging.LogUtils.getLogger().error("Prison shutdown cleanup failed",failure);
            }
        });
        NeoForge.EVENT_BUS.addListener(PrisonServer::commands);
        NeoForge.EVENT_BUS.addListener(PrisonServer::tick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->{if(e.getEntity() instanceof ServerPlayer p){cancel(p);interruptSweep(p);if(!p.level().dimension().equals(PrisonContent.DIMENSION))EntryOrigin.clear(p);}});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.Clone e)->{
            if(e.getOriginal() instanceof ServerPlayer old && e.getEntity() instanceof ServerPlayer next)EntryOrigin.respawn(old,next);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{if(e.getEntity() instanceof ServerPlayer p) {
            cancel(p);
            var state=SERVERS.get(p.server);
            if(state!=null && currentOrAbsent(p))state.islands.disconnect(p.getUUID());
        }});
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e)->{
            if(e.getLevel() instanceof ServerLevel level) {
                var state=SERVERS.get(level.getServer());
                if (state!=null && level.dimension().equals(PrisonContent.DIMENSION)) state.islands.resetWorld();
                if(state!=null)for(var trip:List.copyOf(state.trips.values()))if(trip.source==level||trip.destination==level)finish(state,trip,"cancelled");
            }
        });
        PrisonProtection.register();
    }
    private static void verifyGeneration(ServerLevel level) {
        PrisonHooks.requireProtection();
        if(!(level.getChunkSource().getGenerator() instanceof PrisonTerrain))throw new IllegalStateException("Prison dimension requires its recorded prison generator");
        var fingerprint=profile(level);GenerationIdentity.verify(level,fingerprint);PrisonData.get(level.getServer()).verifyProfile(fingerprint);
        if (level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g && g.layoutRevision==3)
            g.bindNetwork(fingerprint,PrisonHooks.mainIslands.apply(level.getServer().overworld()));
    }
    public static String provider(ServerLevel level) {
        var encoded=ChunkGenerator.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE,level.registryAccess()),level.getChunkSource().getGenerator()).getOrThrow();
        return ResourceLocation.parse(encoded.getAsJsonObject().get("type").getAsString()).toString();
    }
    public static String profile(ServerLevel level) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
        var json=ChunkGenerator.CODEC.encodeStart(ops,level.getChunkSource().getGenerator()).getOrThrow();
        var additional=PrisonHooks.additionalProfile.apply(level);
        if (level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g && g.layoutRevision==3) {
            var overworld=level.getServer().overworld();
            if (level==overworld || overworld.getChunkSource().getGenerator() instanceof PrisonTerrain)
                throw new IllegalStateException("Prison requires an independent Overworld");
            var islands=PrisonHooks.mainIslands.apply(overworld);
            additional="court-network/1/"+profile(overworld)+"/"+PrisonHooks.islandSettings.apply(overworld)
                    + (islands==null ? "/empty" : "/"+islands.spacing()+"/"+islands.halo());
        }
        return GenerationFingerprint.of(level.getSeed(),json,additional);
    }
    public static boolean safe(ServerLevel level,ServerPlayer player,BlockPos feet) {
        return space(level,player,feet)==Reason.READY;
    }
    static Reason space(ServerLevel level,ServerPlayer player,BlockPos feet) {
        if(feet.getY()<=level.getMinBuildHeight()||feet.getY()+2>=level.getMaxBuildHeight()||!level.getWorldBorder().isWithinBounds(feet))return Reason.BOUNDS;
        var box=arrivalBox(player,feet);Set<ChunkPos> chunks;
        try{chunks=footprintChunks(player,feet);}catch(IllegalArgumentException unsupported){return Reason.FOOTPRINT;}
        for(var chunk:chunks)if(level.getChunkSource().getChunkNow(chunk.x,chunk.z)==null)return Reason.NOT_LOADED;
        int minX=net.minecraft.util.Mth.floor(box.minX),maxX=net.minecraft.util.Mth.floor(Math.nextDown(box.maxX));
        int minZ=net.minecraft.util.Mth.floor(box.minZ),maxZ=net.minecraft.util.Mth.floor(Math.nextDown(box.maxZ));
        int top=net.minecraft.util.Mth.floor(Math.nextDown(box.maxY));
        if(top>=level.getMaxBuildHeight())return Reason.BOUNDS;
        for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++) {
            var base=new BlockPos(x,feet.getY(),z);
            if(!level.getWorldBorder().isWithinBounds(base))return Reason.BOUNDS;
            if(!PrisonHooks.fixedTerrain.test(level,base))return Reason.MOVING;
            var support=level.getBlockState(base.below());
            if(unsafe(support))return Reason.UNSAFE;
            if(!support.getFluidState().isEmpty())return Reason.WET;
            if(!support.isFaceSturdy(level,base.below(),net.minecraft.core.Direction.UP))return Reason.UNSUPPORTED;
            for(int y=feet.getY();y<=top;y++) {
                var state=level.getBlockState(new BlockPos(x,y,z));
                if(unsafe(state))return Reason.UNSAFE;
                if(!state.getFluidState().isEmpty())return Reason.WET;
            }
        }
        return level.noCollision(player,box) ? Reason.READY : Reason.COLLISION;
    }
    private static boolean safe(ServerLevel level,ServerPlayer player,Vec3 point) {
        var feet=BlockPos.containing(point);
        if(feet.getY()<=level.getMinBuildHeight()||feet.getY()+2>=level.getMaxBuildHeight()||!level.getWorldBorder().isWithinBounds(feet))return false;
        var box=arrivalBox(player,point);Set<ChunkPos> chunks;
        try{chunks=footprintChunks(player,point);}catch(IllegalArgumentException unsupported){return false;}
        for(var chunk:chunks)if(level.getChunkSource().getChunkNow(chunk.x,chunk.z)==null)return false;
        int minX=net.minecraft.util.Mth.floor(box.minX),maxX=net.minecraft.util.Mth.floor(Math.nextDown(box.maxX));
        int minZ=net.minecraft.util.Mth.floor(box.minZ),maxZ=net.minecraft.util.Mth.floor(Math.nextDown(box.maxZ));
        int top=net.minecraft.util.Mth.floor(Math.nextDown(box.maxY));
        if(top>=level.getMaxBuildHeight())return false;
        for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++) {
            var base=new BlockPos(x,feet.getY(),z);
            if(!level.getWorldBorder().isWithinBounds(base)||!PrisonHooks.fixedTerrain.test(level,base))return false;
            var floor=BlockPos.containing(x,point.y-1e-6,z);
            var support=level.getBlockState(floor);
            if(unsafe(support)||!support.getFluidState().isEmpty())return false;
            if(floor.getY()==feet.getY()) {
                // Exact partial-height operator origin. Require a supporting face at that elevation.
                var shape=support.getCollisionShape(level,floor);
                if(shape.toAabbs().stream().noneMatch(b->Math.abs(b.maxY+floor.getY()-point.y)<1e-6
                        && b.minX+floor.getX()<=Math.max(box.minX,floor.getX())
                        && b.maxX+floor.getX()>=Math.min(box.maxX,floor.getX()+1)
                        && b.minZ+floor.getZ()<=Math.max(box.minZ,floor.getZ())
                        && b.maxZ+floor.getZ()>=Math.min(box.maxZ,floor.getZ()+1)))return false;
            } else if(!support.isFaceSturdy(level,floor,net.minecraft.core.Direction.UP))return false;
            for(int y=feet.getY();y<=top;y++) {
                var state=level.getBlockState(new BlockPos(x,y,z));
                if(unsafe(state)||!state.getFluidState().isEmpty())return false;
            }
        }
        return level.noCollision(player,box);
    }
    private static AABB arrivalBox(ServerPlayer player,Vec3 feet) {
        var standing=player.getDimensions(net.minecraft.world.entity.Pose.STANDING);
        double width=Math.max(standing.width(),player.getBoundingBox().getXsize()),depth=Math.max(standing.width(),player.getBoundingBox().getZsize());
        double height=Math.max(standing.height(),player.getBoundingBox().getYsize());
        return new AABB(feet.x-width/2,feet.y,feet.z-depth/2,
                feet.x+width/2,feet.y+height,feet.z+depth/2);
    }
    private static Set<ChunkPos> footprintChunks(ServerPlayer player,Vec3 feet) {
        var box=arrivalBox(player,feet);
        if(!Double.isFinite(box.getXsize()+box.getYsize()+box.getZsize())||box.getXsize()<=0||box.getZsize()<=0
                ||box.getXsize()>3||box.getZsize()>3||box.getYsize()>16)throw new IllegalArgumentException("Current player size exceeds this landing preparation budget");
        var chunks=new HashSet<ChunkPos>();
        int x0=net.minecraft.util.Mth.floor(box.minX)>>4,x1=net.minecraft.util.Mth.floor(Math.nextDown(box.maxX))>>4;
        int z0=net.minecraft.util.Mth.floor(box.minZ)>>4,z1=net.minecraft.util.Mth.floor(Math.nextDown(box.maxZ))>>4;
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)chunks.add(new ChunkPos(x,z));
        if(chunks.size()>4)throw new IllegalArgumentException("Landing preparation would exceed four chunks");
        return Set.copyOf(chunks);
    }
    // Vanilla collision can allow overlap with a pushable player. Check
    // the full standing box without changing the terrain-only safe() query.
    static boolean occupied(ServerLevel level,ServerPlayer player,BlockPos feet) {
        return occupied(level,player,Vec3.atBottomCenterOf(feet));
    }
    private static boolean occupied(ServerLevel level,ServerPlayer player,Vec3 feet) {
        return !level.getEntitiesOfClass(ServerPlayer.class,arrivalBox(player,feet),
                other->other!=player && other.isAlive() && !other.isSpectator()).isEmpty();
    }
    static AABB arrivalBox(ServerPlayer player,BlockPos feet) {
        var standing=player.getDimensions(net.minecraft.world.entity.Pose.STANDING);
        double width=Math.max(standing.width(),player.getBoundingBox().getXsize()),depth=Math.max(standing.width(),player.getBoundingBox().getZsize());
        double height=Math.max(standing.height(),player.getBoundingBox().getYsize());
        return new AABB(feet.getX()+.5-width/2,feet.getY(),feet.getZ()+.5-depth/2,
                feet.getX()+.5+width/2,feet.getY()+height,feet.getZ()+.5+depth/2);
    }
    private static Set<ChunkPos> footprintChunks(ServerPlayer player,BlockPos feet) {
        var box=arrivalBox(player,feet);
        if(!Double.isFinite(box.getXsize()+box.getYsize()+box.getZsize())||box.getXsize()<=0||box.getZsize()<=0
                ||box.getXsize()>3||box.getZsize()>3||box.getYsize()>16)throw new IllegalArgumentException("Current player size exceeds this landing preparation budget");
        var chunks=new HashSet<ChunkPos>();
        int x0=net.minecraft.util.Mth.floor(box.minX)>>4,x1=net.minecraft.util.Mth.floor(Math.nextDown(box.maxX))>>4;
        int z0=net.minecraft.util.Mth.floor(box.minZ)>>4,z1=net.minecraft.util.Mth.floor(Math.nextDown(box.maxZ))>>4;
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)chunks.add(new ChunkPos(x,z));
        if(chunks.size()>4)throw new IllegalArgumentException("Landing preparation would exceed four chunks");
        return Set.copyOf(chunks);
    }
    private static boolean unsafe(net.minecraft.world.level.block.state.BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.FIRE)||state.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)
                ||state.is(net.minecraft.world.level.block.Blocks.CACTUS)||state.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                ||state.is(net.minecraft.world.level.block.Blocks.WITHER_ROSE)||state.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW)
                ||state.is(net.minecraft.world.level.block.Blocks.CAMPFIRE)||state.is(net.minecraft.world.level.block.Blocks.SOUL_CAMPFIRE)
                ||state.is(net.minecraft.world.level.block.Blocks.END_PORTAL)||state.is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL)
                ||state.is(net.minecraft.world.level.block.Blocks.END_GATEWAY)
                ||state.is(net.minecraft.tags.TagKey.create(Registries.BLOCK,PrisonContent.id("unsafe_landings")));
    }
    static TravelBlocker traveller(ServerPlayer player) {
        if (!player.connection.hasChannel(PrisonChannel.TYPE)) return TravelBlocker.CLIENT;
        if (!player.isAlive() || player.isSleeping()) return TravelBlocker.REST;
        if (player.isPassenger()) return TravelBlocker.RIDING;
        if (player.isVehicle()) return TravelBlocker.PASSENGER;
        if (!player.getShoulderEntityLeft().isEmpty() || !player.getShoulderEntityRight().isEmpty())
            return TravelBlocker.SHOULDER;
        // Boats implement Leashable too. Inspect the same loaded neighbourhood
        // at admission, during preparation and after the teleport event.
        if (!player.level().getEntities(player,player.getBoundingBox().inflate(32),
                entity->entity instanceof net.minecraft.world.entity.Leashable leash
                        && leash.isLeashed() && leash.getLeashHolder()==player).isEmpty()) return TravelBlocker.LEAD;
        return TravelBlocker.carried(PrisonHooks.carriedAttachment.apply(player));
    }
    /** Server-thread diagnostic counters for a connected player. */
    public static design.inherent.skyweaveprison.world.VisitObservations.Metrics visitMetrics(ServerPlayer player) {
        var state=SERVERS.get(player.server);
        return state==null ? null : state.islands.metrics(player.getUUID());
    }

    private static PrisonChunkRequest.Readiness readiness(Trip trip) {
        var cache=trip.destination.getChunkSource();
        return PrisonChunkRequest.readiness(trip.loaded,trip.chunks,
                chunk->cache.getChunkNow(chunk.x,chunk.z)!=null,trip.destination::areEntitiesLoaded);
    }

    /** Server-side observation only. Does not inspect terrain or create a pending transfer. */
    public record ReturnStatus(String contact,String outcome,int activeTrips,boolean pending,
                               String destination,String readiness,long ticksLeft,LandingPolicy policy,
                               LandingSearch.Report search,List<PrisonChunkRequest.Sample> requests,String previewStage,
                               int ticketRadius,String ownershipStage,long ownershipQueryNanos) {}

    public static ReturnStatus returnStatus(ServerPlayer player) {
        var state=SERVERS.get(player.server);
        if (state==null) return null;
        var id=player.getUUID();
        var trip=state.trips.get(id);
        var position=state.islands.contact(id);
        return new ReturnStatus(position==null ? "" : position.toShortString(),state.islands.outcome(id),
                state.trips.size(),trip!=null,trip==null || trip.chunks.isEmpty() ? "" : trip.landing.toShortString(),
                trip==null ? "idle" : trip.chunks.isEmpty() ? "previewing" : readiness(trip).diagnostic,
                trip==null ? 0 : trip.deadline-state.tick,state.islands.landings(),
                trip!=null && trip.search!=null ? trip.search.report() : state.islands.latest(id),
                trip==null ? List.of() : trip.requests.stream().map(PrisonChunkRequest.Progress::snapshot).toList(),
                trip==null || trip.search==null ? "idle" : trip.search.previewStage(),
                trip==null || trip.chunks.isEmpty() ? 0 : trip.ticketRadius,
                trip==null || trip.ownership==null ? "idle" : trip.ownership.stage(),
                trip==null || trip.ownership==null ? -1 : trip.ownership.queryNanos());
    }

    /** Optional server diagnostic, independent of the saved search report. */
    public static MainIslands.PreviewStep previewStep(ServerPlayer player) {
        var state=SERVERS.get(player.server);
        var trip=state==null ? null : state.trips.get(player.getUUID());
        return trip==null || trip.search==null ? null : trip.search.previewStep();
    }

    public static void interruptSweep(ServerPlayer player) {
        var state=SERVERS.get(player.server);
        if(state==null || !currentOrAbsent(player))return;
        state.islands.reset(player.getUUID());
        // Native position changes can occur from inside a teleport listener.
        // The accepting path retires its trip before issuing its own teleport.
        cancel(player);
    }
    static boolean cross(ServerPlayer player,IslandTravel.Contact contact,LandingColumns.Column retry) {
        var main=contact.main();
        return request(player,player.server.overworld(),new BlockPos(main.x(),main.y(),main.z()),
                contact.command()?2:0,contact,null,retry,null);
    }

    private static boolean request(ServerPlayer player,ServerLevel destination,BlockPos landing,int requiredLevel,
            IslandTravel.Contact contact,CourtNetwork.Socket entrance,LandingColumns.Column retry,EntryOrigin returning) {
        var state=SERVERS.get(player.server);if(state==null){message(player,"unavailable");return false;}
        // The native handoff is no longer pending and cannot be cancelled
        // or replaced by a command dispatched inside the travel event.
        if (CROSSINGS.inFlight(player)) {message(player,"denied");return false;}
        var blocker=traveller(player);
        String refusal=admissionRefusal(blocker==null ? null : blocker.key,
                state.trips.containsKey(player.getUUID()),state.trips.size());
        if (refusal!=null) {
            if (contact!=null) state.islands.outcome(player.getUUID(),refusal,null);
            message(player,contact==null ? refusal : IslandTravel.feedback(refusal));
            return false;
        }
        var trip=new Trip(player,destination,landing,requiredLevel,state.tick,contact,state.islands.landings(),entrance,retry,returning);
        state.trips.put(player.getUUID(),trip);
        try {
            if (!trip.chunks.isEmpty()) prepare(state,trip);
            if (contact!=null) state.islands.outcome(player.getUUID(),"preparing",null);
            var preparing=Component.translatable("skyweave_prison.travel."+
                    (returning!=null?"returning":trip.departure!=null?"entering":"preparing"));
            if(trip.ticket==COLD_TICKET)preparing.append(" ")
                    .append(Component.translatable("skyweave_prison.travel.cold_wait"));
            player.sendSystemMessage(preparing.append(" ").append(link("cancel","cancel "+trip.id)));
            return true;
        }catch(RuntimeException error){finish(state,trip,"unavailable");return false;}
    }

    private static void prepare(State state,Trip trip) {
        var destination=trip.destination;
        trip.requests.clear();
        var futures=new ArrayList<CompletableFuture<?>>();
        trip.ticketsHeld=true;
        for(var chunk:trip.chunks) {
            destination.getChunkSource().addRegionTicket(trip.ticket,chunk,trip.ticketRadius,trip.id);
            var progress=new PrisonChunkRequest.Progress();
            trip.requests.add(progress);
            futures.add(PrisonChunkRequest.full(destination,chunk,state.loader,()->trip.active,progress));
        }
        trip.loaded=CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
    }

    /** Preserve one exact ticket footprint. No per-area deadline reset, no
     * redirection after authorization, and no additional tickets for wide bodies. */
    private static boolean resolve(State state,Trip trip) {
        var actor=trip.player;
        if (trip.resources!=actor.server.getResourceManager() || !trip.policy.equals(state.islands.landings())) {
            finish(state,trip,"stale");
            return false;
        }
        // Movement, contact and deadline checks still run on every tick.
        // Avoid another synchronous provider lookup while a preview runs.
        if (trip.search.waitingForPreview()) return false;
        if (!trip.contact.current(actor,trip.destination)) {
            finish(state,trip,"stale");
            return false;
        }
        boolean choosing=trip.search.choosingFirstArea();
        var decision=trip.search.advanceAsync(column->{
            if (choosing) throw new IllegalStateException("Inspection before destination preparation");
            var at=new BlockPos(column.x(),trip.landing.getY(),column.z());
            if (!footprintChunks(actor,at).equals(trip.chunks))
                return new LandingSearch.Finding(LandingSearch.Reason.FOOTPRINT,0);
            return trip.contact.inspect(actor,trip.destination,column,trip.ownership,state.previews);
        },column->{
            var at=new BlockPos(column.x(),trip.landing.getY(),column.z());
            if (footprintChunks(actor,at).size()!=1 || !trip.destination.getWorldBorder().isWithinBounds(at))
                return CompletableFuture.completedFuture(new LandingSearch.Prediction(column,false,0,0));
            return LandingSearch.Prediction.submit(state.previews,trip.contact.surface(actor),trip.contact.main(),column,choosing);
        });
        // A provider call must not rearm a trip retired during this batch.
        if (!trip.active || state.trips.get(actor.getUUID())!=trip) return false;
        switch (decision.step()) {
            case CONTINUE -> { return false; }
            case EXHAUSTED -> { finish(state,trip,"no_landing"); return false; }
            case PREPARE -> {
                var next=new BlockPos(decision.column().x(),trip.contact.main().y(),decision.column().z());
                var chunks=footprintChunks(actor,next);
                if (chunks.size()!=1 || trip.chunks.size()!=(choosing ? 0 : 1)
                        || !trip.destination.getWorldBorder().isWithinBounds(next)) {
                    finish(state,trip,"unsafe");
                    return false;
                }
                if(!release(trip)) { finish(state,trip,"unavailable");return false; }
                trip.chunks=chunks;
                trip.landing=next;
                prepare(state,trip);
                return false;
            }
            case FOUND -> {
                trip.landing=new BlockPos(decision.column().x(),decision.y(),decision.column().z());
                return true;
            }
        }
        throw new IllegalStateException("Unknown landing result");
    }
    // Lifecycle cleanup is silent when there is nothing left to cancel.
    private static boolean currentOrAbsent(ServerPlayer player) {
        var current=player.server.getPlayerList().getPlayer(player.getUUID());
        return current==null || current==player;
    }

    public static void cancel(ServerPlayer player) {
        var state=SERVERS.get(player.server);
        var trip=state==null ? null : state.trips.get(player.getUUID());
        if(trip!=null && trip.active && trip.player==player)finish(state,trip,"cancelled");
    }

    private static void tick(ServerTickEvent.Post event) {
        var state=SERVERS.get(event.getServer());if(state==null)return;state.tick++;
        var prison=event.getServer().getLevel(PrisonContent.DIMENSION);
        if (prison!=null && prison.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g && g.layoutRevision==3) {
            state.islands.prepare(g,event.getServer().getResourceManager());
            for (var player : event.getServer().getPlayerList().getPlayers()) state.islands.tick(player,state.tick,g);
        }
        for(var trip:List.copyOf(state.trips.values())) {
            if(!trip.active)continue;
            if(trip.requiredLevel>0 && !trip.player.hasPermissions(trip.requiredLevel)){finish(state,trip,"denied");continue;}
            if(state.tick>trip.deadline){finish(state,trip,"timeout");continue;}
            if(trip.player.isRemoved()||trip.player.serverLevel()!=trip.source||trip.player.position().distanceToSqr(trip.origin)>4||traveller(trip.player)!=null){finish(state,trip,"cancelled");continue;}
            if(trip.contact!=null && !trip.contact.stillInside(trip.player)) {
                finish(state,trip,"cancelled");continue;
            }
            // Keep the cursor and its original deadline while entity data
            // catches up. Collision checks must see the saved occupants.
            if (trip.search==null || !trip.search.choosingFirstArea()) {
                var ready=readiness(trip);
                if(ready==PrisonChunkRequest.Readiness.FAILED){finish(state,trip,"unavailable");continue;}
                if(ready!=PrisonChunkRequest.Readiness.READY)continue;
            }
            if(trip.contact!=null) {
                try {
                    if (!resolve(state,trip)) continue;
                } catch(RuntimeException error) {
                    com.mojang.logging.LogUtils.getLogger().warn("Prison landing check failed for {}",trip.player.getUUID(),error);
                    finish(state,trip,"unavailable");continue;
                }
            } else if(!trip.player.hasPermissions(trip.requiredLevel)){finish(state,trip,"denied");continue;}
            if(!sameFootprint(trip)){finish(state,trip,"unsafe");continue;}
            try {
                if (!currentEntrance(trip)) {finish(state,trip,"stale");continue;}
            } catch (RuntimeException error) {
                com.mojang.logging.LogUtils.getLogger().warn("Prison chamber check failed for {}",trip.player.getUUID(),error);
                finish(state,trip,"unavailable");continue;
            }
            if(occupied(trip.destination,trip.player,trip.arrival())){finish(state,trip,"occupied");continue;}
            if(!safe(trip.destination,trip.player,trip.arrival())){finish(state,trip,"unsafe");continue;}
            if (trip.contact!=null) state.islands.outcome(trip.player.getUUID(),"event",trip.search);
            var hook=net.neoforged.neoforge.event.EventHooks.onEntityTeleportCommand(trip.player,trip.arrival().x,trip.arrival().y,trip.arrival().z);
            if(hook.isCanceled()||hook.getTargetX()!=trip.arrival().x||hook.getTargetY()!=trip.arrival().y||hook.getTargetZ()!=trip.arrival().z){finish(state,trip,"denied");continue;}
            if (!trip.active || state.trips.get(trip.player.getUUID())!=trip) continue;
            String refusal=arrivalRefusal(state,trip);
            if (refusal!=null) {finish(state,trip,refusal);continue;}
            if (!trip.active || state.trips.get(trip.player.getUUID())!=trip) continue;
            // Retire the request before native dimension events can reenter cancellation.
            state.trips.remove(trip.player.getUUID(),trip);trip.active=false;
            boolean moved;
            PrisonNativeMove.Result result;
            try {
                if(trip.source==trip.destination)result=PrisonNativeMove.run(()->trip.player.teleportTo(trip.destination,trip.arrival().x,trip.arrival().y,trip.arrival().z,Set.of(),trip.returning==null?trip.player.getYRot():trip.returning.yaw(),trip.returning==null?trip.player.getXRot():trip.returning.pitch()));
                else {
                    var transition=new DimensionTransition(trip.destination,
                            trip.arrival(),Vec3.ZERO,trip.returning==null?trip.player.getYRot():trip.returning.yaw(),trip.returning==null?trip.player.getXRot():trip.returning.pitch(),
                            DimensionTransition.DO_NOTHING);
                    try (var permit=CROSSINGS.open(trip.player,trip.source,trip.destination,transition,
                            ()->arrivalRefusal(state,trip))) {
                        result=PrisonNativeMove.run(()->trip.player.changeDimension(transition)==trip.player);
                        refusal=permit.refusal();
                    }
                }
                if(result.failure()!=null)com.mojang.logging.LogUtils.getLogger().error(
                        "Prison native crossing callback failed for request {}",trip.id,result.failure());
                moved=result.accepted()&&atDestination(trip);
            }
            finally {
                // Location accounting follows the confirmed native location even
                // if a callback or a later cleanup reports a failure.
                try { recordArrival(trip); }
                finally {
                    try { retireMetadata(trip); }
                    finally { release(trip); }
                }
            }
            if(result.failure()!=null) {
                if(trip.contact!=null)state.islands.outcome(trip.player.getUUID(),"uncertain",trip.search);
                if(!trip.player.isRemoved())message(trip.player,"uncertain");
                continue;
            }
            if (!moved && refusal!=null && trip.player.serverLevel()==trip.source) {
                if (trip.contact!=null) state.islands.outcome(trip.player.getUUID(),refusal,trip.search);
                if (!trip.player.isRemoved())
                    message(trip.player,trip.contact==null ? refusal : IslandTravel.feedback(refusal));
                continue;
            }
            if (trip.contact!=null) state.islands.outcome(trip.player.getUUID(),moved ? "arrived" : "rejected",trip.search);
            if(moved){trip.player.setDeltaMovement(Vec3.ZERO);trip.player.fallDistance=0;
                if(trip.departure!=null){
                    trip.player.sendSystemMessage(Component.translatable("skyweave_prison.travel.entered").append(" ").append(link("exit","exit entry")));
                }else{
                    if(trip.returning!=null)trip.player.sendSystemMessage(Component.translatable("skyweave_prison.travel.returned",trip.destination.dimension().location().toString()));
                    else message(trip.player,"arrived");
                }
            }
            else message(trip.player,trip.player.serverLevel()==trip.source&&trip.player.position().distanceToSqr(trip.origin)<.01?"denied":"uncertain");
        }
    }
    // Both event boundaries protect the exact selected floor. The ticket is
    // retained until native travel returns, even after removal from trips.
    private static String arrivalRefusal(State state,Trip trip) {
        var player=trip.player;
        try {
            if (SERVERS.get(player.server)!=state || state.tick>trip.deadline
                    || player.isRemoved() || player.serverLevel()!=trip.source
                    || player.connection==null || !player.connection.getConnection().isConnected()
                    || player.server.getPlayerList().getPlayer(player.getUUID())!=player
                    || trip.source.getEntity(player.getUUID())!=player
                    || player.server.getLevel(trip.destination.dimension())!=trip.destination
                    || player.position().distanceToSqr(trip.origin)>4 || traveller(player)!=null
                    || !sameFootprint(trip)
                    || trip.contact!=null && (trip.resources!=player.server.getResourceManager()
                        || !trip.policy.equals(state.islands.landings()))) return "stale";
            if (readiness(trip)!=PrisonChunkRequest.Readiness.READY) return "unavailable";
            if (occupied(trip.destination,player,trip.arrival())) return "occupied";
            return authorizedAfterEvent(trip) ? null : "stale";
        } catch (RuntimeException error) {
            com.mojang.logging.LogUtils.getLogger().warn("Prison arrival check failed for {}",player.getUUID(),error);
            return "unavailable";
        }
    }

    private static boolean authorizedAfterEvent(Trip trip) {
        if(trip.returning!=null && !trip.returning.equals(EntryOrigin.read(trip.player)))return false;
        if (trip.contact!=null) return trip.contact.confirms(trip.player,trip.destination,trip.landing,trip.ownership);
        return trip.player.hasPermissions(trip.requiredLevel)
                && currentEntrance(trip) && safe(trip.destination,trip.player,trip.arrival());
    }

    // Only the explicit chamber command binds to a particular generated
    // exit. A stale listing must never become an arbitrary teleport.
    private static boolean currentEntrance(Trip trip) {
        var entrance=trip.entrance;
        if (entrance==null) return true;
        var main=entrance.main();
        var exit=new BlockPos(main.blockX(),entrance.exitY(),main.blockZ());
        if (trip.destination!=trip.player.server.getLevel(PrisonContent.DIMENSION)
                || !(trip.destination.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator generator)
                || !trip.landing.equals(new BlockPos(entrance.approachX(),exit.getY(),exit.getZ()))) return false;
        var chunk=trip.destination.getChunkSource().getChunkNow(exit.getX()>>4,exit.getZ()>>4);
        var provider=generator.islands();
        return chunk!=null && chunk.getBlockState(exit).is(PrisonContent.EXIT.get())
                && entrance.equals(generator.socketAt(exit)) && provider!=null
                && provider.accepts(main);
    }

    private static void finish(State state,Trip trip,String reason) {
        if(!trip.active)return;trip.active=false;state.trips.remove(trip.player.getUUID(),trip);
        release(trip);
        retireMetadata(trip);
        if (trip.contact!=null) {
            state.islands.outcome(trip.player.getUUID(),reason,trip.search);
            if ("timeout".equals(reason))
                state.islands.timedOut(trip.player.getUUID(),trip.contact,trip.policy,trip.search,state.tick);
        }
        if(!trip.player.isRemoved())
            message(trip.player,trip.contact==null ? reason : IslandTravel.feedback(reason));
    }
    private static void retireMetadata(Trip trip) {
        PrisonTicketRelease.run(List.<Runnable>of(
                ()->{if(trip.search!=null)trip.search.retire();},
                ()->{if(trip.ownership!=null)trip.ownership.close();}),Runnable::run);
    }
    private static boolean atDestination(Trip trip) {
        return trip.player.serverLevel()==trip.destination && trip.player.position().distanceToSqr(trip.arrival())<.01;
    }
    private static void recordArrival(Trip trip) {
        if(!atDestination(trip))return;
        if(trip.departure!=null)trip.departure.commit(trip.player);
        else if(!trip.destination.dimension().equals(PrisonContent.DIMENSION))EntryOrigin.clear(trip.player);
    }
    private static boolean release(Trip trip) {
        if(!trip.ticketsHeld)return true;
        trip.ticketsHeld=false;
        try {
            PrisonTicketRelease.run(trip.chunks,chunk->
                    trip.destination.getChunkSource().removeRegionTicket(trip.ticket,chunk,trip.ticketRadius,trip.id));
            return true;
        } catch(RuntimeException failure) {
            // Every removal was attempted. Never grow a new area after a
            // partial release; an already committed arrival keeps its origin.
            com.mojang.logging.LogUtils.getLogger().error(
                    "Prison ticket cleanup failed for request {}; remaining tickets retain their finite expiry",trip.id,failure);
            return false;
        }
    }
    private static boolean sameFootprint(Trip trip) {
        try{return footprintChunks(trip.player,trip.arrival()).equals(trip.chunks);}catch(IllegalArgumentException unsupported){return false;}
    }
    static void message(ServerPlayer player,String key){player.sendSystemMessage(Component.translatable(key.startsWith("skyweave_")?key:"skyweave_prison.travel."+key));}
    private static int queueEntry(CommandSourceStack source,Callable<Boolean> action) {
        try {
            return action.call() ? 1 : 0;
        } catch (Exception error) {
            source.sendFailure(Component.translatable("skyweave_prison.authoring.failed",error.getMessage()));
            return 0;
        }
    }
    private static int authorFeedback(CommandSourceStack source,Callable<Component> action) {
        return authorFeedback(source,AuthorReply.RESULT,action);
    }
    private static int authorFeedback(CommandSourceStack source,AuthorReply reply,Callable<Component> action) {
        try {
            var result=action.call();
            source.sendSuccess(()->reply.message(result),reply.informAdmins);
            return 1;
        }
        catch(Exception error){source.sendFailure(Component.translatable("skyweave_prison.authoring.failed",error.getMessage()));return 0;}
    }
    private static int exitStatus(ServerPlayer player) {
        String reply="unavailable";
        var state=SERVERS.get(player.server);
        if(state!=null && player.server.getPlayerList().getPlayer(player.getUUID())==player) try {
            var trip=state.trips.get(player.getUUID());
            if(trip!=null && trip.active && trip.player==player) {
                String kind=trip.returning!=null ? "returning" : trip.departure!=null ? "entering"
                        : trip.contact!=null ? "preparing" : "pending";
                player.sendSystemMessage(Component.translatable("skyweave_prison.status."+kind)
                        .append(" ").append(link("cancel","cancel "+trip.id)));
                return 1;
            }
            if(!player.level().dimension().equals(PrisonContent.DIMENSION))reply="idle";
            else {
                reply=ExitStatus.inspect(player,state.islands,false,null,state.tick);
                if(reply.equals("away") && player.hasPermissions(2) && EntryOrigin.read(player)!=null) {
                    player.sendSystemMessage(Component.translatable("skyweave_prison.status.operator_ready")
                            .append(" ").append(link("exit","exit entry")));
                    return 1;
                }
            }
        } catch(RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().debug("Could not inspect Prison exit",failure);
        }
        player.sendSystemMessage(Component.translatable("skyweave_prison.status."+reply));
        return 1;
    }

    static Component entrySuggestion(CourtNetwork.Socket socket) {
        var main=socket.main();
        String command="/skyweave prison enter court "+main.blockX()+" "+socket.exitY()+" "+main.blockZ();
        return Component.literal(command).withStyle(style->style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,command)));
    }

    static Component roomSuggestion(CourtNetwork.Socket socket,RoomDirectory.Level level) {
        var main=socket.main();
        var command="/skyweave prison guide rooms "+main.blockX()+" "+socket.exitY()+" "+main.blockZ()+" "+level.argument();
        return Component.literal(command).withStyle(style->style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,command)));
    }

    static Component roomPage(CourtNetwork.Socket socket,RoomDirectory.Level level,
                              List<RoomDirectory.Door> doors,int verticalOffset) {
        int ground=17+verticalOffset;
        String facing=RoomDirectory.heading(socket);
        var rows=Component.literal(level.label()+" rooms at Y"+(ground+level.floor(socket))+". Face "+facing+
                " at Y"+ground+".");
        rows.append("\n").append(RoomDirections.hallLink(socket,level,false))
                .append("  ").append(RoomDirections.hallLink(socket,level,true));
        for (var other:RoomDirectory.Level.available(socket)) if (other!=level)
            rows.append("  ").append(RoomDirections.floorLink(socket,other));

        var climb="Climb to Y"+(ground+6);
        for (var band:RoomDirectory.Level.available(socket))
            if (band.ordinal()>0 && band.ordinal()<=level.ordinal()) climb+=", Y"+(ground+band.floor(socket));
        int side=0,number=0;
        for (var door:doors) {
            if (side!=door.side()) {
                side=door.side();
                var stair=door.firstStair();
                rows.append(Component.literal("\n"+(side>0 ? "Left" : "Right")+" stair at "+
                        stair.x()+" "+(stair.y()+verticalOffset)+" "+stair.z()+"  "+climb)
                        .withStyle(ChatFormatting.GOLD));
            }
            var at=door.entrance();
            var line=door.name()+"  "+at.x()+" "+(at.y()+verticalOffset)+" "+at.z();
            rows.append("\n").append(RoomDirections.link(socket,level,++number,false,line));
        }
        return rows;
    }

    private static ArgumentBuilder<CommandSourceStack,?> roomWalk(ArgumentBuilder<CommandSourceStack,?> target,
            RoomDirectory.Level floor,RoomDirections out,RoomDirections back) {
        return target.executes(c->listRooms(c,floor,out,false))
                .then(Commands.literal("next").executes(c->listRooms(c,floor,out,true)))
                .then(Commands.literal("back").executes(c->listRooms(c,floor,back,false))
                        .then(Commands.literal("next").executes(c->listRooms(c,floor,back,true))));
    }

    private static int listRooms(com.mojang.brigadier.context.CommandContext<CommandSourceStack> command,
                                 RoomDirectory.Level floor,RoomDirections directions,boolean next) {
        return authorFeedback(command.getSource(),AuthorReply.GUIDE,()->{
            var level=command.getSource().getServer().getLevel(PrisonContent.DIMENSION);
            if (level==null || !(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g)
                    || g.islands()==null) throw new IllegalStateException("No bound main-island chambers");
            var exit=new BlockPos(IntegerArgumentType.getInteger(command,"exit_x"),
                    IntegerArgumentType.getInteger(command,"exit_y"),IntegerArgumentType.getInteger(command,"exit_z"));
            var socket=g.socketAt(exit);
            if (socket==null) throw new IllegalArgumentException("Use the exact exit coordinates from /prison guide courts");
            var doors=g.roomDoors(socket,floor);
            int offset=g.profile.verticalOffset();
            if (directions==RoomDirections.PAGE) return roomPage(socket,floor,doors,offset);
            RoomDirections.Hints hints=(row,hint)->row.withStyle(style->
                    style.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,hint)));
            var route=directions==RoomDirections.HALL || directions==RoomDirections.ENTRY
                    ? directions.hall(socket,floor)
                    : directions.guide(socket,floor,doors,IntegerArgumentType.getInteger(command,"door"));
            if (!next) return route.describe(offset,hints);
            var player=command.getSource().getPlayerOrException();
            if (player.serverLevel()!=level || !player.onGround() || player.isPassenger() || !player.isAlive())
                throw new IllegalArgumentException("Stand on the route inside the Prison");
            return route.next(player.getBlockX(),player.getY(),player.getBlockZ(),offset,hints);
        });
    }

    static String crossingDirections(CourtNetwork.Crossing c) {
        var axis=c.alongX() ? "east or west" : "north or south";
        var lower=c.alongX() ? (c.lowerSide()>0 ? "south" : "north") : (c.lowerSide()>0 ? "west" : "east");
        return "Glass ceiling at "+c.x()+" 49 "+c.z()+". Walk 24 blocks "+axis+
                ". Take the "+lower+" branch for Y55 or the opposite branch for Y61. The stairs meet above the glass.";
    }

    private static int listCourts(com.mojang.brigadier.context.CommandContext<CommandSourceStack> command,
                                  boolean housing) {
        return authorFeedback(command.getSource(),()->{
            var level=command.getSource().getServer().getLevel(PrisonContent.DIMENSION);
            if (level==null || !(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g)
                    || g.layoutRevision!=3) throw new IllegalStateException("This world has no court network");
            var district=g.district(IntegerArgumentType.getInteger(command,"region_x"),
                    IntegerArgumentType.getInteger(command,"region_z"));
            var rows=Component.empty();
            if (district.sockets().isEmpty()) rows.append("No main-island chambers in this region");
            for (var socket:district.sockets()) {
                var a=socket.main();
                if (!rows.getSiblings().isEmpty()) rows.append("\n");
                rows.append("Exit "+a.blockX()+" "+socket.exitY()+" "+a.blockZ()+" to island center "+a.x()+" "+a.y()+" "+a.z()
                        +", court height "+socket.height());
                rows.append("\n").append(entrySuggestion(socket));
                if (!housing) continue;
                if (socket.rise()>0) rows.append("\nDescend "+(socket.rise()/12)+" flights to the hall at Y49.");
                rows.append("\nWalk "+RoomDirectory.heading(socket)
                        +" to the court. Take the first crossing.");
                for (var wing:g.housingDoors(socket)) {
                    var door=wing.point(0,0,0);
                    String style=switch (wing.family()) {
                        case "gallery" -> "stacked gallery";
                        case "double" -> "double-loaded cells";
                        case "split" -> "split-level cells";
                        case "dorm" -> "dormitory";
                        default -> wing.family();
                    };
                    rows.append("\n"+(wing.side()>0 ? "Left" : "Right")
                            +(socket.shape()!=null ? ", band "+(1+(wing.floor()-6)/socket.shape().separation()) : wing.floor()==66 ? ", up both long stairs" : "")+" for "+style
                            +" at "+door.x()+" "+(door.y()+g.profile.verticalOffset())+" "+door.z());
                }
                rows.append("\n").append(roomSuggestion(socket,RoomDirectory.Level.LOWER));
            }
            for (var crossing:district.crossings()) rows.append("\n"+crossingDirections(crossing));
            return rows;
        });
    }

    private static Component link(String label,String args) {
        return Component.translatable("skyweave_prison.action."+label).withStyle(style->style
                .withColor(net.minecraft.ChatFormatting.AQUA)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(
                        net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND,"/skyweave prison "+args)));
    }
    private static int cancelOwn(ServerPlayer player,UUID id) {
        var state=SERVERS.get(player.server);
        var trip=state==null?null:state.trips.get(player.getUUID());
        if(trip==null || trip.player!=player || id!=null && !trip.id.equals(id)) {
            message(player,id==null?"no_pending":"idle");return 0;
        }
        finish(state,trip,"cancelled");return 1;
    }
    private static int exit(ServerPlayer player) {
        if(!player.hasPermissions(2)||!player.level().dimension().equals(PrisonContent.DIMENSION)) {
            message(player,"inside");return 0;
        }
        var origin=EntryOrigin.read(player);
        if(origin==null){message(player,"no_origin");return 0;}
        var level=player.server.getLevel(origin.dimension());
        if(level==null){message(player,"unavailable");return 0;}
        return request(player,level,BlockPos.containing(origin.point()),2,null,null,null,origin)?1:0;
    }
    private static void commands(RegisterCommandsEvent event) {
        var root=Commands.literal("prison")
                .executes(c->PrisonCommands.player(c.getSource())?exitStatus(c.getSource().getPlayerOrException()):PrisonCommands.help(c.getSource()));
        root.then(Commands.literal("help").executes(c->PrisonCommands.help(c.getSource())));
        root.then(Commands.literal("exit").requires(PrisonCommands::operator)
                .executes(c->PrisonCommands.cross(c.getSource().getPlayerOrException()))
                .then(Commands.literal("entry").executes(c->exit(c.getSource().getPlayerOrException()))));
        root.then(Commands.literal("visits").requires(PrisonCommands::player).executes(c->{
            var player=c.getSource().getPlayerOrException();
            var counts=PrisonData.get(player.server).ledger().history(player.getUUID());
            player.sendSystemMessage(Component.translatable("skyweave_prison.history",counts.visits(),counts.discoveries()));return 1;
        }));
        root.then(Commands.literal("status").requires(PrisonCommands::player).executes(c->PrisonCommands.player(c.getSource())?exitStatus(c.getSource().getPlayerOrException()):PrisonCommands.help(c.getSource())));
        root.then(Commands.literal("cancel").requires(PrisonCommands::player).executes(c->cancelOwn(c.getSource().getPlayerOrException(),null))
                .then(Commands.argument("trip",UuidArgument.uuid()).executes(c->cancelOwn(c.getSource().getPlayerOrException(),UuidArgument.getUuid(c,"trip")))));
        root.then(Commands.literal("enter").requires(PrisonCommands::operator).executes(c->enter(c.getSource(),0,0))
                .then(Commands.literal("court")
                    .then(Commands.argument("exit_x",IntegerArgumentType.integer(-3750000,3749999))
                    .then(Commands.argument("exit_y",IntegerArgumentType.integer(49,97))
                    .then(Commands.argument("exit_z",IntegerArgumentType.integer(-3750000,3749999))
                        .executes(c->enterCourt(c.getSource(),new BlockPos(IntegerArgumentType.getInteger(c,"exit_x"),
                                IntegerArgumentType.getInteger(c,"exit_y"),IntegerArgumentType.getInteger(c,"exit_z"))))))))
                .then(Commands.argument("region_x",IntegerArgumentType.integer(-200000,200000))
                    .then(Commands.argument("region_z",IntegerArgumentType.integer(-200000,200000)).executes(c->enter(c.getSource(),IntegerArgumentType.getInteger(c,"region_x"),IntegerArgumentType.getInteger(c,"region_z"))))));
        root.then(Commands.literal("test").requires(s->PrisonCommands.operator(s) && s.hasPermission(3)
                && s.getEntity() instanceof ServerPlayer p && p.hasPermissions(3))
                .then(Commands.literal("return").then(Commands.argument("position",BlockPosArgument.blockPos()).executes(c->{
                    var player=c.getSource().getPlayerOrException();
                    if(player.serverLevel().dimension()!=PrisonContent.DIMENSION){message(player,"inside");return 0;}
                    return request(player,player.server.overworld(),BlockPosArgument.getBlockPos(c,"position"),3,null,null,null,null)?1:0;
                }))));
        var inspect=Commands.literal("inspect").requires(PrisonCommands::operator)
                .executes(c->PrisonCommands.inspect(c.getSource(),"room"));
        for(String kind:List.of("connections","block","loot","exit"))
            inspect.then(Commands.literal(kind).executes(c->PrisonCommands.inspect(c.getSource(),kind)));
        root.then(inspect);
        var guide=Commands.literal("guide").requires(source->source.hasPermission(2))
                .executes(c->PrisonCommands.guide(c.getSource()));
        guide.then(Commands.literal("exits").requires(PrisonCommands::operator).executes(c->PrisonCommands.exits(c.getSource(),128))
                .then(Commands.argument("radius",IntegerArgumentType.integer(1,512))
                    .executes(c->PrisonCommands.exits(c.getSource(),IntegerArgumentType.getInteger(c,"radius")))));
        guide.then(Commands.literal("courts").requires(source->source.hasPermission(2))
                .then(Commands.argument("region_x",IntegerArgumentType.integer(-14649,14648))
                .then(Commands.argument("region_z",IntegerArgumentType.integer(-14649,14648))
                        .executes(c->listCourts(c,false))
                        .then(Commands.literal("housing").executes(c->listCourts(c,true))))));
        var roomZ=Commands.argument("exit_z",IntegerArgumentType.integer(-3750000,3749999));
        var here=Commands.literal("here").requires(PrisonCommands::operator).executes(c->PrisonCommands.roomsHere(c.getSource(),null));
        for (var floor:RoomDirectory.Level.values()) {
            here.then(Commands.literal(floor.argument()).executes(c->PrisonCommands.roomsHere(c.getSource(),floor)));
            roomZ.then(Commands.literal(floor.argument()).executes(c->listRooms(c,floor,RoomDirections.PAGE,false))
                    .then(roomWalk(Commands.literal("hall"),floor,RoomDirections.HALL,RoomDirections.ENTRY))
                    .then(roomWalk(Commands.argument("door",IntegerArgumentType.integer(1,32)).suggests((ctx,builder)->PrisonCommands.doors(ctx,builder,floor)),
                            floor,RoomDirections.OUT,RoomDirections.BACK)));
        }
        guide.then(Commands.literal("rooms").then(here).requires(source->source.hasPermission(2))
                .then(Commands.argument("exit_x",IntegerArgumentType.integer(-3750000,3749999))
                .then(Commands.argument("exit_y",IntegerArgumentType.integer(49,97)).then(roomZ))));
        root.then(guide);
        var dispatcher=event.getDispatcher();
        var shared=dispatcher.getRoot().getChild("skyweave");
        if(shared==null || shared.getChild("prison")==null)
            dispatcher.register(Commands.literal("skyweave").then(root));
        if(dispatcher.getRoot().getChild("prison")==null)dispatcher.register(root);
    }

    private static int enterCourt(CommandSourceStack source,BlockPos exit) {
        return queueEntry(source,()->{
            var player=source.getPlayerOrException();
            var level=player.server.getLevel(PrisonContent.DIMENSION);
            if (level==null || !(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator generator)
                    || generator.islands()==null) throw new IllegalStateException("No bound main-island chambers");
            var socket=generator.socketAt(exit);
            if (socket==null) throw new IllegalArgumentException("Use the exact exit coordinates from /prison guide courts");
            var approach=new BlockPos(socket.approachX(),exit.getY(),exit.getZ());
            return request(player,level,approach,2,null,socket,null,null);
        });
    }
    private static int enter(CommandSourceStack source,int regionX,int regionZ) {
        return queueEntry(source,()->{
            var player=source.getPlayerOrException();var level=player.server.getLevel(PrisonContent.DIMENSION);
            if(level==null||!(level.getChunkSource().getGenerator() instanceof PrisonTerrain generator))throw new IllegalStateException("The prison dimension data pack is not enabled");
            var entry=generator.entry(regionX,regionZ);
            return request(player,level,new BlockPos(entry.x(),entry.y(),entry.z()),2,null,null,null,null);
        });
    }
}
