package design.inherent.wayfinder.mixin;

import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Minimum-status search leases must not request FULL chunks through a region-radius ticket. */
@Mixin(ServerChunkCache.class)
public interface WayfinderTickets {
    @Accessor("distanceManager") DistanceManager wayfinder$tickets();
}
