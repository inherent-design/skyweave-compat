package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.state.NodeLedger;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.MainIslands;
import design.inherent.skyweaveprison.world.LandingColumns;
import design.inherent.skyweaveprison.world.LandingPolicy;
import design.inherent.skyweaveprison.world.LandingSearch;
import static design.inherent.skyweaveprison.world.LandingSearch.Reason.*;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import design.inherent.skyweaveprison.world.VisitSweep;
import design.inherent.skyweaveprison.world.VisitObservations;
import design.inherent.skyweaveprison.world.VisitPolicy;
import net.minecraft.server.packs.resources.ResourceManager;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** One per server. Only immutable positions and provider metadata cross the worker boundary. */
final class IslandTravel {
    private final ExecutorService reader=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"prison-island-metadata"); t.setDaemon(true); return t;
    });
    private final Map<UUID,Track> players=new HashMap<>();
    private SpatialPrisonGenerator owner;
    private ResourceManager resources;
    private VisitPolicy policy=VisitPolicy.OFF;
    private LandingPolicy landings=LandingPolicy.CENTER;
    LandingPolicy landings() { return landings; }
    boolean detecting(SpatialPrisonGenerator generator) { return owner==generator && policy.enabled(); }

    // A saved discovery is independent of the live detector. Only the
    // contact that earned it should announce a new discovery.
    static String refusal(boolean discoveredNow,boolean detecting) {
        if (detecting) return discoveredNow ? "unvisited" : "visit_required";
        return discoveredNow ? "unvisited_paused" : "visit_required_paused";
    }

    // Keep the diagnostic outcome stable. A held exit requires a fresh
    // contact to run another search, unlike a command to a fixed landing.
    static String feedback(String outcome) {
        return switch (outcome) {
            case "capacity" -> "return_capacity";
            case "occupied" -> "return_occupied";
            case "timeout" -> "return_timeout";
            default -> outcome;
        };
    }

    private static final class Track {
        final VisitObservations observations=new VisitObservations();
        BlockPos contact;
        boolean warned;
        String outcome="none";
        LandingSearch.Report latest;
        Retry retry;
    }

    // Per connected player. This is only an ordering hint for the next
    // physical contact. No destination, future or ticket survives expiry.
    record Retry(Contact contact,LandingPolicy policy,LandingColumns.Column area,long expires) {
        boolean nearby(BlockPos position,long tick) {
            return tick<=expires && contact.position().distManhattan(position)<=2;
        }

        LandingColumns.Column forContact(Contact next,LandingPolicy current,long tick) {
            return tick<=expires && policy.equals(current) && contact.equals(next) ? area : null;
        }
    }

    // Read the same short-lived preference as contact, without consuming
    // it, scheduling a prediction or extending its original lifetime.
    boolean canRetry(UUID id,Contact contact,BlockPos feet,long tick) {
        var track=players.get(id);
        var retry=track==null ? null : track.retry;
        return retry!=null && retry.nearby(feet,tick) && retry.forContact(contact,landings,tick)!=null;
    }

    void timedOut(UUID id,Contact contact,LandingPolicy policy,LandingSearch search,long tick) {
        var track=players.get(id);
        var area=search.delayedArea();
        if (track!=null && area!=null && contact.position().equals(track.contact) && policy.equals(landings))
            track.retry=new Retry(contact,policy,area,tick+100);
    }

    void prepare(SpatialPrisonGenerator generator,ResourceManager current) {
        if (owner!=generator) {
            // Never apply a pending observation to a replacement provider.
            resetWorld();
            owner=generator;
        }
        if (resources==current) return;
        players.values().forEach(track->track.retry=null);
        resources=current;
        landings=LandingPolicy.CENTER;
        var file=current.getResource(PrisonContent.id("prison_policy/landings.json"));
        if (file.isPresent()) try (var stream=file.get().open()) {
            var bytes=stream.readNBytes(4097);
            if (bytes.length>4096) throw new IllegalArgumentException("Oversize landing policy");
            landings=LandingPolicy.parse(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException | RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Additional Prison landing search disabled",failure);
        }
        try (var stream=current.open(PrisonContent.id("prison_policy/visits.json"))) {
            var bytes=stream.readNBytes(4097);
            if (bytes.length>4096) throw new IllegalArgumentException("Oversize visit policy");
            policy=VisitPolicy.parse(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException | RuntimeException failure) {
            policy=VisitPolicy.OFF;
            com.mojang.logging.LogUtils.getLogger().warn("Automatic Prison visits disabled",failure);
        }
        for (var track:players.values()) track.observations.configure(policy);
    }

    VisitObservations.Metrics metrics(UUID id) {
        var track=players.get(id);
        return track==null ? null : track.observations.metrics();
    }

    BlockPos contact(UUID id) {
        var track=players.get(id);
        return track==null ? null : track.contact;
    }
    String outcome(UUID id) {
        var track=players.get(id);
        return track==null ? "untracked" : track.outcome;
    }
    LandingSearch.Report latest(UUID id) {
        var track=players.get(id);
        return track==null ? null : track.latest;
    }
    void outcome(UUID id,String result,LandingSearch search) {
        var track=players.get(id);
        if (track!=null) {
            track.outcome=result;
            track.latest=search==null ? null : search.report();
        }
    }

    void resetWorld() {
        for (var track:players.values()) track.observations.configure(VisitPolicy.OFF);
        players.clear();
        owner=null;
        resources=null;
        landings=LandingPolicy.CENTER;
        policy=VisitPolicy.OFF;
    }
    void close() { resetWorld(); reader.shutdownNow(); }
    void disconnect(UUID id) {
        var track=players.remove(id);
        if (track!=null) track.observations.configure(VisitPolicy.OFF);
    }
    void reset(UUID id) {
        var track=players.get(id);
        // A position correction breaks a sweep. It cannot rearm the same exit
        // while the player is still standing inside its trigger.
        if (track!=null) {
            track.observations.interrupt();
            track.retry=null;
        }
    }

    record Contact(BlockPos position, MainIslands.Main main, NodeLedger.Island island, boolean command) {
        Contact(BlockPos position,MainIslands.Main main,NodeLedger.Island island) {
            this(position,main,island,false);
        }
        boolean current(ServerPlayer player,ServerLevel target) {
            if (!player.isAlive() || player.isRemoved() || player.isSpectator()
                    || player.serverLevel()!=player.server.getLevel(PrisonContent.DIMENSION)
                    || target!=player.server.overworld() || !stillInside(player)
                    || !(player.serverLevel().getChunkSource().getGenerator() instanceof SpatialPrisonGenerator g)
                    || !g.providerIdentity().equals(island.profile()) || !main.equals(g.mainAt(position))) return false;
            var source=g.islands();
            return source!=null && source.accepts(main)
                    && PrisonData.get(player.server).ledger().eligible(player.getUUID(),island);
        }

        boolean stillInside(ServerPlayer player) {
            return (command ? player.hasPermissions(2) && position.equals(PrisonCommands.nearby(player))
                    : position.equals(player.blockPosition()))
                    && player.serverLevel().getChunkSource().getChunkNow(position.getX()>>4,position.getZ()>>4)!=null
                    && player.level().getBlockState(position).is(PrisonContent.EXIT.get());
        }

        /** Recheck the selected column after the cancellable teleport event.
         * Never redirect an already authorized transfer to a different column. */
        boolean confirms(ServerPlayer player,ServerLevel target,BlockPos feet,LandingOwnership ownership) {
            if (!current(player,target)) return false;
            var column=new LandingColumns.Column(feet.getX(),feet.getZ());
            var g=(SpatialPrisonGenerator)player.serverLevel().getChunkSource().getGenerator();
            if(!ownership.approved(g.islands(),g.providerIdentity(),main,column))return false;
            var checked=inspectLive(player,target,column,ownership,at->{
                var now=(SpatialPrisonGenerator)player.serverLevel().getChunkSource().getGenerator();
                return ownership.approved(now.islands(),now.providerIdentity(),main,at)
                        ? LandingOwnership.Status.OWNED : LandingOwnership.Status.OTHER;
            });
            return checked.reason()==READY && checked.y()==feet.getY();
        }

        MainIslands.Surface surface(ServerPlayer player) {
            var g=(SpatialPrisonGenerator)player.serverLevel().getChunkSource().getGenerator();
            return g.islands().surface();
        }

        LandingSearch.Finding inspect(ServerPlayer player,ServerLevel target,LandingColumns.Column column,
                                      LandingOwnership ownership,Executor worker) {
            var g=(SpatialPrisonGenerator)player.serverLevel().getChunkSource().getGenerator();
            if(!ownership.matches(g.islands(),g.providerIdentity(),main))
                throw new IllegalStateException("Prison ownership metadata changed");
            if(ownership.waitingFor(column))return new LandingSearch.Finding(OWNERSHIP_PENDING,0);
            return inspectLive(player,target,column,ownership,at->ownership.poll(g.islands(),g.providerIdentity(),main,at,worker));
        }

        private LandingSearch.Finding inspectLive(ServerPlayer player,ServerLevel target,LandingColumns.Column column,
                      LandingOwnership lookup, java.util.function.Function<LandingColumns.Column,LandingOwnership.Status> ownership) {
            int x=column.x(),z=column.z();
            var chunk=target.getChunkSource().getChunkNow(x>>4,z>>4);
            if (chunk==null) return new LandingSearch.Finding(NOT_LOADED,0);
            int y;
            if (main.witness()!=null) {
                // The heightmap may belong to an entirely different island above us.
                var decision=ownership.apply(column);
                if(decision!=LandingOwnership.Status.OWNED)
                    return new LandingSearch.Finding(decision==LandingOwnership.Status.PENDING ? OWNERSHIP_PENDING : OTHER_ISLAND,0);
                y=lookup.feet().orElseThrow()-1;
            } else y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
            if (y<main.minY() || y>main.maxY()) return new LandingSearch.Finding(BOUNDS,y);
            var support=new BlockPos(x,y,z);
            var state=chunk.getBlockState(support);
            if (state.hasBlockEntity() || state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock
                    || state.is(net.minecraft.tags.BlockTags.LOGS) || state.is(net.minecraft.tags.BlockTags.LEAVES))
                return new LandingSearch.Finding(UNSTABLE,y);
            var feet=support.above();
            var status=PrisonServer.space(target,player,feet);
            if (status!=READY) return new LandingSearch.Finding(status,y);
            // Players are normally pushable. A second arrival must not push a
            // previous traveller off the edge or overlap their standing body.
            if (PrisonServer.occupied(target,player,feet)) return new LandingSearch.Finding(OCCUPIED,y);
            var owner=ownership.apply(column);
            return new LandingSearch.Finding(switch(owner) {
                case PENDING -> OWNERSHIP_PENDING;
                case OWNED -> READY;
                case OTHER -> OTHER_ISLAND;
            },feet.getY());
        }
    }

    enum Discovery { STALE, KNOWN, NEW }

    /** The current mapping, not a cached district, authorizes a new fact. */
    static Discovery discover(NodeLedger ledger,UUID player,String profile,MainIslands source,MainIslands.Main main) {
        if(source==null || !source.accepts(main))return Discovery.STALE;
        return ledger.earn(player,new NodeLedger.Island(profile,main.key()),NodeLedger.Fact.DISCOVERY)
                ? Discovery.NEW : Discovery.KNOWN;
    }

    void tick(ServerPlayer player,long tick,SpatialPrisonGenerator generator) {
        if (generator.islands()==null) return;
        var id=player.getUUID();
        var track=players.computeIfAbsent(id,ignored->new Track());
        try {
            track.observations.configure(policy);
            if (policy.enabled() && player.serverLevel()==player.server.overworld() && player.isAlive() && !player.isSpectator()) {
                if (tick%10==0) track.observations.sample(generator.islands(),
                        new VisitSweep.Position(player.getX(),player.getY(),player.getZ()));
            } else track.observations.interrupt();
            track.observations.advanceValidated(reader,main -> {
                var data=PrisonData.get(player.server);
                var source=generator.islands();
                if(source==null || !source.accepts(main))return false;
                var island=new NodeLedger.Island(generator.providerIdentity(),main.key());
                if (data.ledger().earn(id,island,NodeLedger.Fact.VISIT)) data.changed();
                return true;
            });
            // A held trigger is not a fresh crossing if its chunk briefly
            // leaves the visible set, or a correction cancels a pending trip.
            if (!player.level().dimension().equals(PrisonContent.DIMENSION)) {
                track.contact=null;
                track.retry=null;
                return;
            }
            var position=player.blockPosition().immutable();
            if (track.retry!=null && (!track.retry.nearby(position,tick) || !player.isAlive() || player.isSpectator()))
                track.retry=null;
            if (position.equals(track.contact)) return;
            track.contact=null;
            if (!player.isAlive() || player.isSpectator()
                    || player.serverLevel().getChunkSource().getChunkNow(position.getX()>>4,position.getZ()>>4)==null
                    || !player.level().getBlockState(position).is(PrisonContent.EXIT.get())) return;
            track.contact=position;
            var retry=track.retry;
            track.retry=null;
            outcome(id,"contact",null);
            var main=generator.mainAt(position);
            if (main==null) { track.outcome="stale"; PrisonServer.message(player,"stale"); return; }
            var island=new NodeLedger.Island(generator.providerIdentity(),main.key());
            var data=PrisonData.get(player.server);
            var result=discover(data.ledger(),id,generator.providerIdentity(),generator.islands(),main);
            if(result==Discovery.STALE) { track.outcome="stale";PrisonServer.message(player,"stale");return; }
            boolean discoveredNow=result==Discovery.NEW;
            if (discoveredNow) data.changed();
            if (!data.ledger().eligible(id,island)) {
                track.outcome="unvisited";
                PrisonServer.message(player,refusal(discoveredNow,detecting(generator)));
                return;
            }
            var contact=new Contact(position,main,island);
            PrisonServer.cross(player,contact,retry==null ? null : retry.forContact(contact,landings,tick));
        } catch (RuntimeException failure) {
            if (!track.warned) {
                com.mojang.logging.LogUtils.getLogger().warn("Prison visit or contact refused for {}",id,failure);
                PrisonServer.message(player,"unavailable");
                track.warned=true;
            }
        }
    }
}
