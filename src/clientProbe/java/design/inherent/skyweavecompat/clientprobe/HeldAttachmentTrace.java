/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import org.joml.*;

/** Passive same-invocation native attachment/quad-input join; no render or pose reconstruction. */
public final class HeldAttachmentTrace {
    private record Scope(JsonObject row, JsonArray emissions) { }
    private record Token(Scope previous, Scope current) { }
    private static final ThreadLocal<Scope> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<Object> ENCODER_QUAD = new ThreadLocal<>();
    private HeldAttachmentTrace() { }

    public static Object begin(Object model, LivingEntity actor, ItemStack stack, HumanoidArm arm, PoseStack pose) {
        var previous = ACTIVE.get(); var row = ClientHeldReviewProbe.attachmentHeader(actor, stack, arm);
        if (row == null) row = ClientAnimationReviewProbe.attachmentHeader(actor, stack, arm);
        Scope current = null;
        if (row != null) {
            row.add("extensionEntryMatrix", matrix(pose.last().pose()));
            row.addProperty("modelIdentity", System.identityHashCode(model));
            row.addProperty("nativeModelClass", model.getClass().getName());
            row.addProperty("deliveredStack", stack.toString());
            row.add("actualArmMesh", HeldMeshTrace.snapshot(actor, model, row.get("frameOrdinal").getAsInt()));
            row.addProperty("basisScope", "Native post-translateToHand and original quad-emitter input; arm cube bounds are definitions, not independently observed visible hand mesh");
            if (model instanceof HumanoidModel<?> humanoid) {
                var part = arm == HumanoidArm.RIGHT ? humanoid.rightArm : humanoid.leftArm;
                row.addProperty("armIdentity", System.identityHashCode(part));
                row.add("armDefinition", armDefinition(part));
            }
            var emissions = new JsonArray(); row.add("quadEmissions", emissions);
            current = new Scope(row, emissions);
        }
        ACTIVE.set(current); return new Token(previous, current);
    }
    public static void afterNativeHand(PoseStack pose) {
        var scope = ACTIVE.get();
        if (scope != null) scope.row.add("nativeHandOperationMatrix", matrix(pose.last().pose()));
    }
    public static Object beginBlockItem(JsonObject row, PoseStack pose) {
        var previous = ACTIVE.get(); Scope current = null;
        if (row != null) {
            row.add("extensionEntryMatrix", matrix(pose.last().pose()));
            var emissions = new JsonArray(); row.add("quadEmissions", emissions); current = new Scope(row, emissions);
        }
        ACTIVE.set(current); return new Token(previous, current);
    }
    public static void end(Object token, boolean returned) {
        var value = (Token) token;
        try {
            if (value.current != null) {
                value.current.row.addProperty("nativeExtensionReturned", returned);
                if (value.current.row.has("jukeboxPacket")) value.current.row.addProperty("nativeBlockRendererReturned", returned);
                else if (value.current.row.has("animationPacket")) value.current.row.addProperty("nativeItemLayerReturned", returned);
                value.current.row.addProperty("handOperationObserved", value.current.row.has("nativeHandOperationMatrix"));
                value.current.row.addProperty("emitterCallsObserved", value.current.emissions.size());
                ClientHeldReviewProbe.attachmentCompleted(value.current.row);
                ClientAnimationReviewProbe.attachmentCompleted(value.current.row);
            }
        } finally {
            if (value.previous == null) ACTIVE.remove(); else ACTIVE.set(value.previous);
        }
    }
    public static Matrix4f beforeEmitter(PoseStack pose) {
        return ACTIVE.get() == null ? null : new Matrix4f(pose.last().pose());
    }
    public static void emitted(Matrix4f before, PoseStack pose, List<BakedQuad> quads, ItemStack stack) {
        emitted(before, pose.last().pose(), quads, stack.toString(), "ItemRenderer operation");
    }
    public static void encoded(Matrix4f before, PoseStack.Pose pose, Object quad) {
        var scope = ACTIVE.get();
        if (scope == null || before == null) return;
        if (quad instanceof BakedQuad baked) {
            emitted(before, pose.pose(), List.of(baked), scope.row.get("deliveredStack").getAsString(),
                    "Sodium BakedModelEncoder original RETURN");
        } else {
            scope.row.addProperty("unobservedEncoderQuadClass", quad.getClass().getName());
        }
    }
    public static Matrix4f beforeEncoder(PoseStack.Pose pose) {
        return ACTIVE.get() == null ? null : new Matrix4f(pose.pose());
    }
    public static Object beginEncoder(Object quad) {
        var previous = ENCODER_QUAD.get(); ENCODER_QUAD.set(quad); return previous;
    }
    public static void endEncoder(Object previous) {
        if (previous == null) ENCODER_QUAD.remove(); else ENCODER_QUAD.set(previous);
    }
    public static Object beforeNativePush(Object writer, long address, int count,
            com.mojang.blaze3d.vertex.VertexFormat format) {
        var scope = ACTIVE.get();
        if (scope == null || !scope.row.has("animationPacket")) return null;
        var rows = scope.row.has("nativeEncodedSubmissions") ? scope.row.getAsJsonArray("nativeEncodedSubmissions") : new JsonArray();
        scope.row.add("nativeEncodedSubmissions", rows);
        if (rows.size() >= 512) { scope.row.addProperty("nativeEncodedSubmissionsTruncated", true); return null; }
        var row = new JsonObject(); rows.add(row); row.addProperty("originalNativePushReturned", false);
        try {
            row.addProperty("writerClass", writer.getClass().getName());
            row.addProperty("actualVertexCount", count); row.addProperty("actualStrideBytes", format.getVertexSize());
            var quad = ENCODER_QUAD.get(); row.addProperty("quadIdentity", System.identityHashCode(quad));
            row.addProperty("quadClass", quad == null ? "null" : quad.getClass().getName());
            if (quad instanceof BakedQuad baked) row.addProperty("sprite", baked.getSprite().contents().name().toString());
            // Exact stable encoder allocates 144 bytes, fills four EntityVertex records,
            // then invokes this push before closing its own MemoryStack. Never retain the address.
            if (address == 0 || count != 4 || format.getVertexSize() != 36)
                throw new IllegalStateException("Unsupported native item buffer layout/count");
            var positions = new JsonArray();
            for (int i = 0; i < count; i++) {
                long vertex = address + (long) i * 36;
                positions.add(numbers(new float[]{org.lwjgl.system.MemoryUtil.memGetFloat(vertex),
                        org.lwjgl.system.MemoryUtil.memGetFloat(vertex + 4), org.lwjgl.system.MemoryUtil.memGetFloat(vertex + 8)}));
            }
            row.add("actualEncodedPositions", positions);
        } catch (Exception error) { row.addProperty("observerError", error.toString()); }
        return row;
    }
    public static void nativePushReturned(Object token) {
        if (token instanceof JsonObject row) row.addProperty("originalNativePushReturned", true);
    }
    public static boolean jukeboxVertexActive() {
        var scope = ACTIVE.get(); return scope != null && scope.row.has("jukeboxPacket");
    }
    public static void jukeboxVertexWritten(Object writer, long address, int stride, int positionOffset,
            float x, float y, float z, boolean returnedSelf) {
        var scope = ACTIVE.get(); if (!jukeboxVertexActive()) return;
        var rows = scope.row.has("nativeDirectVertexWrites") ? scope.row.getAsJsonArray("nativeDirectVertexWrites") : new JsonArray();
        scope.row.add("nativeDirectVertexWrites", rows);
        if (rows.size() >= 128) { scope.row.addProperty("nativeDirectVerticesTruncated", true); return; }
        var row = new JsonObject(); rows.add(row);
        row.addProperty("writerClass", writer.getClass().getName()); row.addProperty("originalAddVertexReturnedSelf", returnedSelf);
        row.addProperty("strideBytes", stride); row.addProperty("positionOffset", positionOffset);
        try {
            if (address == 0 || stride != 36 || positionOffset < 0 || positionOffset + 12 > stride)
                throw new IllegalStateException("Unsupported native jukebox vertex layout");
            row.add("actualArgumentPosition", numbers(new float[]{x, y, z}));
            row.add("actualEncodedPosition", numbers(new float[]{org.lwjgl.system.MemoryUtil.memGetFloat(address + positionOffset),
                    org.lwjgl.system.MemoryUtil.memGetFloat(address + positionOffset + 4), org.lwjgl.system.MemoryUtil.memGetFloat(address + positionOffset + 8)}));
        } catch (Exception error) { row.addProperty("observerError", error.toString()); }
    }
    public static void modelDispatch(Object model, String route) {
        var scope = ACTIVE.get();
        if (scope == null) return;
        var rows = scope.row.has("modelDispatches") ? scope.row.getAsJsonArray("modelDispatches") : new JsonArray();
        scope.row.add("modelDispatches", rows);
        if (rows.size() >= 16) { scope.row.addProperty("modelDispatchesTruncated", true); return; }
        var row = new JsonObject(); row.addProperty("route", route);
        row.addProperty("modelClass", model.getClass().getName());
        row.addProperty("modelIdentity", System.identityHashCode(model)); rows.add(row);
    }
    private static void emitted(Matrix4f before, Matrix4f after, List<BakedQuad> quads, String stack, String route) {
        var scope = ACTIVE.get();
        if (scope == null || before == null || quads.isEmpty()) return;
        if (scope.emissions.size() >= 256) { scope.row.addProperty("emissionsTruncated", true); return; }
        var row = new JsonObject(); var geometry = new JsonArray(); row.add("quads", geometry);
        row.addProperty("route", route);
        row.add("nativeEmitterInputMatrix", matrix(before));
        row.add("matrixAfterNativeEmitter", matrix(after));
        row.addProperty("originalEmitterOperationCompleted", true);
        row.addProperty("deliveredStack", stack); row.addProperty("nativeQuadCount", quads.size());
        for (var quad : quads) {
            if (geometry.size() >= 128) { row.addProperty("quadsTruncated", true); break; }
            var data = quad.getVertices(); int stride = data.length / 4;
            var q = new JsonObject(); q.addProperty("direction", quad.getDirection().name());
            q.addProperty("sprite", quad.getSprite().contents().name().toString());
            q.addProperty("quadIdentity", System.identityHashCode(quad));
            q.addProperty("spriteIdentity", System.identityHashCode(quad.getSprite()));
            q.addProperty("vertexStrideInts", stride);
            if (data.length % 4 != 0 || stride < 3) { q.addProperty("invalidLayout", true); geometry.add(q); continue; }
            var local = new JsonArray(); var presented = new JsonArray();
            for (int i = 0; i < 4; i++) {
                var point = new Vector3f(Float.intBitsToFloat(data[i * stride]),
                        Float.intBitsToFloat(data[i * stride + 1]), Float.intBitsToFloat(data[i * stride + 2]));
                local.add(vector(point)); presented.add(vector(before.transformPosition(new Vector3f(point))));
            }
            q.add("localVertices", local); q.add("nativeTransformedVertices", presented); geometry.add(q);
        }
        scope.emissions.add(row);
    }
    private static JsonArray armDefinition(ModelPart arm) {
        var result = new JsonArray();
        try {
            var cubes = ModelPart.class.getDeclaredField("cubes"); cubes.setAccessible(true);
            for (var part : arm.getAllParts().limit(16).toList()) {
                var row = new JsonObject(); row.addProperty("partIdentity", System.identityHashCode(part));
                row.add("localPositionRotation", numbers(new float[]{part.x, part.y, part.z, part.xRot, part.yRot, part.zRot}));
                var bounds = new JsonArray();
                for (Object cube : (List<?>) cubes.get(part)) {
                    var c = (ModelPart.Cube) cube;
                    bounds.add(numbers(new float[]{c.minX, c.minY, c.minZ, c.maxX, c.maxY, c.maxZ}));
                }
                row.add("cubeBoundsModelPixels", bounds); result.add(row);
            }
        } catch (ReflectiveOperationException error) {
            var row = new JsonObject(); row.addProperty("observerError", error.toString()); result.add(row);
        }
        return result;
    }
    private static JsonArray matrix(Matrix4f matrix) { return numbers(matrix.get(new float[16])); }
    private static JsonArray vector(Vector3f vector) { return numbers(new float[]{vector.x, vector.y, vector.z}); }
    private static JsonArray numbers(float[] values) {
        var result = new JsonArray();
        for (float value : values) { if (Float.isFinite(value)) result.add(value); else result.add(Float.toString(value)); }
        return result;
    }
}
