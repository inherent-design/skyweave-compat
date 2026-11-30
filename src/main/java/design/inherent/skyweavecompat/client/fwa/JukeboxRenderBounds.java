package design.inherent.skyweavecompat.client.fwa;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Vector3f;

/** Finite geometry envelopes; visibility, distance, occlusion and drawing remain native. */
public final class JukeboxRenderBounds {
    private JukeboxRenderBounds() {}
    // Pinned FWA's accepted easing curves stay in [0,1]; finite/infinite modes share this full sweep.
    private static final float TRAVEL = .67f;

    public static AABB amendments(BlockPos pos, Vec3 pivot, boolean spinning) {
        var sweep = JukeboxDiscGeometry.sweep(spinning, pivot.x / 16, pivot.z / 16);
        if (sweep == null) return new AABB(pos);
        return outward(new AABB(sweep.minX(), 0, sweep.minZ(), sweep.maxX(), .953125 + TRAVEL, sweep.maxZ())
                .move(pos).minmax(new AABB(pos)));
    }

    public static AABB fallback(BlockPos pos, ItemStack stack, BakedModel model) {
        var poses = new PoseStack();
        // The pinned native FIXED display's base frame; union both ends of its vertical motion.
        poses.mulPose(Axis.YP.rotationDegrees(90));
        poses.scale(TRAVEL, TRAVEL, 1);
        poses.translate(-.71875f, 1.1875f, .5f);
        var displayed = ClientHooks.handleCameraTransforms(poses, model, ItemDisplayContext.FIXED, false);
        if (displayed.isCustomRenderer()) return new AABB(pos);
        poses.translate(-.5f, -.5f, -.5f);
        AABB result = null;
        var random = RandomSource.create(42);
        for (var pass : displayed.getRenderPasses(stack, true)) {
            if (pass.isCustomRenderer()) return new AABB(pos);
            for (int face = 0; face <= Direction.values().length; face++) {
                var direction = face == Direction.values().length ? null : Direction.values()[face];
                random.setSeed(42);
                for (var quad : pass.getQuads(null, direction, random)) {
                    int[] data = quad.getVertices();
                    int stride = DefaultVertexFormat.BLOCK.getVertexSize() / 4;
                    if (data.length != stride * 4) return new AABB(pos);
                    for (int vertex = 0; vertex < 4; vertex++) {
                        int index = vertex * stride;
                        var point = new Vector3f(Float.intBitsToFloat(data[index]), Float.intBitsToFloat(data[index + 1]),
                                Float.intBitsToFloat(data[index + 2]));
                        poses.last().pose().transformPosition(point);
                        if (!Float.isFinite(point.x) || !Float.isFinite(point.y) || !Float.isFinite(point.z)) return new AABB(pos);
                        var bounds = new AABB(point.x, point.y, point.z, point.x, point.y + TRAVEL, point.z);
                        result = result == null ? bounds : result.minmax(bounds);
                    }
                }
            }
        }
        return result == null ? new AABB(pos) : outward(result.move(pos).minmax(new AABB(pos)));
    }

    /** Outward rounding at the native float visibility precision, rather than a visual padding constant. */
    private static AABB outward(AABB box) {
        return new AABB(Math.nextDown((float) box.minX), Math.nextDown((float) box.minY), Math.nextDown((float) box.minZ),
                Math.nextUp((float) box.maxX), Math.nextUp((float) box.maxY), Math.nextUp((float) box.maxZ));
    }
}
