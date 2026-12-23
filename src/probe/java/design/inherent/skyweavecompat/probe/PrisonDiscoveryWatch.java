/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe;

import com.google.gson.JsonObject;
import design.inherent.skyweavecompat.probe.mixin.spatial.JourneyChunkView;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.state.NodeLedger;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;

import static design.inherent.skyweaveprison.state.NodeLedger.Fact.VISIT;

/** Observe the unvisited destination without acquiring a ticket. These samples
 * concern visible holders only and cannot rule out work between server ticks. */
final class PrisonDiscoveryWatch {
    private final MinecraftServer server;
    private final ChunkPos center;
    private final NodeLedger ledger;
    private final NodeLedger.Island target;
    private final UUID first, second;
    private final JsonObject evidence = new JsonObject();
    private int previous, polls;

    PrisonDiscoveryWatch(MinecraftServer server, BlockPos visit, NodeLedger ledger, NodeLedger.Island target,
                         UUID first, UUID second, JsonObject report) {
        this.server = server;
        this.center = new ChunkPos(visit);
        this.ledger = ledger;
        this.target = target;
        this.first = first;
        this.second = second;
        previous = server.getTickCount() - 1;
        evidence.addProperty("chunkX", center.x);
        evidence.addProperty("chunkZ", center.z);
        evidence.addProperty("firstTick", previous + 1);
        report.add("remoteWatch", evidence);
    }

    void sample() {
        int tick = server.getTickCount();
        if (tick != previous + 1) throw new IllegalStateException("Discovery observation gap");
        previous = tick;
        var view = (JourneyChunkView)(Object)server.overworld().getChunkSource();
        int mask = 0;
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            long key = ChunkPos.asLong(center.x + x, center.z + z);
            if (view.skyweave$journeyHolder(key) != null) mask |= 1 << ((z + 1) * 3 + x + 1);
        }
        evidence.addProperty("lastTick", tick);
        evidence.addProperty("polls", ++polls);
        evidence.addProperty("holderMask", mask);
        if (mask != 0 || ledger.earned(first, target, VISIT) || ledger.earned(second, target, VISIT))
            throw new IllegalStateException("Unexpected target holder or personal visit in discovery control");
    }

    static boolean samplingVisits(JourneyPlayer actor) {
        var queue = PrisonServer.visitMetrics(actor);
        return queue != null && queue.samples() > 0 && queue.batches() > 0
                && queue.cells() >= queue.batches() && queue.cells() <= 16 * queue.batches()
                && queue.peakQueue() >= 1 && queue.peakQueue() <= 8 && queue.refused() == 0;
    }

    static boolean refused(JourneyPlayer actor, BlockPos exit, int messages) {
        var status = PrisonServer.returnStatus(actor);
        return actor.blockPosition().equals(exit) && status != null && !status.pending()
                && status.activeTrips() == 0 && status.contact().equals(exit.toShortString())
                && status.outcome().equals("unvisited") && status.search() == null
                && actor.refusals() == messages && actor.count("unvisited") == 1
                && actor.count("visit_required") == messages-1 && !actor.hasPermissions(2);
    }
}
