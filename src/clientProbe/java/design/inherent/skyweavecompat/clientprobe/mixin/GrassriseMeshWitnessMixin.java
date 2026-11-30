package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.clientprobe.ClientGrassriseWorldProbe;
import net.caffeinemc.mods.sodium.client.render.frapi.mesh.MutableQuadViewImpl;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

/** Passive observation; the original model render and quad writer execute unchanged. */
@Mixin(targets="net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap=false)
abstract class GrassriseMeshWitnessMixin {
    @WrapMethod(method="renderModel")
    private void probe$model(BakedModel model, BlockState state, BlockPos position, BlockPos origin, Operation<Void> original) {
        ClientGrassriseWorldProbe.begin(model, state, position);
        try { original.call(model, state, position, origin); }
        finally { ClientGrassriseWorldProbe.end(this); }
    }
    @WrapMethod(method="bufferQuad")
    private void probe$quad(MutableQuadViewImpl quad, float[] brightness, Material material, Operation<Void> original) {
        var capture = ClientGrassriseWorldProbe.beginQuad(this, quad, brightness);
        original.call(quad, brightness, material);
        ClientGrassriseWorldProbe.endQuad(this, capture);
    }
}
