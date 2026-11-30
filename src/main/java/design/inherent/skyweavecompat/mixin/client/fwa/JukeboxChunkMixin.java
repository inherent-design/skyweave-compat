package design.inherent.skyweavecompat.mixin.client.fwa;

import design.inherent.skyweavecompat.client.fwa.JukeboxTransitions;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientChunkCache.class, remap = false)
abstract class JukeboxChunkMixin {
    @Inject(method = "drop(Lnet/minecraft/world/level/ChunkPos;)V", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$drop(ChunkPos pos, CallbackInfo ci) { JukeboxTransitions.chunksChanged((ClientChunkCache) (Object) this); }
    @Inject(method = "updateViewCenter(II)V", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$center(int x, int z, CallbackInfo ci) { JukeboxTransitions.chunksChanged((ClientChunkCache) (Object) this); }
    @Inject(method = "updateViewRadius(I)V", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$radius(int radius, CallbackInfo ci) { JukeboxTransitions.chunksChanged((ClientChunkCache) (Object) this); }
}
