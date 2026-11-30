package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.clientprobe.ClientSodiumFluidProbe;
import net.caffeinemc.mods.sodium.client.model.quad.ModelQuadView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Passive original mesher witness, selected only in an explicitly enabled owned beta fixture. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.DefaultFluidRenderer", remap = false)
abstract class SodiumFluidMeshWitnessMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 1, allow = 1)
    private void probe$begin(CallbackInfo ci, @Local(argsOnly = true) FluidState fluid,
            @Local(argsOnly = true, ordinal = 0) BlockPos position) {
        ClientSodiumFluidProbe.begin(fluid, position);
    }
    @Inject(method = "render", at = @At("RETURN"), require = 1)
    private void probe$end(CallbackInfo ci) { ClientSodiumFluidProbe.end(); }
    @Inject(method = "writeQuad", at = @At("TAIL"), require = 1, allow = 1)
    private void probe$quad(CallbackInfo ci, @Local(argsOnly = true) ModelQuadView quad) {
        ClientSodiumFluidProbe.quad(this, quad);
    }
}
