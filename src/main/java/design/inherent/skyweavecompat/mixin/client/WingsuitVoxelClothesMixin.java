/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.WingsuitState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.WingsuitSkinCoverage;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Apply the same clothing coverage to Skin Layers' separate outer-part submissions. */
@Mixin(targets = "dev.tr7zw.skinlayers.renderlayers.CustomLayerFeatureRenderer", remap = false)
abstract class WingsuitVoxelClothesMixin {
    @WrapOperation(method = "renderLayers(Lnet/minecraft/client/player/AbstractClientPlayer;Ldev/tr7zw/skinlayers/accessor/PlayerSettings;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;isModelPartShown(Lnet/minecraft/world/entity/player/PlayerModelPart;)Z"),
            require = 1, allow = 1)
    private boolean skyweave$coveredVoxels(AbstractClientPlayer player, PlayerModelPart part,
            Operation<Boolean> original) {
        boolean visible = original.call(player, part);
        return WingsuitSkinCoverage.visible(visible, part, visible && !WingsuitState.equipped(player).isEmpty());
    }
}
