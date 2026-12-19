package design.inherent.skyweavecompat.probe.mixin.spatial;

import design.inherent.skyweavecompat.probe.PrisonSpatialProbe;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.concurrent.CompletableFuture;

@Mixin(value=SpatialPrisonGenerator.class,remap=false)
public abstract class SpatialNoiseWitness {
    @Inject(method="fillFromNoise",at=@At("HEAD"),require=1,allow=1)
    private void spatial$nativeNoise(Blender blender,RandomState random,StructureManager structures,
                                    ChunkAccess chunk,CallbackInfoReturnable<CompletableFuture<ChunkAccess>> callback) {
        PrisonSpatialProbe.nativeNoise(chunk.getPos().toLong());
    }
}
