/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.runtime;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A queued unload cannot retry against a holder that no longer owns that pending unload. */
@Mixin(ChunkMap.class)
abstract class ChunkUnloadOwnerMixin {
    @Shadow @Final private Long2ObjectLinkedOpenHashMap<ChunkHolder> pendingUnloads;

    @Inject(method = "lambda$scheduleUnload$12(Lnet/minecraft/server/level/ChunkHolder;J)V", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void skyweave$unloadOwner(ChunkHolder holder, long position, CallbackInfo callback) {
        if (pendingUnloads.get(position) != holder) callback.cancel();
    }
}
