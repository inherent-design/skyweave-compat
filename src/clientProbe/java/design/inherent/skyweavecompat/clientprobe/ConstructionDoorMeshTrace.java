/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Array;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/** Read actual selected Sodium block submissions; never query or change a world on its worker. */
public final class ConstructionDoorMeshTrace {
    private ConstructionDoorMeshTrace() {}
    private record Selection(int ordinal, BlockPos pos, long resourceRevision, String blockId, boolean upperPart) {}
    private record Scope(Selection selection, BlockPos sectionOrigin, JsonObject row, JsonArray quads) {}
    private record Push(Object builder, int count, JsonObject row, Scope scope) {}
    private static volatile Selection selected;
    private static volatile String failure;
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<JsonObject> QUAD = new ThreadLocal<>();
    private static final List<JsonObject> COMPLETED = new ArrayList<>();
    private static int nextId;

    public static void select(int ordinal, BlockPos pos, long resourceRevision) {
        synchronized (COMPLETED) { COMPLETED.clear(); nextId = 0; failure = null; }
        selected = new Selection(ordinal, pos.immutable(), resourceRevision, "copycats:copycat_sliding_door", true);
    }

    public static void selectSurface(int ordinal, BlockPos pos, long resourceRevision, String blockId) {
        synchronized (COMPLETED) { COMPLETED.clear(); nextId = 0; failure = null; }
        selected = new Selection(ordinal, pos.immutable(), resourceRevision, blockId, false);
    }

    public static Object begin(BakedModel model, BlockState state, BlockPos pos, BlockPos origin) {
        Scope previous = CURRENT.get(); CURRENT.remove();
        var selection = selected;
        if (selection == null || !(selection.pos.equals(pos) || selection.upperPart && selection.pos.above().equals(pos))
                || !BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString().equals(selection.blockId)) return previous;
        var row = new JsonObject(); row.addProperty("caseOrdinal", selection.ordinal);
        row.addProperty("position", pos.toShortString()); row.addProperty("localBlockOrigin", origin.toShortString());
        row.addProperty("state", state.toString()); row.addProperty("modelClass", model.getClass().getName());
        row.addProperty("resourceRevision", selection.resourceRevision);
        row.addProperty("workerThread", Thread.currentThread().getName());
        var quads = new JsonArray(); row.add("submissions", quads);
        CURRENT.set(new Scope(selection, pos.subtract(origin).immutable(), row, quads)); return previous;
    }

    public static void end(Object previous, boolean returned) {
        var scope = CURRENT.get();
        try {
            if (scope != null && scope.selection == selected) {
                scope.row.addProperty("originalRenderModelReturned", returned);
                synchronized (COMPLETED) {
                    if (COMPLETED.size() >= 128) failure = "Door model observation bound exceeded";
                    else { scope.row.addProperty("compileId", ++nextId); COMPLETED.add(scope.row); }
                }
            }
        } finally { if (previous == null) CURRENT.remove(); else CURRENT.set((Scope) previous); }
    }

    public static Object beginQuad() {
        var previous = QUAD.get(); if (CURRENT.get() == null) QUAD.remove(); else QUAD.set(new JsonObject()); return previous;
    }
    public static void endQuad(Object previous) { if (previous == null) QUAD.remove(); else QUAD.set((JsonObject) previous); }
    public static void sprite(TextureAtlasSprite sprite) {
        var quad = QUAD.get(); if (quad != null) {
            quad.addProperty("nativeSpriteLookupReturned", true);
            quad.addProperty("sprite", sprite == null ? "none" : sprite.contents().name().toString());
        }
    }

    private static Object field(Object value, String name) throws ReflectiveOperationException {
        for (Class<?> type = value.getClass(); type != null; type = type.getSuperclass()) {
            try { var field = type.getDeclaredField(name); field.setAccessible(true); return field.get(value); }
            catch (NoSuchFieldException absent) { /* Search only the native object's declared hierarchy. */ }
        }
        throw new NoSuchFieldException(name);
    }

