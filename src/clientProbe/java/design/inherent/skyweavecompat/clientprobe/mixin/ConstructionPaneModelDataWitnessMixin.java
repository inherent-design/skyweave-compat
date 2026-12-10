package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.client.PlainGlassModels;
import design.inherent.skyweavecompat.clientprobe.ConstructionRenderWitness;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = PlainGlassModels.class, remap = false)
public abstract class ConstructionPaneModelDataWitnessMixin {
    @Inject(method = "getModelData", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$observeActualEntrance(BlockAndTintGetter view, BlockPos pos, BlockState state,
            ModelData incoming, CallbackInfoReturnable<ModelData> callback) {
        ConstructionRenderWitness.read(view, pos, state);
    }
}
