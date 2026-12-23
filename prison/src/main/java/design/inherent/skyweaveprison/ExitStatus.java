/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import design.inherent.skyweaveprison.state.NodeLedger;
import design.inherent.skyweaveprison.state.PrisonData;
import design.inherent.skyweaveprison.world.LandingSearch;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;

/** A private answer about one physical doorway. No destination coordinates,
 * chunk requests, earned facts, search or transfer. */
final class ExitStatus {
    private ExitStatus() {}

    enum Cell { OPEN, CLOSED, EXIT }

    enum Pending {
        NONE, HERE, OTHER;

        static Pending at(BlockPos exit,boolean active,BlockPos pendingExit) {
            if (!active) return NONE;
            // A command or authored node has no generated source exit.
            return exit.equals(pendingExit) ? HERE : OTHER;
        }
    }

    // Look along the four level approaches only. An unloaded cell ends a ray.
    static BlockPos nearby(BlockPos feet,Function<BlockPos,Cell> read) {
        if (read.apply(feet)==Cell.EXIT) return feet;
        BlockPos found=null;
        for (var direction:Direction.Plane.HORIZONTAL) {
            for (int step=1;step<=2;step++) {
                var at=feet.relative(direction,step);
                var cell=read.apply(at);
                if (cell==Cell.CLOSED) break;
                if (cell==Cell.EXIT) {
                    if (found!=null) return null;
                    found=at;
                    break;
                }
            }
        }
        return found;
    }

    static String answer(NodeLedger ledger,UUID id,NodeLedger.Island island,
                         boolean detecting,String heldOutcome,Pending pending) {
        boolean visited=ledger.earned(id,island,NodeLedger.Fact.VISIT);
        boolean discovered=ledger.earned(id,island,NodeLedger.Fact.DISCOVERY);
        if (!visited) {
            if (!detecting) return discovered ? "saved_paused" : "paused";
            if (discovered) return "discovered";
            return pending==Pending.OTHER ? "unvisited_pending" : "unvisited";
        }
        if (!discovered) return pending==Pending.OTHER ? "visited_pending" : "visited";
        if (pending==Pending.HERE) return "preparing";
        if (pending==Pending.OTHER) return "other_pending";
        if (heldOutcome==null) return "eligible";
        return switch (heldOutcome) {
            case "capacity" -> "held_capacity";
            case "timeout" -> "held_timeout";
            default -> "held";
        };
    }

    // Only refine answers that already confirm both earned facts. A
    // pending search or a different door must not inherit timeout advice.
    static String advice(String reply,LandingSearch.Report last,boolean canRetry) {
        if ("eligible".equals(reply) && canRetry) return "retry";
        if (!"held_timeout".equals(reply) || last==null) return reply;
        if(last.ownershipPending())return "held_ownership_timeout";
        if(last.examined()!=0)return reply;
        if (last.chunks()==0) return "held_preview_timeout";
        return canRetry ? "held_retry" : "held_loading_timeout";
    }

    // Discovery still belongs to physical contact, even when the traveller
    // cannot cross. Inspect attachments only when offering a new crossing.
    static String guidance(String reply,java.util.function.Supplier<TravelBlocker> restriction) {
        String prefix=switch (reply) {
            case "visited" -> "before_";
            case "eligible","retry" -> "beside_";
            case "held","held_capacity","held_retry","held_timeout","held_loading_timeout","held_preview_timeout","held_ownership_timeout" -> "inside_";
            default -> null;
        };
        if (prefix==null) return reply;
        var blocker=restriction.get();
        return blocker==null ? reply : prefix+blocker.key;
    }

    static String inspect(ServerPlayer player,IslandTravel travel,boolean active,BlockPos pendingExit,long tick) {
        var level=player.serverLevel();
        if (player.isRemoved() || !player.isAlive() || player.isSpectator()
                || !level.dimension().equals(PrisonContent.DIMENSION)
                || !(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator generator)
                || generator.islands()==null || generator.layoutRevision!=3) return "away";
        var exit=nearby(player.blockPosition(),at->{
            var chunk=level.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
            if (chunk==null) return Cell.CLOSED;
            var block=chunk.getBlockState(at);
            if (block.is(PrisonContent.EXIT.get())) return Cell.EXIT;
            return block.isAir() ? Cell.OPEN : Cell.CLOSED;
        });
        if (exit==null) return "away";
        var main=generator.mainAt(exit);
        if (!generator.islands().accepts(main))
            return "unavailable";
        var island=new NodeLedger.Island(generator.providerIdentity(),main.key());
        var id=player.getUUID();
        var reply=answer(PrisonData.get(player.server).ledger(),id,island,travel.detecting(generator),
                exit.equals(travel.contact(id)) ? travel.outcome(id) : null,Pending.at(exit,active,pendingExit));
        var contact=new IslandTravel.Contact(exit,main,island);
        var advice=advice(reply,travel.latest(id),travel.canRetry(id,contact,player.blockPosition(),tick));
        return guidance(advice,()->PrisonServer.traveller(player));
    }
}
