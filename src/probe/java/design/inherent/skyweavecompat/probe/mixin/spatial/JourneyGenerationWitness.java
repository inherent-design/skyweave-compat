/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.spatial;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.probe.PrisonGenerationWatch;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ChunkStatusTasks.class, remap = false)
abstract class JourneyGenerationWitness {
    @WrapMethod(method = {"generateStructureStarts", "generateStructureReferences", "generateBiomes", "generateNoise"},
            require = 4, allow = 4)
    private static CompletableFuture<ChunkAccess> prison$observeTask(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            Operation<CompletableFuture<ChunkAccess>> original) {
        return PrisonGenerationWatch.observe(context.level(), step.targetStatus(), chunk.getPos(),
                () -> original.call(context, step, cache, chunk));
    }
}
