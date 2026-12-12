/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.client.fwa;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import java.util.function.Consumer;

/** Keep native storage queries in their plot; translate only spatial render decisions. */
public final class FwaSableFrame {
    private FwaSableFrame() {}

    private static Pose3dc frame(Vec3 point) {
        if (Minecraft.getInstance().level == null) return null;
        var body = Sable.HELPER.getContainingClient(point);
        return body == null || body.isRemoved() ? null : body.renderPose();
    }

    public static Vec3 worldPoint(Vec3 point) {
        var pose = frame(point);
        if (pose == null) return point;
        var world = pose.transformPosition(point);
        return finite(world) ? world : point;
    }

    public static double cameraAxis(double original, BlockPos position, int axis) {
        var raw = position.getCenter(); var world = worldPoint(raw);
        return original + (axis == 0 ? raw.x - world.x : axis == 1 ? raw.y - world.y : raw.z - world.z);
    }

    public static AABB worldBounds(AABB bounds) {
        var pose = frame(bounds.getCenter());
        return pose == null ? bounds : bounds(pose, bounds);
    }

    /** All eight corners are needed for tilted or nonuniformly scaled native bodies. */
    public static AABB bounds(Pose3dc pose, AABB box) {
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (int corner = 0; corner < 8; corner++) {
            var point = pose.transformPosition(new Vec3((corner & 1) == 0 ? box.minX : box.maxX,
                    (corner & 2) == 0 ? box.minY : box.maxY, (corner & 4) == 0 ? box.minZ : box.maxZ));
            if (!finite(point)) return box;
            minX = Math.min(minX, point.x); minY = Math.min(minY, point.y); minZ = Math.min(minZ, point.z);
            maxX = Math.max(maxX, point.x); maxY = Math.max(maxY, point.y); maxZ = Math.max(maxZ, point.z);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static boolean draw(PoseStack stack, BlockPos position, Vec3 camera, Consumer<Vec3> originalTranslation) {
        var raw = Vec3.atLowerCornerOf(position); var pose = frame(raw);
        if (pose == null) return false;
        return draw(stack, pose, raw, camera, originalTranslation);
    }

    public static boolean draw(PoseStack stack, Pose3dc pose, Vec3 origin, Vec3 camera, Consumer<Vec3> originalTranslation) {
        var world = pose.transformPosition(origin); var rotation = new Quaternionf(pose.orientation());
        var scale = pose.scale();
        if (!finite(world) || !rotation.isFinite() || !Float.isFinite((float) scale.x())
                || !Float.isFinite((float) scale.y()) || !Float.isFinite((float) scale.z())) return false;
        originalTranslation.accept(world.subtract(camera));
        stack.mulPose(rotation);
        stack.scale((float) scale.x(), (float) scale.y(), (float) scale.z());
        return true;
    }

    private static boolean finite(Vec3 point) {
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
