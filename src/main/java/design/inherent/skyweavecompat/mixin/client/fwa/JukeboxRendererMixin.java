package design.inherent.skyweavecompat.mixin.client.fwa;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.fwa.JukeboxAnimation;
import design.inherent.skyweavecompat.client.fwa.JukeboxTransitions;
import net.mehvahdjukaar.amendments.client.renderers.JukeboxTileRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = JukeboxTileRenderer.class, remap = false)
abstract class JukeboxRendererMixin implements IBlockEntityRendererExtension<JukeboxBlockEntity> {
    @Unique private static final String skyweave$render = "render(Lnet/minecraft/world/level/block/entity/JukeboxBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V";
    @Unique private static final ThreadLocal<double[]> skyweave$lift = new ThreadLocal<>();

    @Override public AABB getRenderBoundingBox(JukeboxBlockEntity tile) {
        return JukeboxAnimation.boundsFor(tile, IBlockEntityRendererExtension.super.getRenderBoundingBox(tile));
    }

    @WrapMethod(method = skyweave$render)
    private void skyweave$readyDiscOnly(JukeboxBlockEntity tile, float partial, PoseStack poses, MultiBufferSource buffers,
            int light, int overlay, Operation<Void> original) {
        var source = JukeboxTransitions.source(tile.getBlockPos());
        if (source == null || source.tile() != tile) return;
        var previous = skyweave$lift.get();
        skyweave$lift.set(new double[] {JukeboxAnimation.liftFor(tile)});
        try { original.call(tile, partial, poses, buffers, light, overlay); }
        finally { if (previous == null) skyweave$lift.remove(); else skyweave$lift.set(previous); }
    }

    // Both spinning and non-spinning native paths translate first in the block's local Y frame.
    // Apply once, leaving the original pivot, rotation, material, geometry, and caller pose intact.
    @WrapOperation(method = skyweave$render, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V"), require = 3, allow = 3)
    private void skyweave$nativeLift(PoseStack poses, double x, double y, double z, Operation<Void> original) {
        var lift = skyweave$lift.get();
        double offset = lift == null ? 0 : lift[0];
        if (lift != null) lift[0] = 0;
        original.call(poses, x, y + offset, z);
    }
}
