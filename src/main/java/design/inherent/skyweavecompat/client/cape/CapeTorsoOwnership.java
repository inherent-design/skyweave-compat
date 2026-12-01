package design.inherent.skyweavecompat.client.cape;

import com.mojang.blaze3d.vertex.PoseStack;
import design.inherent.skyweavecompat.mixin.client.cape.TouchCapeStateAccess;
import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Proves one existing native Moves torso carry; never supplies a second attachment transform. */
public final class CapeTorsoOwnership {
    private static final ThreadLocal<Keep> KEEP = new ThreadLocal<>();
    private static final ThreadLocal<Body> BODY = new ThreadLocal<>();
    private static final ThreadLocal<Render> RENDER = new ThreadLocal<>();
    private static final ThreadLocal<Call> CALL = new ThreadLocal<>();
    private CapeTorsoOwnership() {}

    private record Keep(UUID actor, ModelPart part) {}
    private record Render(UUID actor, ModelPart part, PoseStack stack) {}
    private record Body(ModelPart part, PoseStack stack, PartPose pose, Matrix4f carried,
                        Matrix3f normal, boolean proven) {}
    private static final class Call {
        final ModelPart part;
        final PoseStack stack;
        final PartPose pose;
        final Matrix4f root;
        final Matrix3f normal;
        int observations;
        Body translated;
        Call(ModelPart part, PoseStack stack) {
            this.part = part; this.stack = stack; pose = PartPose.of(part);
            root = new Matrix4f(stack.last().pose()); normal = new Matrix3f(stack.last().normal());
        }
    }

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

    /** Owns only the existing Moves cape-to-body invocation. */
    public static void carry(PoseStack stack, ModelPart part, Runnable nativeBody) {
        var previous = CALL.get();
        CALL.set(new Call(part, stack));
        try { nativeBody.run(); }
        finally { restore(CALL, previous); }
    }

    public static boolean observes(PoseStack stack, ModelPart part) {
        var call = CALL.get();
        return call != null && call.part == part && call.stack == stack;
    }

    /** Observes the original ModelPart operation, including the renderer's native math. */
    public static void translated(PoseStack stack, ModelPart part, Matrix4f before, Matrix3f beforeNormal) {
        var call = CALL.get();
        if (call == null || call.part != part || call.stack != stack) return;
        call.observations++;
        var pose = PartPose.of(part); var carried = new Matrix4f(stack.last().pose());
        var normal = new Matrix3f(stack.last().normal());
        boolean proven = pose.finite() && call.root.isFinite() && call.normal.isFinite()
                && carried.isFinite() && normal.isFinite()
                && call.pose.matches(part) && call.root.equals(before) && call.normal.equals(beforeNormal);
        call.translated = new Body(part, stack, pose, carried, normal, proven);
    }

    /** Keeps the exact observed output through the original cape callback. */
    public static void draw(PoseStack stack, ModelPart part, Runnable nativeDraw) {
        var call = CALL.get();
        var previous = BODY.get();
        BODY.set(call != null && call.part == part && call.stack == stack && call.observations == 1
                ? call.translated : null);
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

    /** The current native Moves operation already carried this render's exact torso basis. */
    public static boolean carries(PoseStack stack, UUID actor) {
        return aligned(stack, actor);
    }

    static boolean owns(PoseStack stack, UUID actor, Snapshot snapshot) {
        return aligned(stack, actor) && snapshot != null && actor.equals(snapshot.actor)
                && snapshot.part.get() == BODY.get().part && snapshot.pose.matches(BODY.get().part);
    }

    private static <T> void restore(ThreadLocal<T> local, T previous) {
        if (previous == null) local.remove(); else local.set(previous);
    }
}
