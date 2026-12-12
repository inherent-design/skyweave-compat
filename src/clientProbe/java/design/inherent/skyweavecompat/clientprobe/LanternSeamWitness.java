/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;

/** Bounded original world-item draw observations; no model, pose, or solver changes. */
public final class LanternSeamWitness {
    private static final JsonArray ROWS = new JsonArray();
    private static final ThreadLocal<JsonObject> ACTIVE = new ThreadLocal<>();
    private static int remaining;
    private static String phase;
    private LanternSeamWitness() {}

    public static void arm(String label) { phase = label; remaining = 12; }
    public static JsonArray snapshot() { return ROWS.deepCopy(); }

    public static Object begin(ItemStack stack, ItemDisplayContext context, BakedModel model, PoseStack pose) {
        JsonObject previous = ACTIVE.get();
        boolean selected = remaining > 0 && context == ItemDisplayContext.NONE
                && (stack.is(Items.CHAIN) || stack.is(Items.LANTERN) || stack.is(Items.SOUL_LANTERN));
        JsonObject row = null;
        if (selected) {
            remaining--;
            row = new JsonObject(); row.addProperty("phase", phase);
            row.addProperty("item", stack.getItem().toString()); row.addProperty("model", model.getClass().getName());
            var matrix = new JsonArray(); for (float f : pose.last().pose().get(new float[16])) matrix.add(f);
            row.add("entryMatrix", matrix); row.add("sprites", new JsonObject()); row.addProperty("quads", 0);
            ROWS.add(row);
        }
        ACTIVE.set(row); return previous;
    }

    public static void end(Object previous, boolean returned) {
        var row = ACTIVE.get(); if (row != null) row.addProperty("originalReturned", returned);
        if (previous == null) ACTIVE.remove(); else ACTIVE.set((JsonObject) previous);
    }

    public static void encoded(PoseStack.Pose pose, Object quad) {
        var row = ACTIVE.get(); if (row == null || !(quad instanceof BakedQuad baked)) return;
        int count = row.get("quads").getAsInt();
        if (count >= 1024) throw new IllegalStateException("Lantern draw witness exceeded bounded quads");
        row.addProperty("quads", count + 1);
        String sprite = baked.getSprite().contents().name().toString();
        var sprites = row.getAsJsonObject("sprites");
        if (!sprites.has(sprite)) {
            var data = new JsonObject(); data.add("localBounds", bounds()); data.add("viewBounds", bounds());
            sprites.add(sprite, data);
        }
        var data = sprites.getAsJsonObject(sprite); int[] vertices = baked.getVertices(); int stride = vertices.length / 4;
        for (int i = 0; i < 4; i++) {
            var v = new Vector3f(Float.intBitsToFloat(vertices[i * stride]),
                    Float.intBitsToFloat(vertices[i * stride + 1]), Float.intBitsToFloat(vertices[i * stride + 2]));
            include(data.getAsJsonArray("localBounds"), v);
            pose.pose().transformPosition(v); include(data.getAsJsonArray("viewBounds"), v);
        }
    }

    private static JsonArray bounds() {
        var result = new JsonArray(); for (double v : new double[]{1e20, 1e20, 1e20, -1e20, -1e20, -1e20}) result.add(v);
        return result;
    }
    private static void include(JsonArray bounds, Vector3f point) {
        for (int i = 0; i < 3; i++) {
            double v = point.get(i);
            if (!Double.isFinite(v)) throw new IllegalStateException("Nonfinite native lantern draw vertex");
            bounds.set(i, new com.google.gson.JsonPrimitive(Math.min(bounds.get(i).getAsDouble(), v)));
            bounds.set(i + 3, new com.google.gson.JsonPrimitive(Math.max(bounds.get(i + 3).getAsDouble(), v)));
        }
    }
}
