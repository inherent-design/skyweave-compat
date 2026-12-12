/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.handson_fishing.client.rod.Unhook;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Exact owned tackle's original hanging-render arguments and renderer basis. Never changes them. */
public final class FishingMotionTrace {
    private static volatile FishingMotionTrace active;
    private static final ThreadLocal<ArrayDeque<JsonObject>> CALLS = ThreadLocal.withInitial(ArrayDeque::new);
    private volatile int tackleId = -1;
    private int sequence;
    private JsonArray frames;
    private JsonArray swings;
    private Vec3 priorPosition;
    private int captureRequests;
    private final ArrayDeque<String> pendingCaptures = new ArrayDeque<>();

    FishingMotionTrace() {
        require(active == null, "Another fishing motion observer is active");
        require(Boolean.getBoolean("skyweave_compat.probe.fishingMotion"), "Explicit fishing motion observer admission required");
        active = this;
    }

    void journey(int id, JsonObject row) {
        require(CALLS.get().isEmpty(), "Unbalanced prior native fishing render scope");
        tackleId = -1; sequence = 0; priorPosition = null; captureRequests = 0; pendingCaptures.clear();
        frames = new JsonArray(); row.add("nativeRenderFrames", frames);
        swings = new JsonArray(); row.add("nativeSwingSteps", swings);
        // Publish the fully initialized journey to the render thread after the server's selection.
        tackleId = id;
    }

    void requireObserved(JsonObject journey) {
        require(frames != null && frames.size() >= 8, "Missing actual native hanging-fish draw observations");
        int rendered = 0, dangling = 0, reaching = 0;
        for (var value : frames) {
            var row = value.getAsJsonObject();
            require(row.get("completed").getAsBoolean(), "Original hanging-fish draw did not return normally");
            if (!row.get("returned").getAsBoolean()) continue;
            require(row.has("renderer") && row.get("rendererReturned").getAsBoolean(), "Native hanging display did not reach original entity renderer");
            rendered++;
            if (row.get("unhookProgress").getAsFloat() < 0) dangling++; else reaching++;
        }
        require(rendered >= 8 && dangling >= 3, "Missing actual pre-grab hanging render consumer");
        journey.addProperty("actualHungDraws", rendered); journey.addProperty("actualDanglingDraws", dangling);
        journey.addProperty("actualReachDraws", reaching);
        require(swings != null && swings.size() >= 3, "Missing actual native hanging pendulum steps");
    }

    public static Object begin(int id, Item fish, Vec3 entityPosition, PoseStack matrix, Vec3 anchor,
            Vector3f direction, float scale, Vec3 planeDirection, float nativeTime, float partial) {
        var s = active;
        if (s == null || id != s.tackleId) return null;
        require(s.frames.size() < 512, "Native fishing render trace exceeded 512 draws");
        var mc = Minecraft.getInstance();
        require(mc.level != null && mc.level.getEntity(id) instanceof TackleEntity, "Owned rendered tackle disappeared");
        var tackle = (TackleEntity) mc.level.getEntity(id);
        var row = new JsonObject(); row.addProperty("sequence", ++s.sequence); row.addProperty("tackleId", id);
        row.addProperty("gameTime", mc.level.getGameTime()); row.addProperty("tackleTick", tackle.tickCount);
        row.addProperty("nativeState", tackle.state().name()); row.addProperty("fishItem", BuiltInRegistries.ITEM.getKey(fish).toString());
        row.addProperty("unhookProgress", Unhook.progress(tackle, partial));
        row.addProperty("nativeTimeArgument", finite(nativeTime)); row.addProperty("partial", finite(partial));
        row.addProperty("scaleArgument", finite(scale)); row.addProperty("nativeFishWeight", finite(tackle.fishWeight()));
        row.add("entityPositionArgument", vector(entityPosition)); row.add("anchorArgument", vector(anchor));
        row.add("lineDirectionArgument", vector(new Vec3(direction.x, direction.y, direction.z)));
        row.add("planeDirectionArgument", vector(planeDirection)); row.add("entryMatrix", matrix(matrix));
        row.addProperty("completed", false); s.frames.add(row); CALLS.get().push(row); return row;
    }

