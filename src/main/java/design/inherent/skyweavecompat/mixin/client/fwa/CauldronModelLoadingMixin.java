/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import design.inherent.skyweavecompat.client.fwa.CauldronModelLayers;
import java.io.IOException;
import java.io.Reader;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Exact MC/NF model-resource callback; native parsing, baking, publication, and reader close remain owners. */
@Mixin(value = ModelManager.class, remap = false)
abstract class CauldronModelLoadingMixin {
    @WrapOperation(method = "lambda$loadBlockModels$8(Ljava/util/Map$Entry;)Lcom/mojang/datafixers/util/Pair;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/model/BlockModel;fromStream(Ljava/io/Reader;)Lnet/minecraft/client/renderer/block/model/BlockModel;"),
            require = 1, allow = 1)
    private static BlockModel skyweave$surface(Reader reader, Operation<BlockModel> original,
            @Local(argsOnly = true) Map.Entry<ResourceLocation, Resource> entry) throws IOException {
        return original.call(CauldronModelLayers.prepare(entry.getKey(), entry.getValue().sourcePackId(), reader));
    }
}
