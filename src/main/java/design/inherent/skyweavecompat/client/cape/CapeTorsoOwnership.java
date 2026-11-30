package design.inherent.skyweavecompat.client.cape;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.mixin.client.cape.TouchCapeStateAccess;
import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Proves one existing native Moves torso carry; never supplies a second attachment transform. */
public final class CapeTorsoOwnership {
    private static final ThreadLocal<Keep> KEEP = new ThreadLocal<>();
    private static final ThreadLocal<Body> BODY = new ThreadLocal<>();
    private static final ThreadLocal<Render> RENDER = new ThreadLocal<>();
    private CapeTorsoOwnership() {}

    private record Keep(UUID actor, ModelPart part) {}
    private record Render(UUID actor, ModelPart part, PoseStack stack) {}
    private record Body(ModelPart part, PoseStack stack, PartPose pose, Matrix4f carried,
                        Matrix3f normal, boolean proven) {}

    /** Attached to the original native cache entry, whose frame expiry remains authoritative. */
    public record Snapshot(UUID actor, WeakReference<ModelPart> part, PartPose pose) {}

    public record PartPose(float x, float y, float z, float xRot, float yRot, float zRot,
                           float xScale, float yScale, float zScale) {
        static PartPose of(ModelPart part) {
            return new PartPose(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot,
                    part.xScale, part.yScale, part.zScale);
        }
        boolean matches(ModelPart part) { return equals(of(part)); }
        boolean finite() {
            return Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)
                    && Float.isFinite(xRot) && Float.isFinite(yRot) && Float.isFinite(zRot)
                    && Float.isFinite(xScale) && Float.isFinite(yScale) && Float.isFinite(zScale);
        }
        private void apply(PoseStack stack) {
            stack.translate(x / 16f, y / 16f, z / 16f);
            if (xRot != 0 || yRot != 0 || zRot != 0)
                stack.mulPose(new Quaternionf().rotationZYX(zRot, yRot, xRot));
            if (xScale != 1 || yScale != 1 || zScale != 1) stack.scale(xScale, yScale, zScale);
        }
    }

    public static void remember(UUID actor, ModelPart after, Runnable nativeKeep) {
        var previous = KEEP.get();
        KEEP.set(new Keep(actor, after));
        try { nativeKeep.run(); }
        finally { restore(KEEP, previous); }
    }

    public static Snapshot recordSnapshot() {
        var keep = KEEP.get();
        if (keep == null || keep.actor == null || keep.part == null) return null;
        var pose = PartPose.of(keep.part);
        return pose.finite() ? new Snapshot(keep.actor, new WeakReference<>(keep.part), pose) : null;
    }

    public static void render(UUID actor, ModelPart parentBody, PoseStack stack, Runnable nativeRender) {
        var previous = RENDER.get();
        RENDER.set(new Render(actor, parentBody, stack));
        try { nativeRender.run(); }
        finally { restore(RENDER, previous); }
    }

    /** Called inside the native body's callback, after its translateAndRotate operation. */
    public static void carried(PoseStack stack, ModelPart part, Matrix4f root, Matrix3f rootNormal, Runnable nativeDraw) {
        var pose = PartPose.of(part);
        var expected = new PoseStack();
        expected.last().pose().set(root);
        expected.last().normal().set(rootNormal);
        pose.apply(expected);
        var carried = new Matrix4f(stack.last().pose());
        var normal = new Matrix3f(stack.last().normal());
        boolean proven = pose.finite() && carried.isFinite() && normal.isFinite()
                && expected.last().pose().equals(carried) && expected.last().normal().equals(normal);
        var previous = BODY.get();
        BODY.set(new Body(part, stack, pose, carried, normal, proven));
        try { nativeDraw.run(); }
        finally { restore(BODY, previous); }
    }

    public static boolean suppresses(PoseStack stack, UUID actor) {
        if (!aligned(stack, actor)) return false;
        // This original accessor expires stale entries using Touch's own EMF frame counter.
        if (TouchCapeStateAccess.skyweave$current(actor) == null) return false;
        var nativeEntry = TouchCapeStateAccess.skyweave$entries().get(actor);
        return nativeEntry instanceof TouchCapeSnapshot entry && owns(stack, actor, entry.skyweave$snapshot());
    }

    private static boolean aligned(PoseStack stack, UUID actor) {
        var body = BODY.get(); var render = RENDER.get();
        return body != null && render != null && body.proven && actor != null && actor.equals(render.actor)
                && body.stack == stack && render.stack == stack && render.part == body.part
                && body.pose.matches(body.part) && body.carried.equals(stack.last().pose())
                && body.normal.equals(stack.last().normal());
    }

    static boolean owns(PoseStack stack, UUID actor, Snapshot snapshot) {
        return aligned(stack, actor) && snapshot != null && actor.equals(snapshot.actor)
                && snapshot.part.get() == BODY.get().part && snapshot.pose.matches(BODY.get().part);
    }

    private static <T> void restore(ThreadLocal<T> local, T previous) {
        if (previous == null) local.remove(); else local.set(previous);
    }
}
