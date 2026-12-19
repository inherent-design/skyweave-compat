package design.inherent.skyweaveprison;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import com.mojang.serialization.JsonOps;
import design.inherent.skyweaveprison.state.*;
import design.inherent.skyweaveprison.world.PrisonTerrain;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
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
    private static final Map<MinecraftServer,State> SERVERS=new IdentityHashMap<>();
    private static final ThreadLocal<Set<UUID>> CROSSINGS=ThreadLocal.withInitial(HashSet::new);
    static boolean crossingAuthorized(UUID player) { return CROSSINGS.get().contains(player); }
    public static boolean crossingDenied(net.minecraft.world.entity.Entity entity,ServerLevel destination) {
        return entity.level()!=destination&&(entity.level().dimension().equals(PrisonContent.DIMENSION)||destination.dimension().equals(PrisonContent.DIMENSION))
                &&(!(entity instanceof ServerPlayer)||!crossingAuthorized(entity.getUUID()));
    }
    private static final class State {
        final Map<UUID,Trip> trips=new HashMap<>();
        final ExecutorService loader=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"prison-destination");t.setDaemon(true);return t;});
        long tick;
    }
    private static final class Trip {
        final UUID id=UUID.randomUUID();final ServerPlayer player;final ServerLevel source,destination;final Vec3 origin;
        final BlockPos landing;final String node;final long deadline;final Set<ChunkPos> chunks;
        final NodeLedger.Destination mapping;volatile boolean active=true;CompletableFuture<?> loaded;
        Trip(ServerPlayer player,ServerLevel destination,BlockPos landing,String node,NodeLedger.Destination mapping,long deadline) {
            this.player=player;source=player.serverLevel();origin=player.position();this.destination=destination;
            this.landing=landing;this.node=node;this.mapping=mapping;this.deadline=deadline;chunks=footprintChunks(player,landing);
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
            var s=SERVERS.remove(e.getServer());if(s!=null){for(var trip:List.copyOf(s.trips.values()))finish(s,trip,"cancelled");s.loader.shutdownNow();}
        });
        NeoForge.EVENT_BUS.addListener(PrisonServer::commands);
        NeoForge.EVENT_BUS.addListener(PrisonServer::tick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e)->{if(e.getEntity() instanceof ServerPlayer p)NodeAppearance.send(p);});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->{if(e.getEntity() instanceof ServerPlayer p){cancel(p);NodeAppearance.send(p);}});
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{if(e.getEntity() instanceof ServerPlayer p)cancel(p);});
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e)->{
            if(e.getLevel() instanceof ServerLevel level) {
                var state=SERVERS.get(level.getServer());
                if(state!=null)for(var trip:List.copyOf(state.trips.values()))if(trip.source==level||trip.destination==level)finish(state,trip,"cancelled");
            }
        });
        PrisonProtection.register();
    }
    private static NodeLedger.Position position(BlockPos p){return new NodeLedger.Position(p.getX(),p.getY(),p.getZ());}
    private static void verifyGeneration(ServerLevel level) {
        PrisonHooks.requireProtection();
        if(!(level.getChunkSource().getGenerator() instanceof PrisonTerrain))throw new IllegalStateException("Prison dimension requires its recorded prison generator");
        var fingerprint=profile(level);GenerationIdentity.verify(level,fingerprint);PrisonData.get(level.getServer()).verifyProfile(fingerprint);
    }
    private static BlockPos block(NodeLedger.Position p){return new BlockPos(p.x(),p.y(),p.z());}
    public static String provider(ServerLevel level) {
        var encoded=ChunkGenerator.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE,level.registryAccess()),level.getChunkSource().getGenerator()).getOrThrow();
        return ResourceLocation.parse(encoded.getAsJsonObject().get("type").getAsString()).toString();
    }
    public static String profile(ServerLevel level) {
        var ops=RegistryOps.create(JsonOps.INSTANCE,level.registryAccess());
        var json=ChunkGenerator.CODEC.encodeStart(ops,level.getChunkSource().getGenerator()).getOrThrow();
        var additional=PrisonHooks.additionalProfile.apply(level);
        return GenerationFingerprint.of(level.getSeed(),json,additional);
    }
    private static boolean current(ServerLevel level,NodeLedger.Destination d,NodeLedger ledger) {
        return ledger.world().toString().equals(d.world())&&level.dimension().location().toString().equals(d.dimension())
                &&provider(level).equals(d.provider())&&profile(level).equals(d.profile());
    }
    public static boolean safe(ServerLevel level,ServerPlayer player,BlockPos feet) {
        if(feet.getY()<=level.getMinBuildHeight()||feet.getY()+2>=level.getMaxBuildHeight()||!level.getWorldBorder().isWithinBounds(feet))return false;
        var box=arrivalBox(player,feet);Set<ChunkPos> chunks;
        try{chunks=footprintChunks(player,feet);}catch(IllegalArgumentException unsupported){return false;}
        for(var chunk:chunks)if(level.getChunkSource().getChunkNow(chunk.x,chunk.z)==null)return false;
        int minX=net.minecraft.util.Mth.floor(box.minX),maxX=net.minecraft.util.Mth.floor(Math.nextDown(box.maxX));
        int minZ=net.minecraft.util.Mth.floor(box.minZ),maxZ=net.minecraft.util.Mth.floor(Math.nextDown(box.maxZ));
        int top=net.minecraft.util.Mth.floor(Math.nextDown(box.maxY));
        if(top>=level.getMaxBuildHeight())return false;
        for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++) {
            var base=new BlockPos(x,feet.getY(),z);
            if(!level.getWorldBorder().isWithinBounds(base)||!PrisonHooks.fixedTerrain.test(level,base))return false;
            var support=level.getBlockState(base.below());
            if(unsafe(support)||!support.isFaceSturdy(level,base.below(),net.minecraft.core.Direction.UP)||!support.getFluidState().isEmpty())return false;
            for(int y=feet.getY();y<=top;y++) {
                var state=level.getBlockState(new BlockPos(x,y,z));
                if(unsafe(state)||!state.getFluidState().isEmpty())return false;
            }
        }
        return level.noCollision(player,box);
    }
    private static AABB arrivalBox(ServerPlayer player,BlockPos feet) {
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
    private static String traveller(ServerPlayer player) {
        if(!player.connection.hasChannel(NodeAppearance.TYPE))return "client";
        if(!player.isAlive()||player.isSleeping()||player.isPassenger()||player.isVehicle()
                ||!player.getShoulderEntityLeft().isEmpty()||!player.getShoulderEntityRight().isEmpty()
                ||!player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,player.getBoundingBox().inflate(32),
                        mob->mob.isLeashed()&&mob.getLeashHolder()==player).isEmpty())return "attachment";
        var refused=PrisonHooks.carriedAttachment.apply(player);
        return refused==null?null:refused;
    }
    public static void use(ServerPlayer player,BlockPos pos) {
        try {
            if(!player.level().dimension().equals(PrisonContent.DIMENSION)||player.distanceToSqr(Vec3.atCenterOf(pos))>36)throw new IllegalArgumentException("Use a return node within reach inside the prison");
            var data=PrisonData.get(player.server);var ledger=data.ledger();
            var node=ledger.at(position(pos)).orElseThrow(()->new IllegalArgumentException("This node is unregistered; ask an operator to inspect it"));
            var personal=ledger.state(player.getUUID(),node.id());
            if(!personal.discovered()) {ledger.state(player.getUUID(),node.id(),new NodeLedger.Personal(true,personal.stabilized(),personal.awakened()));data.changed();}
            if(!ledger.eligible(player.getUUID(),node.id())) {message(player,"inert");return;}
            var target=node.destination();var destination=player.server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(target.dimension())));
            if(destination==null||!current(destination,target,ledger)) {message(player,"stale");return;}
            request(player,destination,block(target.landing()),node.id(),target);
        }catch(IllegalArgumentException|IllegalStateException error){player.sendSystemMessage(Component.translatable("skyweave_prison.travel.failed",error.getMessage()));}
    }
    private static boolean request(ServerPlayer player,ServerLevel destination,BlockPos landing,String node,NodeLedger.Destination mapping) {
        var state=SERVERS.get(player.server);if(state==null){message(player,"unavailable");return false;}
        String refusal=traveller(player);if(refusal!=null){message(player,refusal);return false;}
        if(state.trips.containsKey(player.getUUID())||state.trips.size()>=4){message(player,"busy");return false;}
        var trip=new Trip(player,destination,landing,node,mapping,state.tick+100);state.trips.put(player.getUUID(),trip);
        try {
            var futures=new ArrayList<CompletableFuture<?>>();
            for(var chunk:trip.chunks) {
                destination.getChunkSource().addRegionTicket(TICKET,chunk,2,trip.id);
                futures.add(CompletableFuture.supplyAsync(()->trip.active
                        ?destination.getChunkSource().getChunkFuture(chunk.x,chunk.z,ChunkStatus.FULL,true)
                        :CompletableFuture.completedFuture(null),state.loader).thenCompose(f->f).thenAccept(result->{
                            if(!(result instanceof ChunkResult<?> loaded)||!loaded.isSuccess())throw new IllegalStateException("Destination chunk was not ready");
                        }));
            }
            trip.loaded=CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new));
            message(player,"preparing");
            return true;
        }catch(RuntimeException error){finish(state,trip,"unavailable");return false;}
    }
    public static void cancel(ServerPlayer player) {
        var s=SERVERS.get(player.server);if(s!=null){var trip=s.trips.get(player.getUUID());if(trip!=null)finish(s,trip,"cancelled");}
    }
    private static void tick(ServerTickEvent.Post event) {
        var state=SERVERS.get(event.getServer());if(state==null)return;state.tick++;
        for(var trip:List.copyOf(state.trips.values())) {
            if(state.tick>trip.deadline){finish(state,trip,"timeout");continue;}
            if(trip.player.isRemoved()||trip.player.serverLevel()!=trip.source||trip.player.position().distanceToSqr(trip.origin)>4||traveller(trip.player)!=null){finish(state,trip,"cancelled");continue;}
            if(trip.loaded==null||!trip.loaded.isDone())continue;
            if(trip.loaded.isCompletedExceptionally()){finish(state,trip,"unavailable");continue;}
            if(trip.node==null&&!trip.player.hasPermissions(2)){finish(state,trip,"denied");continue;}
            if(trip.node!=null) {
                var ledger=PrisonData.get(event.getServer()).ledger();var node=ledger.nodes().get(trip.node);
                if(node==null||!Objects.equals(node.destination(),trip.mapping)
                        ||!trip.source.getBlockState(block(node.position())).is(PrisonContent.NODE.get())
                        ||trip.player.distanceToSqr(Vec3.atCenterOf(block(node.position())))>36
                        ||!ledger.eligible(trip.player.getUUID(),trip.node)||!current(trip.destination,node.destination(),ledger)) {finish(state,trip,"stale");continue;}
            }
            if(!sameFootprint(trip)||!safe(trip.destination,trip.player,trip.landing)){finish(state,trip,"unsafe");continue;}
            var hook=net.neoforged.neoforge.event.EventHooks.onEntityTeleportCommand(trip.player,trip.landing.getX()+.5,trip.landing.getY(),trip.landing.getZ()+.5);
            if(hook.isCanceled()||hook.getTargetX()!=trip.landing.getX()+.5||hook.getTargetY()!=trip.landing.getY()||hook.getTargetZ()!=trip.landing.getZ()+.5){finish(state,trip,"denied");continue;}
            // Retire the request before native dimension events can reenter cancellation.
            state.trips.remove(trip.player.getUUID(),trip);trip.active=false;
            boolean moved;
            CROSSINGS.get().add(trip.player.getUUID());
            try {
                boolean accepted;
                if(trip.source==trip.destination)accepted=trip.player.teleportTo(trip.destination,trip.landing.getX()+.5,trip.landing.getY(),trip.landing.getZ()+.5,Set.of(),trip.player.getYRot(),trip.player.getXRot());
                else accepted=trip.player.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(trip.destination,
                            Vec3.atBottomCenterOf(trip.landing),Vec3.ZERO,trip.player.getYRot(),trip.player.getXRot(),
                            net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING))==trip.player;
                moved=accepted&&trip.player.serverLevel()==trip.destination&&trip.player.position().distanceToSqr(Vec3.atBottomCenterOf(trip.landing))<.01;
            }
            finally {
                CROSSINGS.get().remove(trip.player.getUUID());if(CROSSINGS.get().isEmpty())CROSSINGS.remove();
                release(trip);
            }
            if(moved){trip.player.setDeltaMovement(Vec3.ZERO);trip.player.fallDistance=0;message(trip.player,"arrived");}
            else message(trip.player,trip.player.serverLevel()==trip.source&&trip.player.position().distanceToSqr(trip.origin)<.01?"denied":"uncertain");
        }
        if(state.tick%20==0)for(var player:event.getServer().getPlayerList().getPlayers())visit(player);
    }
    private static void visit(ServerPlayer player) {
        if(player.level().dimension().equals(PrisonContent.DIMENSION))return;
        var data=PrisonData.get(player.server);var ledger=data.ledger();
        for(var node:ledger.nodes().values()) {
            var destination=node.destination();if(destination==null||ledger.visited(player.getUUID(),destination.key()))continue;
            var landing=block(destination.landing());
            if(player.distanceToSqr(Vec3.atCenterOf(landing))<64&&current(player.serverLevel(),destination,ledger)&&safe(player.serverLevel(),player,landing)) {
                ledger.visit(player.getUUID(),destination.key());data.changed();
            }
        }
    }
    private static void finish(State state,Trip trip,String reason) {
        if(!trip.active)return;trip.active=false;state.trips.remove(trip.player.getUUID(),trip);
        release(trip);
        if(!trip.player.isRemoved())message(trip.player,reason);
    }
    private static void release(Trip trip) {for(var chunk:trip.chunks)trip.destination.getChunkSource().removeRegionTicket(TICKET,chunk,2,trip.id);}
    private static boolean sameFootprint(Trip trip) {
        try{return footprintChunks(trip.player,trip.landing).equals(trip.chunks);}catch(IllegalArgumentException unsupported){return false;}
    }
    private static void message(ServerPlayer player,String key){player.sendSystemMessage(Component.translatable(key.startsWith("skyweave_")?key:"skyweave_prison.travel."+key));}
    private interface AuthorAction { String run() throws Exception; }
    private static int author(CommandSourceStack source,AuthorAction action) {
        try{String result=action.run();source.sendSuccess(()->Component.translatable("skyweave_prison.authoring.result",result),true);return 1;}
        catch(Exception error){source.sendFailure(Component.translatable("skyweave_prison.authoring.failed",error.getMessage()));return 0;}
    }
    private static void commands(RegisterCommandsEvent event) {
        var root=Commands.literal("prison");
        root.then(Commands.literal("cancel").executes(c->{cancel(c.getSource().getPlayerOrException());return 1;}));
        root.then(Commands.literal("enter").requires(s->s.hasPermission(2)).executes(c->enter(c.getSource(),0,0))
                .then(Commands.argument("region_x",IntegerArgumentType.integer(-200000,200000))
                    .then(Commands.argument("region_z",IntegerArgumentType.integer(-200000,200000)).executes(c->enter(c.getSource(),IntegerArgumentType.getInteger(c,"region_x"),IntegerArgumentType.getInteger(c,"region_z"))))));
        root.then(Commands.literal("test-return").requires(s->s.hasPermission(2)).then(Commands.argument("position",BlockPosArgument.blockPos()).executes(c->author(c.getSource(),()->{
            var player=c.getSource().getPlayerOrException();
            if(!player.level().dimension().equals(PrisonContent.DIMENSION))throw new IllegalArgumentException("Temporary return access starts inside the prison");
            if(!request(player,player.server.overworld(),BlockPosArgument.getBlockPos(c,"position"),null,null))throw new IllegalStateException("Temporary return was not queued; inspect the travel feedback");
            return "Temporary return queued; no node progression was granted";
        }))));
        var node=Commands.literal("node").requires(s->s.hasPermission(2));
        node.then(Commands.literal("place").then(Commands.argument("id",ResourceLocationArgument.id()).then(Commands.argument("position",BlockPosArgument.blockPos()).executes(c->author(c.getSource(),()->{
            var level=c.getSource().getLevel();if(!level.dimension().equals(PrisonContent.DIMENSION))throw new IllegalArgumentException("Place nodes inside the prison");
            var pos=BlockPosArgument.getLoadedBlockPos(c,"position");var data=PrisonData.get(level.getServer());var ledger=data.ledger();
            if(!level.getBlockState(pos).isAir()||!level.getBlockState(pos.below()).isSolid())throw new IllegalArgumentException("Choose clear space above a solid floor");
            var id=ResourceLocationArgument.getId(c,"id").toString();ledger.place(id,position(pos));
            if(!level.setBlockAndUpdate(pos,PrisonContent.NODE.get().defaultBlockState())){ledger.remove(id);throw new IllegalStateException("Node placement refused; no mapping retained");}
            data.changed();return "Placed "+id+" at "+pos.toShortString();
        })))));
        for(boolean replace:new boolean[]{false,true})node.then(Commands.literal(replace?"replace":"bind").then(Commands.argument("id",ResourceLocationArgument.id()).then(Commands.argument("cluster",ResourceLocationArgument.id()).executes(c->author(c.getSource(),()->{
            var player=c.getSource().getPlayerOrException();var level=player.serverLevel();
            if(!level.dimension().equals(Level.OVERWORLD))throw new IllegalArgumentException("Bind from the actual Overworld landing");
            var landing=player.blockPosition();if(!safe(level,player,landing))throw new IllegalArgumentException("The current position is not a safe landing");
            var data=PrisonData.get(player.server);var ledger=data.ledger();var id=ResourceLocationArgument.getId(c,"id").toString();
            var destination=new NodeLedger.Destination(ledger.world().toString(),level.dimension().location().toString(),provider(level),profile(level),ResourceLocationArgument.getId(c,"cluster").toString(),position(landing));
            ledger.bind(id,destination,replace);data.changed();return "Bound "+id+" to "+destination.cluster()+" at "+landing.toShortString()+"; visit and personal node state are separate";
        })))));
        for(String action:List.of("inspect","unbind","remove","validate"))node.then(Commands.literal(action).then(Commands.argument("id",ResourceLocationArgument.id()).executes(c->author(c.getSource(),()->{
            var data=PrisonData.get(c.getSource().getServer());var ledger=data.ledger();var id=ResourceLocationArgument.getId(c,"id").toString();var n=ledger.node(id);
            if(action.equals("unbind")){ledger.unbind(id);data.changed();return "Unbound "+id+"; personal facts retained";}
            if(action.equals("remove")) {
                var level=c.getSource().getServer().getLevel(PrisonContent.DIMENSION);var pos=block(n.position());
                if(level==null||!level.hasChunkAt(pos)||!level.getBlockState(pos).is(PrisonContent.NODE.get()))throw new IllegalStateException("Load the original node and inspect its block before removing it");
                if(!level.removeBlock(pos,false))throw new IllegalStateException("Node block removal refused; mapping retained");ledger.remove(id);data.changed();return "Removed "+id+"; personal facts retained";
            }
            if(action.equals("validate")) {
                if(n.destination()==null)return "Unbound node; travel refused";
                var target=c.getSource().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(n.destination().dimension())));
                return target!=null&&current(target,n.destination(),ledger)?"Mapping identity valid; landing safety is checked again during travel":"Mapping is stale or unavailable; travel refused";
            }
            return n.toString();
        }))));
        node.then(Commands.literal("bind-satellite").then(Commands.argument("id",ResourceLocationArgument.id()).then(Commands.argument("cluster",ResourceLocationArgument.id())
                .then(Commands.argument("island",ResourceLocationArgument.id()).executes(c->author(c.getSource(),()->{
                    var player=c.getSource().getPlayerOrException();var level=player.serverLevel();var landing=player.blockPosition();
                    if(!level.dimension().equals(Level.OVERWORLD)||!safe(level,player,landing))throw new IllegalArgumentException("Bind from the actual safe Overworld satellite landing");
                    var data=PrisonData.get(player.server);var ledger=data.ledger();var cluster=ResourceLocationArgument.getId(c,"cluster").toString();
                    if(ledger.nodes().values().stream().noneMatch(n->n.destination()!=null&&!n.destination().satellite()&&n.destination().cluster().equals(cluster)&&current(level,n.destination(),ledger)))
                        throw new IllegalArgumentException("Register the parent main-cluster mapping in this world/profile first");
                    var destination=new NodeLedger.Destination(ledger.world().toString(),level.dimension().location().toString(),provider(level),profile(level),cluster,
                            ResourceLocationArgument.getId(c,"island").toString(),true,position(landing));
                    var id=ResourceLocationArgument.getId(c,"id").toString();ledger.bind(id,destination,false);data.changed();return "Bound satellite "+destination.island()+" within "+cluster+"; no local-warp gameplay or visit was granted";
                }))))));
        node.then(Commands.literal("reverse").then(Commands.argument("cluster",ResourceLocationArgument.id()).executes(c->author(c.getSource(),()->{
            var ledger=PrisonData.get(c.getSource().getServer()).ledger();var cluster=ResourceLocationArgument.getId(c,"cluster").toString();
            return ledger.nodes().values().stream().filter(n->n.destination()!=null&&!n.destination().satellite()&&n.destination().cluster().equals(cluster)).map(n->n.id()+" "+n.position()).findFirst().orElse("No mapping for "+cluster);
        }))));
        node.then(Commands.literal("reverse-target").then(Commands.argument("cluster",ResourceLocationArgument.id()).then(Commands.argument("island",ResourceLocationArgument.id()).executes(c->author(c.getSource(),()->{
            var ledger=PrisonData.get(c.getSource().getServer()).ledger();var cluster=ResourceLocationArgument.getId(c,"cluster").toString();var island=ResourceLocationArgument.getId(c,"island").toString();
            return ledger.nodes().values().stream().filter(n->n.destination()!=null&&n.destination().cluster().equals(cluster)&&n.destination().island().equals(island))
                    .map(n->n.id()+" "+n.position()).findFirst().orElse("No mapping for "+cluster+" / "+island);
        })))));
        node.then(Commands.literal("state").then(Commands.argument("id",ResourceLocationArgument.id()).then(Commands.argument("player",EntityArgument.player()).then(
                Commands.argument("discovered",BoolArgumentType.bool()).then(Commands.argument("stabilized",BoolArgumentType.bool()).then(Commands.argument("awakened",BoolArgumentType.bool()).executes(c->author(c.getSource(),()->{
                    var player=EntityArgument.getPlayer(c,"player");var data=PrisonData.get(player.server);var id=ResourceLocationArgument.getId(c,"id").toString();
                    data.ledger().state(player.getUUID(),id,new NodeLedger.Personal(BoolArgumentType.getBool(c,"discovered"),BoolArgumentType.getBool(c,"stabilized"),BoolArgumentType.getBool(c,"awakened")));data.changed();NodeAppearance.send(player);
                    return "Set operator test state for "+player.getScoreboardName()+" at "+id+"; this does not mark a destination visit";
                }))))))));
        root.then(node);event.getDispatcher().register(root);
    }
    private static int enter(CommandSourceStack source,int regionX,int regionZ) {
        return author(source,()->{
            var player=source.getPlayerOrException();var level=player.server.getLevel(PrisonContent.DIMENSION);
            if(level==null||!(level.getChunkSource().getGenerator() instanceof PrisonTerrain generator))throw new IllegalStateException("The prison dimension data pack is not enabled");
            var entry=generator.entry(regionX,regionZ);
            if(!request(player,level,new BlockPos(entry.x(),entry.y(),entry.z()),null,null))throw new IllegalStateException("Temporary entry was not queued; inspect the travel feedback");
            return "Temporary entry queued; no progression was granted";
        });
    }
}
