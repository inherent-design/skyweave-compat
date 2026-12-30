package design.inherent.wayfinder;

import design.inherent.wayfinder.TravelWindow.Incomplete;
import design.inherent.wayfinder.mixin.WayfinderTickets;
import design.inherent.wayfinder.terrain.LocatorText;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import java.util.function.*;
import net.minecraft.commands.CommandSourceStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server authority, request lifetimes and bounded native destination leases. */
public final class Wayfinder {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static Function<ServerLevel, TravelSurvey> surveys;
    private static final Map<MinecraftServer, State> SERVERS = new IdentityHashMap<>();
    private static final TicketType<UUID> TICKET = TicketType.create("skyweave_wayfinder", UUID::compareTo);
    private static final int TICKET_LEVEL = ChunkLevel.byStatus(ChunkStatus.FULL);
    private enum Phase { FRAMES, CLIENT, NATIVE, VERIFY_NEAR, DESTINATION, REFINEMENT, FINAL_FRAMES, LANDING }
    private static final class State {
        final Executor replies;
        final Supplier<TravelPolicy> policy;
        final Map<UUID, Job> jobs = new HashMap<>();
        final Map<UUID, Long> warps = new HashMap<>();
        final ThreadPoolExecutor worker = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(32), task -> { var thread = new Thread(task,"Skyweave Wayfinder chunks"); thread.setDaemon(true); return thread; });
        long clock;
        int requests;
        State(MinecraftServer server, Supplier<TravelPolicy> settings) {
            Thread owner = Thread.currentThread();
            replies = task -> server.execute(() -> {
                if (Thread.currentThread() == owner && server.isRunning()) task.run();
            });
            policy = settings;
        }
    }
    private static final class Job {
        final UUID id;
        final boolean command;
        final TravelPolicy settings;
        int statusSequence;
        final ServerPlayer player;
        final ServerLevel level;
        final SightRay ray;
        final SightRay.Cursor cursor;
        final Set<ChunkPos> leases = new HashSet<>();
        Phase phase;
        WayfinderFrames frames;
        final TravelSurvey survey;
        CompletableFuture<TravelSurvey.Batch> pending;
        int clear;
        boolean predictedHit;
        final int sequence;
        final long started;
        final TravelWindow window;
        Incomplete reason;
        long touched;
        volatile boolean running = true;
        BlockPos target;
        Vec3 observed;
        WayfinderRegion region;
        SightRay.Cursor refinement;
        Job(ServerPlayer player, long clock, UUID id, boolean command, TravelPolicy settings) {
            sequence = sequence(player);
            this.settings = settings;
            this.id=id;this.command=command;this.player = player; level = player.serverLevel(); started = touched = clock;
            var origin = player.getEyePosition(); var direction = player.getViewVector(1);
            ray = new SightRay(origin.x,origin.y,origin.z,direction.x,direction.y,direction.z);
            cursor = ray.cursor(domain(ray,level));
            frames = WayfinderFrames.open(level,ray);
            survey = surveys.apply(level);
            window = new TravelWindow(survey != null, settings);
        }
    }
    private Wayfinder() {}
    public static SightRay.Interval domain(SightRay ray, net.minecraft.world.level.Level level) {
        var border = level.getWorldBorder();
        return ray.intersect(Math.max(-30000000,border.getMinX()),level.getMinBuildHeight(),Math.max(-30000000,border.getMinZ()),
                Math.min(30000000,border.getMaxX()),level.getMaxBuildHeight(),Math.min(30000000,border.getMaxZ()));
    }
    public static void register(IEventBus modBus, Function<MinecraftServer, Supplier<TravelPolicy>> policy,
                                Predicate<RegisterCommandsEvent> available, ToIntFunction<CommandSourceStack> help,
                                boolean grouped, Function<ServerLevel, TravelSurvey> provider) {
        if (surveys != null) throw new IllegalStateException("Wayfinder is already registered");
        surveys = Objects.requireNonNull(provider);
        modBus.addListener(WayfinderNetwork::register);
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> SERVERS.put(event.getServer(),
                new State(event.getServer(), policy.apply(event.getServer()))));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> {
            if (!available.test(event)) return;
            var branch = Commands.literal("wayfinder").requires(source -> source.hasPermission(2)
                    && source.getEntity() instanceof ServerPlayer player && source.source == player
                    && player.hasPermissions(2) && player.server.getPlayerList().getPlayer(player.getUUID()) == player)
                    .executes(ctx -> help.applyAsInt(ctx.getSource()))
                    .then(Commands.literal("warp").executes(ctx -> {
                        start(ctx.getSource().getPlayerOrException()); return 1;
                    })).then(Commands.literal("cancel").executes(ctx -> {
                        var player = ctx.getSource().getPlayerOrException();
                        var state = SERVERS.get(player.server);
                        var job = state == null ? null : state.jobs.get(player.getUUID());
                        if (job == null) {
                            ctx.getSource().sendFailure(LocatorText.text("wayfinder","idle"));
                            return 0;
                        }
                        finish(state,job,"cancelled");
                        return 1;
                    }));
            event.getDispatcher().register(grouped ? Commands.literal("skyweave").then(branch) : branch);
        });
        NeoForge.EVENT_BUS.addListener(Wayfinder::tick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload event) -> {
            if (!(event.getLevel() instanceof ServerLevel level)) return;
            var state = SERVERS.get(level.getServer());
            if (state != null) for (var job : List.copyOf(state.jobs.values()))
                if (job.level == level) finish(state,job,"cancelled");
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            var state = SERVERS.remove(event.getServer());
            if (state != null) {
                for (var job : List.copyOf(state.jobs.values())) finish(state,job,"cancelled");
                state.worker.shutdownNow();
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                var state = SERVERS.get(player.server);
                if (state != null) {
                    state.warps.remove(player.getUUID());
                    var job = state.jobs.get(player.getUUID()); if (job != null) finish(state,job,"cancelled");
                }
            }
        });
    }
    private static boolean permitted(ServerPlayer player, State state) { return player.hasPermissions(2); }
    private static boolean usable(ServerPlayer player) { return !player.isPassenger() && !player.isVehicle() && !player.isFallFlying() && !player.isSpectator() && player.isAlive(); }
    private static boolean channel(ServerPlayer player) { return player.connection.hasChannel(WayfinderPacket.TYPE); }
    private static void begin(ServerPlayer player,UUID request) {
        if(channel(player))PacketDistributor.sendToPlayer(player,new WayfinderPacket(WayfinderPacket.BEGIN,request,
                0,0,0,0,0,0,player.serverLevel().dimension().location().toString(),0,0,List.of()));
    }
    private static void reject(ServerPlayer player,UUID request,boolean command,String key) {
        // Accidental non-operator hotkeys never expose operator diagnostics.
        if(command && !player.hasPermissions(2)) {
            player.createCommandSourceStack().sendFailure(LocatorText.text("wayfinder",key));return;
        }
        if(!player.hasPermissions(2)) {
            if(channel(player))PacketDistributor.sendToPlayer(player,WayfinderPacket.signal(WayfinderPacket.CANCEL,request));
            return;
        }
        begin(player,request);
        if(channel(player) && player.connection.hasChannel(WayfinderStatusPacket.TYPE))PacketDistributor.sendToPlayer(player,
                new WayfinderStatusPacket(request,player.serverLevel().dimension().location().toString(),0,
                        WayfinderStatusPacket.Status.valueOf(key.toUpperCase(Locale.ROOT)),WayfinderStatusPacket.Stage.ADMISSION));
        else if(command)player.displayClientMessage(LocatorText.text("wayfinder",key),true);
    }
    private static void message(Job job,String key) {
        var player=job.player;
        if(player.hasPermissions(2) && channel(player) && player.connection.hasChannel(WayfinderStatusPacket.TYPE)) {
            var status=WayfinderStatusPacket.Status.valueOf(key.toUpperCase(Locale.ROOT));
            if(!status.terminal && job.statusSequence>=65534)return;
            PacketDistributor.sendToPlayer(player,new WayfinderStatusPacket(job.id,job.level.dimension().location().toString(),
                    Math.min(65535,job.statusSequence++),status,job.phase==null?WayfinderStatusPacket.Stage.ADMISSION:
                    WayfinderStatusPacket.Stage.valueOf(job.phase.name())));
        } else if(job.command && !channel(player))player.displayClientMessage(LocatorText.text("wayfinder",key),true);
    }
    public static void start(ServerPlayer player) { start(player,UUID.randomUUID(),true); }
    private static void start(ServerPlayer player,UUID request,boolean command) {
        var state = SERVERS.get(player.server);
        if (state == null || player.server.getPlayerList().getPlayer(player.getUUID()) != player) return;
        if (!permitted(player,state)) { reject(player,request,command,"denied"); return; }
        if (!usable(player)) { reject(player,request,command,"unavailable"); return; }
        var old = state.jobs.get(player.getUUID());
        if (old != null) {
            if (old.id.equals(request) || old.phase == Phase.LANDING) return;
            finish(state,old,"cancelled");
        }
        if (state.clock - state.warps.getOrDefault(player.getUUID(),Long.MIN_VALUE / 2) < state.policy.get().cooldownTicks()) {
            reject(player,request,command,"cooldown"); return;
        }
        if (state.jobs.size() >= state.policy.get().concurrentRequests() || state.requests >= 16) { reject(player,request,command,"busy"); return; }
        Job job;
        try { job = new Job(player,state.clock,request,command,state.policy.get()); }
        catch (IllegalArgumentException invalid) { reject(player,request,command,"miss"); return; }
        catch (RuntimeException unavailable) { reject(player,request,command,"failed"); return; }
        begin(player,request);
        state.jobs.put(player.getUUID(),job);
        if (job.frames == null) query(state,job);
        else { job.phase = Phase.FRAMES; frames(state,job); }
    }
    private static void query(State state, Job job) {
        if (job.survey == null && job.player.connection.hasChannel(WayfinderPacket.TYPE)) {
            job.phase = Phase.CLIENT;
            PacketDistributor.sendToPlayer(job.player,new WayfinderPacket(WayfinderPacket.QUERY,job.id,
                    job.ray.x(),job.ray.y(),job.ray.z(),job.ray.dx(),job.ray.dy(),job.ray.dz(),
                    job.level.dimension().location().toString(),job.settings.stepsPerTick(),job.settings.requestTimeoutTicks(),job.settings.blockedBlocks()));
        } else job.phase = Phase.NATIVE;
    }
    private static boolean frameBlocked(Job job) {
        if (job.frames == null) return false;
        double targetDistance = job.observed.subtract(job.ray.x(),job.ray.y(),job.ray.z())
                .dot(new Vec3(job.ray.dx(),job.ray.dy(),job.ray.dz()));
        return job.frames.storage(job.target) || job.frames.firstDistance() <= targetDistance + 1e-6;
    }
    private static void frames(State state, Job job) {
        try {
            // A newly assembled construct can acquire its physical bounds on the next
            // tick. Take the final snapshot here, after staging the landing. Never
            // combine observations of moving plots made across different ticks.
            boolean landing = job.phase == Phase.FINAL_FRAMES;
            if (landing) job.frames = WayfinderFrames.open(job.level, job.ray);
            if (job.frames == null || !job.frames.advance(job.settings.stepsPerTick())) {
                if (landing) incomplete(state,job,Incomplete.FRAME_LIMIT);
                return;
            }
            if (job.phase == Phase.FRAMES) {
                if (job.frames.firstDistance() == 0) finish(state,job,"construct");
                else query(state,job);
            } else if (frameBlocked(job)) finish(state,job,"construct");
            else land(state,job);
        } catch (java.util.ConcurrentModificationException changed) { finish(state,job,"cancelled"); }
        catch (RuntimeException unavailable) { finish(state,job,"failed"); }
    }
    public static void receive(ServerPlayer player, WayfinderPacket packet) {
        if (packet.operation() == WayfinderPacket.START) {
            if(!packet.request().equals(new UUID(0,0)) && packet.dimension().isEmpty() && packet.blocked().isEmpty()
                    && packet.x()==0 && packet.y()==0 && packet.z()==0 && packet.dx()==0 && packet.dy()==0 && packet.dz()==0
                    && packet.steps()==0 && packet.waitTicks()==0)start(player,packet.request(),false);
            return;
        }
        var state = SERVERS.get(player.server); if (state == null) return;
        var job = state.jobs.get(player.getUUID());
        if (job == null || job.player != player || !job.id.equals(packet.request()) || !job.running) return;
        if (!valid(state,job)) { finish(state,job,"cancelled"); return; }
        if (job.phase != Phase.CLIENT && packet.operation() != WayfinderPacket.CANCEL) return;
        if (expired(state, job)) return;
        switch (packet.operation()) {
            case WayfinderPacket.CANCEL -> finish(state,job,"cancelled");
            case WayfinderPacket.ALIVE -> { if (job.phase == Phase.CLIENT) job.touched = state.clock; }
            case WayfinderPacket.MISSING -> finish(state,job,"missing");
            case WayfinderPacket.MISS -> finish(state,job,"miss");
            case WayfinderPacket.FAILED -> finish(state,job,"failed");
            case WayfinderPacket.INCOMPLETE -> incomplete(state,job,Incomplete.CLIENT_COVERAGE);
            case WayfinderPacket.CONSTRUCT -> finish(state,job,"construct");
            case WayfinderPacket.HIT -> {
                if (job.phase != Phase.CLIENT) return;
                if (!Double.isFinite(packet.x()) || !Double.isFinite(packet.y()) || !Double.isFinite(packet.z())) {
                    finish(state,job,"invalid"); return;
                }
                var target = BlockPos.containing(packet.x(),packet.y(),packet.z());
                if (!net.minecraft.world.level.Level.isInSpawnableBounds(target)
                        || target.getY() < job.level.getMinBuildHeight() || target.getY() >= job.level.getMaxBuildHeight()
                        || !job.level.getWorldBorder().isWithinBounds(target)) { finish(state,job,"invalid"); return; }
                var intersection = job.ray.intersect(target.getX(),target.getY(),target.getZ(),target.getX()+1.,target.getY()+1.,target.getZ()+1.);
                if (intersection == null) { finish(state,job,"invalid"); return; }
                var hit = job.ray.at(intersection.enter());
                if (new Vec3(packet.x(),packet.y(),packet.z()).distanceToSqr(new Vec3(hit.x(),hit.y(),hit.z())) > 3.01) {
                    finish(state,job,"invalid"); return;
                }
                job.target = target; job.observed = new Vec3(packet.x(),packet.y(),packet.z()); job.phase = Phase.VERIFY_NEAR;
            }
            default -> {} // Client cannot issue QUERY or create a server-authorized ray.
        }
    }
    public static void receive(ServerPlayer player,WayfinderCandidatePacket packet) {
        var state=SERVERS.get(player.server);if(state==null)return;
        var job=state.jobs.get(player.getUUID());
        if(job==null || job.player!=player || !job.id.equals(packet.request()) || !job.running || job.phase!=Phase.CLIENT)return;
        if(!valid(state,job)){finish(state,job,"cancelled");return;}
        var interval=packet.region().interval(job.ray,domain(job.ray,job.level),job.level.getMinBuildHeight(),job.level.getMaxBuildHeight());
        if(interval==null){finish(state,job,"invalid");return;}
        if(WayfinderGeometry.footprint(player,job.ray,interval)==null){incomplete(state,job,Incomplete.FOOTPRINT);return;}
        var point=job.ray.at(Math.nextUp(interval.enter()));
        job.region=packet.region();job.refinement=job.ray.cursor(interval);
        job.target=BlockPos.containing(point.x(),point.y(),point.z());job.observed=new Vec3(point.x(),point.y(),point.z());
        job.phase=Phase.VERIFY_NEAR;
    }
    private static int sequence(ServerPlayer player) {
        return ((design.inherent.wayfinder.mixin.WayfinderTeleportAccess)player.connection).wayfinder$teleportSequence();
    }
    private static boolean valid(State state, Job job) {
        var player = job.player;
        if (player.server.getPlayerList().getPlayer(player.getUUID()) != player || player.serverLevel() != job.level
                || player.server.getLevel(job.level.dimension()) != job.level
                || sequence(player)!=job.sequence || !permitted(player,state) || !usable(player)) return false;
        // The accepted ray belongs to this request. Movement and knockback do not retarget it.
        job.window.observe(player.getEyePosition().distanceToSqr(job.ray.x(),job.ray.y(),job.ray.z()));
        return job.running && state.jobs.get(player.getUUID()) == job
                && (job.survey == null || job.survey.active());
    }
    private static void tick(ServerTickEvent.Post event) {
        var state = SERVERS.get(event.getServer()); if (state == null) return;
        state.clock++;
        for (var job : List.copyOf(state.jobs.values())) {
            if (!valid(state,job)) { finish(state,job,"cancelled"); continue; }
            if (expired(state, job)) continue;
            if (state.clock - job.started == 6) message(job,"pending");
            if (job.phase == Phase.CLIENT || job.phase == Phase.DESTINATION) continue;
            if (job.pending != null) {
                if (!job.pending.isDone()) continue;
                try {
                    var answer = job.pending.join();
                    job.clear = answer.clear();
                    job.predictedHit = answer.hit();
                    job.pending = null;
                } catch (CompletionException | CancellationException expired) {
                    incomplete(state,job,Incomplete.SURVEY_FAILED);
                    continue;
                }
            }
            job.touched = state.clock;
            if(job.phase==Phase.REFINEMENT){refine(state,job);continue;}
            if (job.phase == Phase.FRAMES || job.phase == Phase.FINAL_FRAMES) { frames(state,job); continue; }
            for (int step = 0; step < job.settings.stepsPerTick() && job.running; step++) {
                if (job.cursor.complete()) { finish(state,job,"miss"); break; }
                var pos = new BlockPos(job.cursor.x(),job.cursor.y(),job.cursor.z());
                if (job.frames != null && job.frames.storage(pos)) { finish(state,job,"construct"); break; }
                boolean loaded = job.level.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4) != null;
                if (job.phase == Phase.NATIVE && job.survey != null) {
                    // Replay one batch in order. A block loaded during the read overrides the prediction.
                    if (job.clear > 0) {
                        job.clear--;
                        if (!loaded) {
                            job.cursor.advance();
                            continue;
                        }
                    } else if (job.predictedHit) {
                        job.predictedHit = false;
                        if (!loaded) {
                            var point = job.ray.at(job.cursor.distance());
                            job.target = pos;
                            job.observed = new Vec3(point.x(), point.y(), point.z());
                            load(state, job);
                            break;
                        }
                    } else if (!loaded) {
                        double start = job.cursor.distance(), end = job.cursor.end();
                        try {
                            job.pending = CompletableFuture.supplyAsync(() -> job.survey.sample(
                                    job.ray, start, end, job.settings.stepsPerTick(), () -> job.running), state.worker);
                        } catch (RejectedExecutionException busy) {
                            finish(state, job, "busy");
                        }
                        break;
                    }
                }
                if (!loaded || job.phase == Phase.VERIFY_NEAR && job.cursor.distance() >
                        Math.sqrt(job.observed.distanceToSqr(new Vec3(job.ray.x(),job.ray.y(),job.ray.z()))) + 2) {
                    if (job.phase == Phase.NATIVE) finish(state,job,"client_required");
                    else load(state,job);
                    break;
                }
                var hit = WayfinderGeometry.hit(job.level,job.player,job.ray,job.cursor,job.settings.blockedBlocks());
                if (hit != null) {
                    if (job.phase == Phase.VERIFY_NEAR && !hit.getBlockPos().equals(job.target)) { finish(state,job,"obstructed"); break; }
                    if (job.phase == Phase.NATIVE) {
                        job.target = hit.getBlockPos(); job.observed = hit.getLocation();
                    }
                    load(state,job); break;
                }
                job.cursor.advance();
            }
        }
    }
    private static void load(State state, Job job) {
        if (frameBlocked(job)) { finish(state,job,"construct"); return; }
        var footprint = job.region==null?WayfinderGeometry.footprint(job.player,job.target):
                WayfinderGeometry.footprint(job.player,job.ray,new SightRay.Interval(job.refinement.distance(),job.refinement.end()));
        if (footprint == null) { finish(state,job,"unsafe"); return; }
        if (job.frames != null) for (int x = footprint.minX(); x <= footprint.maxX(); x++) for (int z = footprint.minZ(); z <= footprint.maxZ(); z++)
            if (job.frames.storage(new ChunkPos(x,z))) { finish(state,job,"construct"); return; }
        int needed = footprint.chunks();
        if (state.requests + needed > Math.min(job.settings.concurrentRequests(), state.policy.get().concurrentRequests()) * 4) { finish(state,job,"busy"); return; }
        job.window.destination(state.clock - job.started);
        job.phase = Phase.DESTINATION; job.touched = state.clock;
        var futures = new ArrayList<CompletableFuture<?>>();
        try {
            for (int x = footprint.minX(); x <= footprint.maxX(); x++)
                for (int z = footprint.minZ(); z <= footprint.maxZ(); z++) {
                    var pos = new ChunkPos(x,z);
                    ((WayfinderTickets)job.level.getChunkSource()).wayfinder$tickets().addTicket(TICKET,pos,TICKET_LEVEL,job.id);
                    job.leases.add(pos);
                    var future = CompletableFuture.supplyAsync(() -> job.running
                            ? job.level.getChunkSource().getChunkFuture(pos.x,pos.z,ChunkStatus.FULL,true)
                            : CompletableFuture.<ChunkResult<net.minecraft.world.level.chunk.ChunkAccess>>completedFuture(null),state.worker)
                            .thenCompose(value -> value).thenAccept(chunk -> {
                                if (chunk != null && !chunk.isSuccess()) throw new IllegalStateException(chunk.getError());
                            });
                    state.requests++;
                    future.whenComplete((ignored,error) -> state.replies.execute(() -> state.requests--));
                    futures.add(future);
                }
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).whenComplete((ignored,error) -> state.replies.execute(() -> {
                if (!job.running) return;
                if (error != null) { finish(state,job,"failed"); return; }
                if (!valid(state,job)) { finish(state,job,"cancelled"); return; }
                if (expired(state, job)) return;
                job.touched = state.clock;
                try {
                    if(job.region!=null)job.phase=Phase.REFINEMENT;
                    else readyToLand(state,job);
                } catch (RuntimeException unavailable) { finish(state,job,"failed"); }
            }));
        } catch (RuntimeException error) { finish(state,job,"failed"); }
    }
    private static void refine(State state,Job job) {
        for(int work=0;work<job.settings.stepsPerTick();work++) {
            var cursor=job.refinement;
            if(cursor.complete()){incomplete(state,job,Incomplete.REGION_EXHAUSTED);return;}
            var pos=new BlockPos(cursor.x(),cursor.y(),cursor.z());
            if(!job.leases.contains(new ChunkPos(pos)) || job.level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) {
                incomplete(state,job,Incomplete.MISSING_PAGE);return;
            }
            if(job.frames!=null && job.frames.storage(pos)){finish(state,job,"construct");return;}
            var hit=WayfinderGeometry.hit(job.level,job.player,job.ray,cursor,job.settings.blockedBlocks());
            if(hit!=null) {
                job.target=hit.getBlockPos();job.observed=hit.getLocation();
                try{readyToLand(state,job);}catch(RuntimeException unavailable){finish(state,job,"failed");}
                return;
            }
            cursor.advance();
        }
    }
    private static void readyToLand(State state,Job job) {
        if(job.frames==null)land(state,job);
        else {job.phase=Phase.FINAL_FRAMES;job.touched=state.clock;}
    }
    private static void land(State state, Job job) {
        if (!valid(state,job)) { finish(state,job,"cancelled"); return; }
        job.phase=Phase.LANDING;
        var blocked = new LinkedHashSet<>(job.settings.blockedBlocks());
        blocked.addAll(state.policy.get().blockedBlocks());
        var footprint = WayfinderGeometry.footprint(job.player,job.target);
        if (footprint == null) { finish(state,job,"unsafe"); return; }
        for (int x = footprint.minX(); x <= footprint.maxX(); x++) for (int z = footprint.minZ(); z <= footprint.maxZ(); z++)
            if (!job.leases.contains(new ChunkPos(x,z))) { finish(state,job,"unsafe"); return; }
        var actual = WayfinderGeometry.surface(job.level,job.player,job.ray,job.target,job.cursor.end());
        var position = actual == null || actual.isInside() || actual.getDirection() == net.minecraft.core.Direction.DOWN
                ? null : WayfinderGeometry.landing(job.level,job.player,job.target,
                actual.getLocation(),List.copyOf(blocked),job.settings.placementLookupHeight());
        if (position == null) { finish(state,job,"unsafe"); return; }
        var hook = net.neoforged.neoforge.event.EventHooks.onEntityTeleportCommand(job.player,position.x,position.y,position.z);
        if (!valid(state,job) || hook.isCanceled() || hook.getTargetX() != position.x || hook.getTargetY() != position.y || hook.getTargetZ() != position.z) {
            finish(state,job,"denied"); return;
        }
        if (expired(state, job)) return;
        if (job.player.teleportTo(job.level,position.x,position.y,position.z,Set.of(),job.player.getYRot(),job.player.getXRot())
                && job.player.serverLevel() == job.level && job.player.position().distanceToSqr(position) < 1e-6) {
            job.player.setDeltaMovement(Vec3.ZERO); job.player.setOnGround(true); job.player.fallDistance = 0;
            state.warps.put(job.player.getUUID(),state.clock);
            finish(state,job,"success");
        } else finish(state,job,"failed");
    }
    private static boolean expired(State state, Job job) {
        var reason = job.window.expired(state.clock - job.started, state.clock - job.touched,
                job.phase == Phase.NATIVE, job.phase == Phase.DESTINATION);
        if (reason == null) return false;
        incomplete(state, job, reason);
        return true;
    }
    private static void incomplete(State state, Job job, Incomplete reason) {
        if (!job.running) return;
        job.reason = reason;
        LOG.debug("Wayfinder stopped at {} after {} ticks. {}", job.phase, state.clock - job.started, reason);
        finish(state, job, "incomplete");
    }
    private static void finish(State state, Job job, String outcome) {
        if (!job.running) return;
        job.running = false; state.jobs.remove(job.player.getUUID(),job);
        job.frames = null;
        var tickets = ((WayfinderTickets)job.level.getChunkSource()).wayfinder$tickets();
        for (var pos : job.leases) tickets.removeTicket(TICKET,pos,TICKET_LEVEL,job.id);
        job.leases.clear();
        if (job.player.server.getPlayerList().getPlayer(job.player.getUUID()) == job.player) {
            message(job,outcome);
            if (job.player.connection.hasChannel(WayfinderPacket.TYPE))
                PacketDistributor.sendToPlayer(job.player,WayfinderPacket.signal(WayfinderPacket.CANCEL,job.id));
        }
    }
}