    public static Object beforePush(Object builder, Object vertices, int materialBits) {
        var scope = CURRENT.get(); if (scope == null || scope.selection != selected) return null;
        try {
            if (scope.quads.size() >= 512 || Array.getLength(vertices) != 4 || QUAD.get() == null)
                throw new IllegalStateException("Unsupported/bounded native static quad submission: observed="+scope.quads.size()+", vertices="+Array.getLength(vertices)+", quadScope="+(QUAD.get()!=null));
            var row = QUAD.get().deepCopy(); row.addProperty("materialBits", materialBits);
            row.addProperty("sectionOrigin", scope.sectionOrigin.toShortString());
            var positions = new JsonArray(); var attributes = new JsonArray();
            for (int i = 0; i < 4; i++) {
                Object vertex = Array.get(vertices, i); var point = new JsonArray(); var attr = new JsonObject();
                int[] offsets = {scope.sectionOrigin.getX(), scope.sectionOrigin.getY(), scope.sectionOrigin.getZ()};
                int axis = 0; for (String key : List.of("x", "y", "z")) {
                    float value = ((Number) field(vertex, key)).floatValue();
                    if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite static native vertex");
                    point.add((double) value + offsets[axis++]);
                    attr.addProperty(key, value);
                }
                for (String key : List.of("color", "light")) attr.addProperty(key, (Number) field(vertex, key));
                for (String key : List.of("u", "v", "ao")) {
                    float value = ((Number) field(vertex, key)).floatValue();
                    if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite static native attribute");
                    attr.addProperty(key, value);
                }
                positions.add(point); attributes.add(attr);
            }
            row.add("worldPositionsBeforeEncoder", positions); row.add("nativeVertexAttributes", attributes);
            int count = ((Number) field(builder, "vertexCount")).intValue();
            row.addProperty("originalPushReturned", false); scope.quads.add(row);
            return new Push(builder, count, row, scope);
        } catch (Throwable error) { failure = error.toString(); return null; }
    }

