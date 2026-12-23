/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonSpatialCosts;
import design.inherent.skyweaveprison.PrisonContent;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ChunkStatusTasks.class, remap = false)
abstract class SpatialLightWitness {
    @WrapMethod(method = "light", require = 1, allow = 1)
    private static CompletableFuture<ChunkAccess> prison$light(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            Operation<CompletableFuture<ChunkAccess>> original) {
        if (!context.level().dimension().equals(PrisonContent.DIMENSION))
            return original.call(context, step, cache, chunk);
        var pos = chunk.getPos();
        var sample = PrisonSpatialCosts.begin("light", pos.x, pos.z);
        try {
            var result = original.call(context, step, cache, chunk);
            sample.follow(result);
            return result;
        } catch (RuntimeException | Error error) {
            sample.finish(false);
            throw error;
        }
    }
}
