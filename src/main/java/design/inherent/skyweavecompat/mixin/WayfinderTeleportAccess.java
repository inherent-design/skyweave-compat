package design.inherent.skyweavecompat.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A server correction or another teleport supersedes a pending warp, even in the same level. */
@Mixin(ServerGamePacketListenerImpl.class)
public interface WayfinderTeleportAccess {
    @Accessor("awaitingTeleport") int skyweave$teleportSequence();
}
