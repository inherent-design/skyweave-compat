package design.inherent.skyweavecompat;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.client.fwa.FwaSableFrame;
import dev.ryanhcode.sable.companion.math.Pose3d;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FwaSableFrameTest {
    private static Pose3d body() {
        var pose = new Pose3d();
        pose.rotationPoint().set(20481032.5, 128.5, 20481032.5);
        pose.position().set(.5, -57.5, -1.5);
        pose.orientation().rotationXYZ(.23, -.7, .4);
        pose.scale().set(1.2, .75, .9);
        return pose;
    }

    @Test void nativePoseAndActualDrawMatrixAgreeWithoutLosingPlotPrecision() {
        var pose = body(); var origin = new Vec3(20481032, 129, 20481032);
        var camera = new Vec3(2.5, -58.38, 5); var stack = new PoseStack(); int[] calls = {0};
        assertTrue(FwaSableFrame.draw(stack, pose, origin, camera, p -> {
            calls[0]++; stack.translate(p.x, p.y, p.z);
        }));
        assertEquals(1, calls[0]);
        for (int corner = 0; corner < 8; corner++) {
            var local = new Vector3f(corner & 1, (corner >> 1) & 1, (corner >> 2) & 1);
            var expected = pose.transformPosition(origin.add(local.x, local.y, local.z)).subtract(camera);
            var actual = stack.last().pose().transformPosition(new Vector3f(local));
            assertEquals(expected.x, actual.x, 2e-5);
            assertEquals(expected.y, actual.y, 2e-5);
            assertEquals(expected.z, actual.z, 2e-5);
        }
    }

    @Test void rotatedBoundsContainAllNativeCornersAndLeaveSourceBoxUntouched() {
        var pose = body(); var source = new AABB(20481032, 129, 20481032, 20481033, 131, 20481033);
        var world = FwaSableFrame.bounds(pose, source);
        for (int corner = 0; corner < 8; corner++) {
            var point = pose.transformPosition(new Vec3((corner & 1) == 0 ? source.minX : source.maxX,
                    (corner & 2) == 0 ? source.minY : source.maxY, (corner & 4) == 0 ? source.minZ : source.maxZ));
            assertTrue(point.x >= world.minX && point.x <= world.maxX);
            assertTrue(point.y >= world.minY && point.y <= world.maxY);
            assertTrue(point.z >= world.minZ && point.z <= world.maxZ);
        }
        assertEquals(20481032, source.minX);
        assertTrue(world.getCenter().distanceToSqr(pose.position().x(), pose.position().y(), pose.position().z()) < 20);
    }

    @Test void invalidNativePoseDoesNotMutateStackOrForceDraw() {
        var pose = body(); pose.position().x = Double.NaN;
        var box = new AABB(0,0,0,1,1,1); var stack = new PoseStack();
        var before = new org.joml.Matrix4f(stack.last().pose());
        assertSame(box, FwaSableFrame.bounds(pose, box));
        assertFalse(FwaSableFrame.draw(stack, pose, Vec3.ZERO, Vec3.ZERO, ignored -> fail("Invalid native pose translated")));
        assertEquals(before, stack.last().pose());
    }
}
