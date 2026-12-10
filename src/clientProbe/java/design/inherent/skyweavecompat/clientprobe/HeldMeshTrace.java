/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.*;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.system.MemoryUtil;

/** Same native actor/model/frame join, limited to original arm cube consumers. */
public final class HeldMeshTrace {
    private record Part(String arm, ModelPart modelPart) { }
    private record Frame(LivingEntity actor, Object model, int ordinal,
            IdentityHashMap<ModelPart.Cube, Part> cubes, JsonArray meshes, JsonObject callerBasis) { }
    private record PlayerToken(Frame previous) { }
    private record EntityToken(JsonObject previous, JsonObject current) { }
    private static final ThreadLocal<JsonObject> ENTITY = new ThreadLocal<>();
    private record Cube(Frame frame, JsonObject row) { }
    private record CubeToken(Cube previous, Cube current) { }
    private record CuboidToken(JsonObject previous, JsonObject current) { }
    private static final ThreadLocal<Frame> FRAME = new ThreadLocal<>();
    private static final ThreadLocal<Cube> CUBE = new ThreadLocal<>();
    private static final ThreadLocal<JsonObject> CUBOID = new ThreadLocal<>();
    private HeldMeshTrace() { }

    public static Object beginEntity(LivingEntity actor, double x, double y, double z, float partial, PoseStack pose) {
        var previous = ENTITY.get(); JsonObject current = null;
        int ordinal = ClientAnimationReviewProbe.meshFrame(actor);
        if (ordinal >= 0) {
            var mc = net.minecraft.client.Minecraft.getInstance(); var camera = mc.gameRenderer.getMainCamera().getPosition();
            current = new JsonObject(); current.addProperty("actorIdentity", System.identityHashCode(actor));
            current.addProperty("frameOrdinal", ordinal); current.addProperty("partial", partial);
            current.add("callerPose", numbers(pose.last().pose().get(new float[16])));
            current.add("actualRelativeArguments", numbers(new double[]{x, y, z}));
            current.add("camera", numbers(new double[]{camera.x, camera.y, camera.z}));
            var interpolated = new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partial, actor.xOld, actor.getX()),
                    net.minecraft.util.Mth.lerp(partial, actor.yOld, actor.getY()), net.minecraft.util.Mth.lerp(partial, actor.zOld, actor.getZ()));
            double delta = interpolated.distanceTo(new net.minecraft.world.phys.Vec3(x + camera.x, y + camera.y, z + camera.z));
            current.addProperty("actorCameraArgumentDelta", delta);
            current.addProperty("actorCameraArgumentsMatch", Double.isFinite(delta) && delta <= 1e-4);
            current.addProperty("originalDispatcherReturned", false);
        }
        ENTITY.set(current); return new EntityToken(previous, current);
    }
    public static void endEntity(Object token, boolean returned) {
        var value = (EntityToken) token;
        try { if (value.current != null) value.current.addProperty("originalDispatcherReturned", returned); }
        finally { if (value.previous == null) ENTITY.remove(); else ENTITY.set(value.previous); }
    }

    public static Object beginPlayer(LivingEntity actor, Object model) {
        var previous = FRAME.get();
        int ordinal = ClientHeldReviewProbe.meshFrame(actor);
        if (ordinal < 0) ordinal = ClientAnimationReviewProbe.meshFrame(actor);
        Frame current = null;
        if (ordinal >= 0 && model instanceof HumanoidModel<?> humanoid) {
            current = new Frame(actor, model, ordinal, new IdentityHashMap<>(), new JsonArray(), ENTITY.get());
            try {
                var cubes = ModelPart.class.getDeclaredField("cubes"); cubes.setAccessible(true);
                for (var arm : List.of(Map.entry("LEFT", humanoid.leftArm), Map.entry("RIGHT", humanoid.rightArm))) {
                    var parts = arm.getValue().getAllParts().limit(17).toList();
                    if (parts.size() > 16) {
                        var row = new JsonObject(); row.addProperty("observerError", "Arm subtree exceeds observer bound");
                        current.meshes.add(row); continue;
                    }
                    for (var part : parts) {
                        for (Object cube : (List<?>) cubes.get(part)) {
                            var prior = current.cubes.put((ModelPart.Cube) cube, new Part(arm.getKey(), part));
                            if (prior != null) {
                                var row = new JsonObject(); row.addProperty("observerError", "Ambiguous shared arm cube identity");
                                current.meshes.add(row);
                            }
                        }
                    }
                }
            } catch (ReflectiveOperationException error) {
                var row = new JsonObject(); row.addProperty("observerError", error.toString()); current.meshes.add(row);
            }
        }
        FRAME.set(current); return new PlayerToken(previous);
    }
    public static void endPlayer(Object token, boolean returned) {
        var previous = ((PlayerToken) token).previous;
        try {
            var frame = FRAME.get();
            if (frame != null) ClientAnimationReviewProbe.nativePlayerMesh(frame.actor, frame.model,
                    frame.ordinal, frame.meshes, returned, frame.callerBasis);
        } finally { if (previous == null) FRAME.remove(); else FRAME.set(previous); }
    }
    public static Object beginCube(ModelPart.Cube cube) {
        var previous = CUBE.get(); var frame = FRAME.get(); Cube current = null;
        if (frame != null && frame.cubes.containsKey(cube) && frame.meshes.size() < 32) {
            var part = frame.cubes.get(cube); var row = new JsonObject();
            row.addProperty("physicalArm", part.arm); row.addProperty("partIdentity", System.identityHashCode(part.modelPart));
            row.add("actualPartAtCubeCompile", partPose(part.modelPart));
            row.addProperty("nativeCubeIdentity", System.identityHashCode(cube));
            row.add("cuboidConsumers", new JsonArray()); current = new Cube(frame, row);
        } else if (frame != null && frame.cubes.containsKey(cube) && frame.meshes.size() == 32) {
            var row = new JsonObject(); row.addProperty("observerError", "Arm cube consumer collection truncated");
            frame.meshes.add(row);
        }
        CUBE.set(current); return new CubeToken(previous, current);
    }
    public static void endCube(Object token, boolean returned) {
        var value = (CubeToken) token;
        try {
            if (value.current != null) {
                value.current.row.addProperty("originalCubeCompileReturned", returned);
                value.current.frame.meshes.add(value.current.row);
            }
        } finally { if (value.previous == null) CUBE.remove(); else CUBE.set(value.previous); }
    }
    public static Object beginCuboid(PoseStack.Pose pose, Object cuboid) {
        var previous = CUBOID.get(); var cube = CUBE.get(); JsonObject current = null;
        if (cube != null && cube.frame == FRAME.get() && cube.row.getAsJsonArray("cuboidConsumers").size() < 4) {
            current = new JsonObject(); current.addProperty("nativeCuboidClass", cuboid.getClass().getName());
            current.addProperty("nativeCuboidIdentity", System.identityHashCode(cuboid));
            current.add("nativeConsumerMatrix", numbers(pose.pose().get(new float[16])));
            try {
                var fields = List.of("originX", "originY", "originZ", "sizeX", "sizeY", "sizeZ");
                var bounds = new float[6];
                for (int i = 0; i < fields.size(); i++) bounds[i] = cuboid.getClass().getField(fields.get(i)).getFloat(cuboid);
                current.add("actualCuboidOriginSize", numbers(bounds));
            } catch (ReflectiveOperationException error) { current.addProperty("observerError", error.toString()); }
            cube.row.getAsJsonArray("cuboidConsumers").add(current);
        } else if (cube != null && cube.frame == FRAME.get()) {
            cube.row.addProperty("observerError", "Native cuboid consumers exceed observer bound");
        }
        CUBOID.set(current); return new CuboidToken(previous, current);
    }
    public static void endCuboid(Object token, PoseStack.Pose pose, boolean returned) {
        var value = (CuboidToken) token;
        try {
            if (value.current != null) {
                value.current.addProperty("originalCuboidRenderReturned", returned);
                value.current.add("consumerMatrixAfter", numbers(pose.pose().get(new float[16])));
            }
        } finally { if (value.previous == null) CUBOID.remove(); else CUBOID.set(value.previous); }
    }
    public static void emitted(long address, int count) {
        var row = CUBOID.get(); if (row == null) return;
        row.addProperty("actualEmittedVertexCount", count);
        try {
            var format = (VertexFormat) Class.forName("net.caffeinemc.mods.sodium.api.vertex.format.common.EntityVertex")
                    .getField("FORMAT").get(null);
            int stride = format.getVertexSize(); row.addProperty("actualVertexStrideBytes", stride);
            if (stride != 36 || count < 0 || count > 24 || count % 4 != 0) {
                row.addProperty("observerError", "Unsupported actual native cuboid buffer layout/count"); return;
            }
            var vertices = new JsonArray();
            // Read only the native caller's populated allocation while it is live, before native push/free.
            for (int i = 0; i < count; i++) {
                long vertex = address + (long) i * stride;
                vertices.add(numbers(new float[]{MemoryUtil.memGetFloat(vertex), MemoryUtil.memGetFloat(vertex + 4),
                        MemoryUtil.memGetFloat(vertex + 8)}));
            }
            row.add("actualEncodedPositions", vertices);
        } catch (ReflectiveOperationException error) { row.addProperty("observerError", error.toString()); }
    }
    public static JsonObject snapshot(LivingEntity actor, Object model, int ordinal) {
        var row = new JsonObject(); var frame = FRAME.get();
        boolean matches = frame != null && frame.actor == actor && frame.model == model && frame.ordinal == ordinal;
        row.addProperty("actorModelFrameMatches", matches);
        if (matches) {
            row.addProperty("actorIdentity", System.identityHashCode(actor));
            row.addProperty("modelIdentity", System.identityHashCode(model)); row.addProperty("frameOrdinal", ordinal);
            row.add("completedArmCubeConsumersBeforeItem", frame.meshes.deepCopy());
        }
        return row;
    }
    public static JsonObject partPose(ModelPart part) {
        var row = new JsonObject();
        row.addProperty("partIdentity", System.identityHashCode(part));
        row.add("position", numbers(new float[]{part.x, part.y, part.z}));
        row.add("rotation", numbers(new float[]{part.xRot, part.yRot, part.zRot}));
        row.add("scale", numbers(new float[]{part.xScale, part.yScale, part.zScale}));
        return row;
    }
    private static JsonArray numbers(double[] values) {
        var row = new JsonArray();
        for (double value : values) { if (Double.isFinite(value)) row.add(value); else row.add(Double.toString(value)); }
        return row;
    }
    private static JsonArray numbers(float[] values) {
        var row = new JsonArray();
        for (float value : values) { if (Float.isFinite(value)) row.add(value); else row.add(Float.toString(value)); }
        return row;
    }
}
