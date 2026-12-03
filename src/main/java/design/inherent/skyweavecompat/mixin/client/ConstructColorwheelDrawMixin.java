package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import design.inherent.skyweavecompat.client.ConstructCoverage;
import design.inherent.skyweavecompat.client.ConstructEmbedding;
import design.inherent.skyweavecompat.client.ConstructProgram;
import design.inherent.skyweavecompat.client.ConstructUniforms;
import dev.djefrey.colorwheel.compile.ClrwlProgram;
import dev.djefrey.colorwheel.instancing.ClrwlInstancedDraw;
import dev.engine_room.flywheel.backend.gl.TextureBuffer;
import net.minecraft.client.Minecraft;
import net.irisshaders.iris.api.v0.IrisApi;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Extend only actual Sable submissions, after native environment and shader setup. */
@Mixin(targets = "dev.djefrey.colorwheel.instancing.ClrwlInstancedDrawManager", remap = false)
abstract class ConstructColorwheelDrawMixin {
    @WrapOperation(method = {"submitDraws", "submitOitDraws"}, at = @At(value = "INVOKE",
            target = "Ldev/djefrey/colorwheel/instancing/ClrwlInstancedDraw;render(Ldev/engine_room/flywheel/backend/gl/TextureBuffer;)V"), require = 2, allow = 2)
    private void skyweave$instances(ClrwlInstancedDraw draw, TextureBuffer buffer, Operation<Void> original,
            @Local(name = "program") ClrwlProgram program) {
        skyweave$draw(draw, program, () -> original.call(draw, buffer));
    }

    @WrapOperation(method = "renderCrumbling", at = @At(value = "INVOKE",
            target = "Ldev/djefrey/colorwheel/instancing/ClrwlInstancedDraw;renderOne(Ldev/engine_room/flywheel/backend/gl/TextureBuffer;)V"), require = 1, allow = 1)
    private void skyweave$crumbling(ClrwlInstancedDraw draw, TextureBuffer buffer, Operation<Void> original,
            @Local(name = "program") ClrwlProgram program) {
        skyweave$draw(draw, program, () -> original.call(draw, buffer));
    }

    @Unique private static void skyweave$draw(ClrwlInstancedDraw draw, ClrwlProgram program, Runnable original) {
        var environment = draw.groupKey.environment();
        if (!(environment instanceof ConstructEmbedding embedding) || !embedding.skyweave$assigned()
                || IrisApi.getInstance().isRenderingShadowPass()
                || Math.abs(RenderSystem.getProjectionMatrix().m33()) >= .5f) {
            original.run(); return;
        }
        var owner = embedding.skyweave$owner();
        if (OptionalIntegrations.enabled(Feature.CONSTRUCT_COVERAGE) && !ConstructCoverage.allows(owner)) return;
        if (owner != null && !owner.isRemoved() && owner.getLevel() == Minecraft.getInstance().level
                && program instanceof ConstructProgram holder) {
            ConstructUniforms.draw(holder, program.handle(), new Matrix4f(RenderSystem.getProjectionMatrix()), original);
        } else original.run();
    }
}
