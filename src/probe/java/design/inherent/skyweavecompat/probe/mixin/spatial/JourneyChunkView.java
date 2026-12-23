/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Same cache lookup as getChunkNow. Never create a holder for diagnostics. */
@Mixin(value = ServerChunkCache.class, remap = false)
public interface JourneyChunkView {
    @Invoker("getVisibleChunkIfPresent")
    ChunkHolder skyweave$journeyHolder(long position);
}