    public static void pushed(Object token) {
        if (!(token instanceof Push push)) return;
        try {
            push.row.addProperty("originalPushReturned", true);
            int after = ((Number) field(push.builder, "vertexCount")).intValue();
            int stride = ((Number) field(push.builder, "stride")).intValue();
            if (after != push.count + 4 || stride <= 0 || stride > 128) throw new IllegalStateException("Unsupported native encoded static quad layout");
            var buffer = ((ByteBuffer) field(push.builder, "buffer")).duplicate();
            byte[] bytes = new byte[4 * stride]; buffer.position(Math.multiplyExact(push.count, stride)); buffer.get(bytes);
            push.row.addProperty("nativeStrideBytes", stride); push.row.addProperty("nativeCountBefore", push.count);
            push.row.addProperty("nativeCountAfter", after);
            push.row.addProperty("nativeEncoderClass", field(push.builder, "encoder").getClass().getName());
            push.row.addProperty("nativeEncodedBytesBase64", Base64.getEncoder().encodeToString(bytes));
            String encoder = push.row.get("nativeEncoderClass").getAsString();
            boolean veil452 = net.neoforged.fml.ModList.get().getModContainerById("veil")
                    .map(mod -> mod.getModInfo().getVersion().toString().equals("4.5.2")).orElse(false);
            if (stride == 24 && veil452 && encoder.startsWith("foundry.veil.forge.compat.sodium.VeilChunkVertex$$Lambda")) {
                var packed = ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.nativeOrder());
                var points = new JsonArray(); var colors = new JsonArray();
                int[] origin = {push.scope.sectionOrigin.getX(), push.scope.sectionOrigin.getY(), push.scope.sectionOrigin.getZ()};
                for (int i = 0; i < 4; i++) {
                    int hi = packed.getInt(i * stride), lo = packed.getInt(i * stride + 4); var point = new JsonArray();
                    for (int axis = 0; axis < 3; axis++) {
                        int quantized = ((hi >>> (10 * axis) & 1023) << 10) | (lo >>> (10 * axis) & 1023);
                        double world = quantized * (32.0 / 1048576) - 8 + origin[axis];
                        double input = push.row.getAsJsonArray("worldPositionsBeforeEncoder").get(i).getAsJsonArray().get(axis).getAsDouble();
                        if (Math.abs(world - input) > 32.0 / 1048576 + 2e-6)
                            throw new IllegalStateException("Native packed static coordinate disagrees with admitted codec/input");
                        point.add(world);
                    }
                    points.add(point); colors.add(packed.getInt(i * stride + 8));
                }
                push.row.add("decodedWorldPositions", points); push.row.add("packedColorsABGR", colors);
                push.row.addProperty("coordinateQuantum", 32.0 / 1048576);
                push.row.addProperty("coordinateCodec", "Veil4.5.2/Sodium0.8.14 native24byte; source-traced20bit position; packed normals retained, not decoded");
            } else push.row.addProperty("coordinateDecodeUnavailable", "Unqualified encoder/stride; raw bytes and native inputs retained");
        } catch (Throwable error) { push.row.addProperty("observationError", error.toString()); failure = error.toString(); }
    }

    public static String failure() { return failure; }
    public static void stop() { selected = null; }
    public static JsonArray compileIds(int ordinal, String state) {
        var ids = new JsonArray(); synchronized (COMPLETED) {
            for (var row : COMPLETED) if (row.get("caseOrdinal").getAsInt() == ordinal
                    && row.get("state").getAsString().equals(state) && row.get("originalRenderModelReturned").getAsBoolean())
                ids.add(row.get("compileId"));
        } return ids;
    }

    public static JsonArray snapshot() {
        var rows = new JsonArray(); synchronized (COMPLETED) { COMPLETED.forEach(row -> rows.add(row.deepCopy())); } return rows;
    }

    public static int maximumCompileId() {
        synchronized (COMPLETED) { return nextId; }
    }
    public static JsonArray latest(net.minecraft.client.Minecraft mc, BlockPos lower, String material) {
        return latestAfter(mc, lower, material, 0);
    }
    public static JsonArray latestAfter(net.minecraft.client.Minecraft mc, BlockPos lower, String material, int minimumCompileId) {
        if (failure != null) throw new IllegalStateException(failure);
        var rows = new JsonArray();
        synchronized (COMPLETED) {
            for (var pos : List.of(lower, lower.above())) {
                String state = mc.level.getBlockState(pos).toString();
                JsonObject found = null;
                for (var row : COMPLETED) {
                    if (row.get("compileId").getAsInt() <= minimumCompileId || !row.get("position").getAsString().equals(pos.toShortString())
                            || !row.get("state").getAsString().equals(state) || !row.get("originalRenderModelReturned").getAsBoolean()) continue;
                    boolean matches = false;
                    for (var entry : row.getAsJsonArray("submissions")) {
                        var quad = entry.getAsJsonObject();
                        matches |= quad.has("sprite") && quad.get("sprite").getAsString().contains(material)
                                && quad.has("nativeEncodedBytesBase64") && quad.get("originalPushReturned").getAsBoolean();
                    }
                    if (matches) found = row;
                }
                if (found != null) rows.add(found.deepCopy());
            }
        }
        return rows;
    }
    public static int interfaceCaps(JsonArray meshes, double worldY) {
        int count = 0;
        for (var entry : meshes) for (var submission : entry.getAsJsonObject().getAsJsonArray("submissions")) {
            var quad = submission.getAsJsonObject();
            if (!quad.get("originalPushReturned").getAsBoolean() || !quad.has("decodedWorldPositions"))
                throw new IllegalStateException("Native door encoder positions unavailable");
            var points = quad.getAsJsonArray("decodedWorldPositions");
            if (points.size() != 4) throw new IllegalStateException("Unexpected native encoded door quad");
            boolean atInterface = true;
            for (var point : points) atInterface &= Math.abs(point.getAsJsonArray().get(1).getAsDouble() - worldY) < .001;
            if (atInterface) count++;
        }
        return count;
    }
    public static void filtered(List<design.inherent.skyweavecompat.client.GlassMesh.Face> before,
            design.inherent.skyweavecompat.client.CopycatDoorInterfaces.Snapshot pair,
            List<design.inherent.skyweavecompat.client.GlassMesh.Face> after) {
        var scope = CURRENT.get(); if (scope == null || scope.selection != selected) return;
        var calls = scope.row.has("interfaceFilterCalls") ? scope.row.getAsJsonArray("interfaceFilterCalls") : new JsonArray();
        if (calls.size() >= 32) { failure = "Door filter observation bound exceeded"; return; }
        var row = new JsonObject(); row.addProperty("before", before.size()); row.addProperty("after", after.size());
        row.addProperty("pairPresent", pair != null);
        if (pair != null) { row.addProperty("side", pair.side().getName()); row.addProperty("generation", pair.generation()); }
        calls.add(row); scope.row.add("interfaceFilterCalls", calls);
    }
}
