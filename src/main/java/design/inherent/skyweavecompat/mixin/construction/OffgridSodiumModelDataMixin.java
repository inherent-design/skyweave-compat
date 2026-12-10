package design.inherent.skyweavecompat.mixin.construction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tazer.offgrid.world.Connections;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Match Offgrid's vanilla compiler boundary on Sodium's native NeoForge path. */
@Mixin(targets = "net.caffeinemc.mods.sodium.neoforge.model.NeoForgeModelAccess", remap = false)
public abstract class OffgridSodiumModelDataMixin {
    @WrapOperation(method = "getModelData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/BakedModel;getModelData(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/neoforged/neoforge/client/model/data/ModelData;)Lnet/neoforged/neoforge/client/model/data/ModelData;"),
            require = 1, allow = 1)
    private ModelData skyweave$nativeConnectorView(BakedModel model, BlockAndTintGetter view,
            BlockPos pos, BlockState state, ModelData incoming, Operation<ModelData> original) {
        return Connections.viewing(state, pos, () -> original.call(model, view, pos, state, incoming));
    }
}
