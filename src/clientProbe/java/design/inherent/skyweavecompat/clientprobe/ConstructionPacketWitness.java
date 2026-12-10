package design.inherent.skyweavecompat.clientprobe;

import dev.tazer.clutternomore.network.ChangeShape;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** Observes actual server handler entrance; never handles or changes a packet. */
public final class ConstructionPacketWitness {
    public record Received(UUID actor, int container, int slot, int shape) {}
    public static volatile Received last;
    public static final AtomicLong count = new AtomicLong();
    private ConstructionPacketWitness() {}
    public static void received(ChangeShape packet, UUID actor) {
        last = new Received(actor, packet.containerId(), packet.slot(), packet.shapeIndex());
        count.incrementAndGet();
    }
}
