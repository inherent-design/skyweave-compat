/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.ConstructionDoorMeshTrace;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexEncoder;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
abstract class ConstructionDoorMeshWitnessMixin {
    @WrapMethod(method = "renderModel")
    private void model(BakedModel model, BlockState state, BlockPos pos, BlockPos origin, Operation<Void> original) {
        var previous = ConstructionDoorMeshTrace.begin(model, state, pos, origin); boolean returned = false;
        try { original.call(model, state, pos, origin); returned = true; }
        finally { ConstructionDoorMeshTrace.end(previous, returned); }
    }

    @WrapMethod(method = "bufferQuad")
    private void quad(@Coerce Object quad, float[] light, @Coerce Object material, Operation<Void> original) {
        var previous = ConstructionDoorMeshTrace.beginQuad();
        try { original.call(quad, light, material); } finally { ConstructionDoorMeshTrace.endQuad(previous); }
    }

    @WrapOperation(method = "bufferQuad", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/frapi/mesh/MutableQuadViewImpl;sprite(Lnet/fabricmc/fabric/api/renderer/v1/model/SpriteFinder;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"), require = 1, allow = 1)
    private TextureAtlasSprite sprite(@Coerce Object quad, @Coerce Object finder, Operation<TextureAtlasSprite> original) {
        var sprite = original.call(quad, finder); ConstructionDoorMeshTrace.sprite(sprite); return sprite;
    }

    @WrapOperation(method = "bufferQuad", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/builder/ChunkMeshBufferBuilder;push([Lnet/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkVertexEncoder$Vertex;I)V"), require = 1, allow = 1)
    private void push(@Coerce Object builder, ChunkVertexEncoder.Vertex[] vertices, int materialBits, Operation<Void> original) {
        var token = ConstructionDoorMeshTrace.beforePush(builder, vertices, materialBits);
        original.call(builder, vertices, materialBits); ConstructionDoorMeshTrace.pushed(token);
    }
}