    public static Object swingBefore(int id, Vec3 seed, Vec3 anchor, Object nativeState) {
        var s = active; if (s == null || id != s.tackleId) return null;
        require(s.swings.size() < 512, "Native fishing pendulum trace exceeded 512 steps");
        var row = new JsonObject(); row.addProperty("tackleId", id); row.add("seed", vector(seed)); row.add("anchor", vector(anchor));
        row.addProperty("stateExistedBefore", nativeState != null);
        if (nativeState == null) row.add("before", com.google.gson.JsonNull.INSTANCE); else row.add("before", state(nativeState));
        row.addProperty("completed", false); s.swings.add(row); return row;
    }

    public static void swingAfter(Object token, Object nativeState, Vec3 result) {
        if (!(token instanceof JsonObject row)) return;
        require(nativeState != null, "Original native pendulum returned without its retained state");
        row.add("after", state(nativeState)); row.add("returnedPosition", vector(result)); row.addProperty("completed", true);
    }

    private static JsonObject state(Object object) {
        require(object.getClass().getName().equals("com.pockyl.handson_fishing.client.rod.CatchSwing"), "Unreviewed pendulum state class");
        try {
            var at = object.getClass().getDeclaredField("at"); var speed = object.getClass().getDeclaredField("speed");
            var last = object.getClass().getDeclaredField("last"); at.setAccessible(true); speed.setAccessible(true); last.setAccessible(true);
            var row = new JsonObject(); row.add("at", vector((Vec3) at.get(object))); row.add("speed", vector((Vec3) speed.get(object)));
            row.addProperty("lastNanos", last.getLong(object)); return row;
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Native pendulum observation contract differs", error); }
    }

    public static void renderer(EntityRenderer<?> renderer, Entity entity, float yaw, float partial, PoseStack matrix) {
        var calls = CALLS.get(); if (calls.isEmpty()) return;
        var row = calls.peek(); require(!row.has("renderer"), "Unexpected repeated renderer in native hung draw");
        row.addProperty("renderer", renderer.getClass().getName()); row.addProperty("entityType", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
        row.addProperty("entityId", entity.getId()); row.addProperty("entityTick", entity.tickCount);
        row.addProperty("entityYaw", finite(entity.getYRot())); row.addProperty("entityPitch", finite(entity.getXRot()));
        row.addProperty("rendererYawArgument", finite(yaw)); row.addProperty("rendererPartialArgument", finite(partial));
        row.addProperty("entityWidth", finite(entity.getBbWidth())); row.addProperty("entityHeight", finite(entity.getBbHeight()));
        row.add("rendererEntryMatrix", matrix(matrix)); row.addProperty("rendererReturned", false);
    }

    public static void rendererReturned(PoseStack matrix) {
        var calls = CALLS.get(); if (calls.isEmpty()) return;
        calls.peek().addProperty("rendererReturned", true); calls.peek().add("rendererReturnMatrix", matrix(matrix));
    }

    public static void end(Object token, boolean completed, boolean returned, PoseStack matrix) {
        if (token == null) return;
        var calls = CALLS.get(); require(!calls.isEmpty() && calls.peek() == token, "Native fishing render scopes out of order");
        var row = calls.pop(); row.addProperty("completed", completed); row.addProperty("returned", returned);
        row.add("returnMatrix", matrix(matrix)); if (calls.isEmpty()) CALLS.remove();
        var s = active;
        if (s != null && completed && returned && row.get("unhookProgress").getAsFloat() < 0) {
            var a = row.getAsJsonArray("entityPositionArgument"); var position = new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
            if (s.priorPosition != null && position.distanceTo(s.priorPosition) > .25 && s.captureRequests < 3) {
                s.pendingCaptures.add("draw-" + row.get("sequence").getAsInt()); s.captureRequests++;
            }
            s.priorPosition = position;
        }
    }

    String pollCapture() { return pendingCaptures.poll(); }
    void close() { if (active == this) active = null; }
    private static JsonArray matrix(PoseStack stack) {
        var values = new float[16]; stack.last().pose().get(values); var row = new JsonArray();
        for (float value : values) row.add(finite(value)); return row;
    }
    private static JsonArray vector(Vec3 vector) { var row = new JsonArray(); row.add(finite(vector.x)); row.add(finite(vector.y)); row.add(finite(vector.z)); return row; }
    private static double finite(double value) { require(Double.isFinite(value), "Nonfinite native fishing render argument"); return value; }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
