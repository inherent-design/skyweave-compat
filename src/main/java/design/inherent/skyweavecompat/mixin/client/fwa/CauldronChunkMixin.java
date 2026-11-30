package design.inherent.skyweavecompat.mixin.client.fwa;

import design.inherent.skyweavecompat.client.fwa.CauldronTransitions;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Retire only the admitted cauldron presentation after the native cache changes availability. */
@Mixin(value = ClientChunkCache.class, remap = false)
abstract class CauldronChunkMixin {
    @Inject(method = "drop(Lnet/minecraft/world/level/ChunkPos;)V", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$drop(ChunkPos pos, CallbackInfo ci) {
        CauldronTransitions.chunksChanged((ClientChunkCache) (Object) this);
    }

    @Inject(method = "updateViewCenter(II)V", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$center(int x, int z, CallbackInfo ci) {
        CauldronTransitions.chunksChanged((ClientChunkCache) (Object) this);
    }

    @Inject(method = "updateViewRadius(I)V", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$radius(int radius, CallbackInfo ci) {
        CauldronTransitions.chunksChanged((ClientChunkCache) (Object) this);
    }
}
