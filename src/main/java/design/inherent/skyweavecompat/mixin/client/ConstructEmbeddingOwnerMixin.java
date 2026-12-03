package design.inherent.skyweavecompat.mixin.client;

import design.inherent.skyweavecompat.client.ConstructEmbedding;
import dev.engine_room.flywheel.api.visualization.VisualEmbedding;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Run after Sable adds its native per-frame transform consumer. */
@Mixin(targets = "dev.engine_room.flywheel.impl.visualization.storage.BlockEntityStorage", priority = 500, remap = false)
abstract class ConstructEmbeddingOwnerMixin {
    @Inject(method = "sable$updateEmbeddingTransforms", at = @At("TAIL"), require = 1, allow = 1)
    private void skyweave$embeddingOwner(VisualizationContext context, ClientSubLevel owner,
            VisualEmbedding embedding, CallbackInfo ci) {
        if (embedding instanceof ConstructEmbedding holder) holder.skyweave$owner(owner);
    }
}
