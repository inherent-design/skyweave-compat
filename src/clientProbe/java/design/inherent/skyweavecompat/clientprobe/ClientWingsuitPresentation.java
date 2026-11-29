/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.file.*;
import net.minecraft.client.*;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Matrix4f;

/** Passive native body-layer/geometry witnesses; fixture camera selection does not alter player pose. */
public final class ClientWingsuitPresentation {
    private static ClientWingsuitPresentation active;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final WingsuitPresentationLayers equipmentLayers;
    private final JsonArray draws = new JsonArray();
    private final JsonArray boundaries = new JsonArray();
    private final JsonArray yawSources = new JsonArray();
    private final JsonArray capeTurns = new JsonArray();
    private final JsonArray flightAngles = new JsonArray();
    private final JsonArray modelSpaces = new JsonArray();
    private final JsonArray flightLook = new JsonArray();
    private final JsonArray cosineCorrections = new JsonArray();
    private int cosineCalls, correctedCosines;
    private int frame, boundarySequence;
    private int yawSequence;
    private JsonObject current;
    private Matrix4f entry;
    private int parts, quads, vertices, totalDraws, wingDraws, stowedDraws, saved;
    private boolean selectedCamera, capturedStowed, capturedFlight;

    ClientWingsuitPresentation(Path root, JsonObject report) {
        this.root = root; this.report = report; active = this;
        equipmentLayers=Boolean.getBoolean("skyweave_compat.probe.wingsuitPresentationLayers")?new WingsuitPresentationLayers(root,report):null;
        if (net.neoforged.fml.ModList.get().isLoaded("subtle_effects")) {
            try {
                var config = Class.forName("einstein.subtle_effects.init.ModConfigs").getField("GENERAL").get(null);
                boolean enabled = config.getClass().getField("enableEasterEggs").getBoolean(config);
                report.addProperty("subtleEffectsEasterEggsEnabled", enabled);
                check(!enabled, "Development visual fixture must disable Subtle Effects Easter eggs");
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native development-effect guard unavailable", failure); }
        }
        report.add("wingsuitLayerDraws", draws);
        report.add("nativePoseBoundaries", boundaries);
        report.add("nativeYawSources", yawSources);
        report.add("nativeCapeTurns", capeTurns); report.add("nativeFlightAngles", flightAngles);
        report.add("nativeModelSpaces", modelSpaces);
        report.add("nativeFlightLook", flightLook);
        report.add("productionCosineCorrections", cosineCorrections);
        report.addProperty("productionCosineCalls", 0); report.addProperty("productionCorrectedCosines", 0);
        report.addProperty("wingsuitPresentationScope", "Actual local third-person body layer, original cloth renders and membrane vertex submissions; one stable back-camera/native skin/default shader-off view. Original Entity.turn requests downward flight before Jump; actual pitch is independently checked. No tracked actor, cape, alternate skin, shader, camera-transition or full pose-fitting acceptance.");
        if(equipmentLayers!=null)report.addProperty("wingsuitPresentationScope","Actual local native body/armor/backpack/cape geometry with declared native profile model, generated checker cape input and original resource reload/new layer owner. Original seven-case flight input/mechanics retained. No tracked player, shader, camera-transition or universal pose-fitting acceptance.");
    }

    /** Input/state telemetry only; stale or unused state is not itself a rendering failure. */
    public static void yawSource(String stage, AbstractClientPlayer actor, Object state, float partialTick, Float deliveredYaw) {
        var self = active;
        if (self == null || !self.mc.isSameThread() || actor != self.mc.player || self.mc.screen != null) return;
        try {
            var row = new JsonObject(); row.addProperty("stage", stage); row.addProperty("sequence", ++self.yawSequence);
            row.addProperty("frame", self.frame); row.addProperty("actorTick", actor.tickCount);
            row.addProperty("actor", actor.getUUID().toString()); row.addProperty("flying", WingsuitState.flying(actor));
            var angles = new JsonObject();
            float[] raw = {actor.yHeadRotO, actor.yHeadRot, actor.yBodyRotO, actor.yBodyRot, actor.yRotO, actor.getYRot(), actor.xRotO, actor.getXRot(), partialTick};
            String[] names = {"headYawOld", "headYaw", "bodyYawOld", "bodyYaw", "yawOld", "yaw", "pitchOld", "pitch", deliveredYaw == null ? "partialTick" : "derivedAgeOffset"};
            boolean finite = true;
            for (int i = 0; i < raw.length; i++) finite &= observedNumber(angles, names[i], raw[i]);
            row.add("entityAngles", angles);
            var velocity = actor.getDeltaMovement(); var motion = new JsonObject();
            observedNumber(motion, "x", velocity.x); observedNumber(motion, "y", velocity.y); observedNumber(motion, "z", velocity.z);
            row.add("observedVelocity", motion);
            if (state != null) {
                row.addProperty("state", System.identityHashCode(state)); var values = new JsonObject();
                for (String name : new String[] {"ageInTicks", "bodyRot", "yRot", "xRot"})
                    finite &= observedNumber(values, name, state.getClass().getField(name).getFloat(state));
                row.add("renderState", values);
            }
            if (deliveredYaw != null) finite &= observedNumber(row, "deliveredHeadYaw", deliveredYaw);
            row.addProperty("finiteYawInputs", finite);
            if (!finite && !self.report.has("firstInvalidYawSource")) self.report.add("firstInvalidYawSource", row.deepCopy());
            if (self.yawSources.size() < 512 && (self.yawSequence <= 16 || actor.tickCount % 10 == 0 || !finite)) self.yawSources.add(row);
        } catch (ReflectiveOperationException failure) { self.failed(new IllegalStateException("Native yaw-state observer contract differs", failure)); }
    }

    private static boolean observedNumber(JsonObject row, String field, double value) {
        if (Double.isFinite(value)) { row.addProperty(field, value); return true; }
        row.addProperty(field, Double.toString(value)); return false;
    }

    public static void capeTurn(java.util.UUID actor, float angle, String stage) {
        var self = active;
        if (self == null || !self.mc.isSameThread() || self.mc.player == null || !self.mc.player.getUUID().equals(actor) || self.mc.screen != null) return;
        var row = new JsonObject(); row.addProperty("stage", stage); row.addProperty("frame", self.frame);
        row.addProperty("actorTick", self.mc.player.tickCount); row.addProperty("actor", actor.toString());
        observedNumber(row, "bodyYaw", self.mc.player.yBodyRot); observedNumber(row, "bodyYawOld", self.mc.player.yBodyRotO);
        observedNumber(row, "headYaw", self.mc.player.yHeadRot); boolean finite = observedNumber(row, "angle", angle);
        if (!finite && !self.report.has("firstInvalidCapeTurn")) {
            var callers = new JsonArray();
            StackWalker.getInstance().walk(frames -> frames.limit(14).toList()).forEach(frame -> callers.add(frame.getClassName() + "." + frame.getMethodName()));
            row.add("callers", callers); self.report.add("firstInvalidCapeTurn", row.deepCopy());
        }
        if (self.capeTurns.size() < 256 && (!finite || angle != 0 || self.mc.player.tickCount % 10 == 0)) self.capeTurns.add(row);
    }

    public static void flightAngle(AbstractClientPlayer actor, double input, double output) {
        var self = active;
        if (self == null || !self.mc.isSameThread() || actor != self.mc.player || self.mc.screen != null) return;
        var row = new JsonObject(); row.addProperty("frame", self.frame); row.addProperty("actorTick", actor.tickCount);
        row.addProperty("wingFlying", WingsuitState.flying(actor)); row.addProperty("fallFlying", actor.isFallFlying());
        row.addProperty("suitEquipped", !WingsuitState.equipped(actor).isEmpty());
        row.addProperty("suitDamage", WingsuitState.equipped(actor).getDamageValue());
        observedNumber(row, "acosInput", input); boolean finite = observedNumber(row, "acosOutput", output);
        if (!finite && !self.report.has("firstInvalidFlightAngle")) self.report.add("firstInvalidFlightAngle", row.deepCopy());
        if (self.flightAngles.size() < 256 && (!finite || actor.tickCount % 10 == 0)) self.flightAngles.add(row);
    }

    /** Owned helper telemetry in this single-local-player fixture, independent of wrapper order. */
    public static void cosineCorrection(double input, double output) {
        var self = active;
        if (self == null || !self.mc.isSameThread() || self.mc.player == null || self.mc.screen != null) return;
        self.report.addProperty("productionCosineCalls", ++self.cosineCalls);
        if (Double.doubleToRawLongBits(input) == Double.doubleToRawLongBits(output)) return;
        self.report.addProperty("productionCorrectedCosines", ++self.correctedCosines);
        if (self.cosineCorrections.size() >= 128) return;
        var row = new JsonObject(); row.addProperty("frame", self.frame); row.addProperty("actorTick", self.mc.player.tickCount);
        observedNumber(row, "input", input); observedNumber(row, "output", output); self.cosineCorrections.add(row);
    }

    public static void modelSpace(String stage, Object entity, Object matrixStack, String source) {
        var self = active;
        if (self == null || !self.mc.isSameThread() || entity != self.mc.player || self.mc.screen != null || !(matrixStack instanceof PoseStack pose)) return;
        var row = new JsonObject(); row.addProperty("stage", stage); row.addProperty("source", source);
        row.addProperty("frame", self.frame); row.addProperty("actorTick", self.mc.player.tickCount);
        var values = new JsonArray(); boolean finite = true;
        for (float value : pose.last().pose().get(new float[16])) {
            if (Float.isFinite(value)) values.add(value); else { values.add(Float.toString(value)); finite = false; }
        }
        row.add("pose", values); row.addProperty("finite", finite);
        observedNumber(row, "bodyYaw", self.mc.player.yBodyRot); observedNumber(row, "bodyYawOld", self.mc.player.yBodyRotO);
        if (!finite && !self.report.has("firstInvalidModelSpace")) self.report.add("firstInvalidModelSpace", row.deepCopy());
        if (self.modelSpaces.size() < 256 && (!finite || self.mc.player.tickCount % 10 == 0)) self.modelSpaces.add(row);
    }

    /** Observe the same actor/model before and after original native owners; never restore poses. */
    public static void poseBoundary(String stage, AbstractClientPlayer actor, net.minecraft.client.model.PlayerModel<?> model) {
        var self = active;
        if (self == null || !self.mc.isSameThread() || actor != self.mc.player || self.mc.screen != null) return;
        var row = new JsonObject();
        row.addProperty("stage", stage); row.addProperty("sequence", ++self.boundarySequence);
        row.addProperty("frame", self.frame); row.addProperty("actorTick", actor.tickCount);
        row.addProperty("actor", actor.getUUID().toString()); row.addProperty("model", System.identityHashCode(model));
        row.addProperty("flying", WingsuitState.flying(actor));
        var parts = new JsonArray(); boolean finite = true;
        var values = new ModelPart[] {model.head, model.body, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg};
        var names = new String[] {"head", "body", "leftArm", "rightArm", "leftLeg", "rightLeg"};
        for (int i = 0; i < values.length; i++) {
            var part = values[i]; var pose = new JsonObject(); pose.addProperty("name", names[i]);
            float[] numbers = {part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale};
            var fields = new String[] {"x", "y", "z", "xRot", "yRot", "zRot", "xScale", "yScale", "zScale"};
            for (int n = 0; n < numbers.length; n++) {
                if (Float.isFinite(numbers[n])) pose.addProperty(fields[n], numbers[n]);
                else { finite = false; pose.addProperty(fields[n], Float.toString(numbers[n])); }
            }
            parts.add(pose);
        }
        row.add("parts", parts); row.addProperty("finite", finite);
        if (!finite && !self.report.has("firstInvalidPoseBoundary")) {
            self.report.add("firstInvalidPoseBoundary", row.deepCopy());
            self.failed(new AssertionError("Nonfinite native pose at " + stage));
        }
        if (self.boundaries.size() < 512 && (self.boundarySequence <= 16 || actor.tickCount % 10 == 0 || !finite)) self.boundaries.add(row);
    }

    void tick() {
        check(!report.has("wingsuitPresentationError"), "Native body-layer observer failed: " + report.get("wingsuitPresentationError"));
        if (!selectedCamera) { mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); selectedCamera = true; }
        if(equipmentLayers!=null)equipmentLayers.tick();
        if (mc.player.isFallFlying() && mc.player.getFallFlyingTicks() >= 3)
            check(Float.isFinite(mc.player.getXRot()) && Math.abs(mc.player.getXRot() - 90) < .001,
                    "Native client look did not retain the requested downward flight pitch: " + mc.player.getXRot());
    }

    void prepareFlightLook(String mode) {
        check(flightLook.size() < 8, "Flight look request bound exceeded");
        check(Float.isFinite(mc.player.getXRot()), "Refusing look input from an invalid client pitch");
        var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("actorTick", mc.player.tickCount);
        row.addProperty("operation", "original client Entity.turn before original Jump callback");
        observedNumber(row, "pitchBefore", mc.player.getXRot());
        // Better Third Person brackets this original consumer with its own camera
        // rotation. Request the native downward limit rather than deriving a delta
        // from an entity angle that its pre-turn hook can replace.
        mc.player.turn(0, 180. / .15);
        row.addProperty("nativeTurnPitchInput", 180. / .15);
        observedNumber(row, "pitchAfter", mc.player.getXRot()); row.addProperty("requestedPitch", 90);
        flightLook.add(row);
    }

    public static void begin(AbstractClientPlayer player, PoseStack pose) {
        var self = active;
        if (self == null || player != self.mc.player || self.mc.screen != null) return;
        try {
            check(self.mc.isSameThread() && self.current == null, "Overlapping body-layer observation");
            self.parts = self.quads = self.vertices = 0;
            self.entry = new Matrix4f(pose.last().pose());
            self.current = new JsonObject();
            self.current.addProperty("actor", player.getUUID().toString());
            self.current.addProperty("actorTick", player.tickCount);
            self.current.addProperty("skin", player.getSkin().model().name());
            self.current.addProperty("camera", self.mc.options.getCameraType().name());
            self.current.addProperty("flying", WingsuitState.flying(player));
            self.current.addProperty("equipped", !WingsuitState.equipped(player).isEmpty());
            self.current.addProperty("visible", !player.isInvisible());
            self.current.addProperty("suitDamage", WingsuitState.equipped(player).getDamageValue());
            self.current.addProperty("headItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem()).toString());
            self.current.addProperty("skinTexture", player.getSkin().texture().toString());
            self.current.add("limbs", new JsonArray());
        } catch (Throwable failure) { self.failed(failure); }
    }

    public static net.minecraft.resources.ResourceLocation cape(java.util.UUID actor){var result=active!=null && active.equipmentLayers!=null?active.equipmentLayers.cape(actor):null;return result==null?ClientWingsuitTrackingViewer.cape(actor):result;}
    public static void equipmentLayer(String kind,net.minecraft.world.entity.LivingEntity actor,PoseStack pose){if(active!=null && active.equipmentLayers!=null)active.equipmentLayers.draw(kind,actor,pose);ClientWingsuitTrackingViewer.layer(kind,actor,pose);}
    public static void layerOwner(Object owner,AbstractClientPlayer actor,PoseStack pose){if(active!=null && active.equipmentLayers!=null)active.equipmentLayers.owner(owner,actor);ClientWingsuitTrackingViewer.begin(owner,actor,pose);}
    boolean finishReady(){return equipmentLayers==null || equipmentLayers.finishReady();}

    public static void part(ModelPart limb, boolean slim, boolean arm) {
        ClientWingsuitTrackingViewer.part(limb);
        var self = active; if (self == null || self.current == null) return;
        self.parts++;
        var row = new JsonObject(); row.addProperty("arm", arm); row.addProperty("slim", slim);
        self.number(row, "x", limb.x); self.number(row, "y", limb.y); self.number(row, "z", limb.z);
        self.number(row, "xRot", limb.xRot); self.number(row, "yRot", limb.yRot); self.number(row, "zRot", limb.zRot);
        self.current.getAsJsonArray("limbs").add(row);
    }

    public static void quad() { ClientWingsuitTrackingViewer.quad();if (active != null && active.current != null) active.quads++; }
    public static void vertex() { ClientWingsuitTrackingViewer.vertex();if (active != null && active.current != null) active.vertices++; }

    public static void end(AbstractClientPlayer player, PoseStack pose) {
        ClientWingsuitTrackingViewer.end(player,pose);
        var self = active; if (self == null || self.current == null || player != self.mc.player) return;
        try {
            boolean cloth = self.current.get("equipped").getAsBoolean() && self.current.get("visible").getAsBoolean();
            boolean flying = self.current.get("flying").getAsBoolean();
            check(self.parts == (cloth ? 5 : 0), "Original cloth part draws differ");
            check(self.quads == (cloth && flying ? 3 : 0) && self.vertices == self.quads * 4, "Native membrane geometry differs from actual flight");
            check(self.entry.equals(pose.last().pose()), "Native body layer did not restore its matrix");
            self.current.addProperty("parts", self.parts); self.current.addProperty("quads", self.quads); self.current.addProperty("vertices", self.vertices);
            self.totalDraws++;
            if (cloth) { if (flying) self.wingDraws++; else self.stowedDraws++; }
            if(cloth && self.equipmentLayers!=null)self.equipmentLayers.wing(player);
            if (self.draws.size() < 256 && (self.totalDraws <= 10 || player.tickCount % 10 == 0)) self.draws.add(self.current);
        } catch (Throwable failure) { self.failed(failure); }
        finally { self.current = null; }
    }

    void afterFrame() {
        frame++;
        if (mc.player == null || mc.screen != null || !selectedCamera) return;
        String name = null;
        if (!capturedStowed && stowedDraws >= 3 && !WingsuitState.equipped(mc.player).isEmpty() && !WingsuitState.flying(mc.player)) { capturedStowed = true; name = "wingsuit-stowed.png"; }
        else if (!capturedFlight && wingDraws >= 3 && WingsuitState.flying(mc.player) && mc.player.getFallFlyingTicks() >= 8 && mc.player.hurtTime == 0 && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) { capturedFlight = true; name = "wingsuit-flight.png"; }
        if (name == null) return;
        final String file = name;
        Screenshot.grab(root.toFile(), file, mc.getMainRenderTarget(), message -> mc.execute(() -> {
            if (Files.isRegularFile(root.resolve("screenshots").resolve(file))) saved++;
            else failed(new AssertionError("Native body-layer capture missing: " + file));
        }));
    }

    void complete() {
        check(!report.has("wingsuitPresentationError"), "Native body-layer observer failed");
        check(!report.has("firstInvalidFlightAngle"), "Native flight rotation returned a nonfinite angle");
        var marker = report.getAsJsonObject("marker");
        if (marker.has("expectFlightRotation") && marker.get("expectFlightRotation").getAsBoolean())
            check(correctedCosines > 0, "No actual native flight cosine correction was exercised");
        check(totalDraws > 20 && wingDraws > 3 && stowedDraws > 3 && saved == 2, "Incomplete native body-layer/capture proof");
        if(equipmentLayers!=null)equipmentLayers.complete();
        report.addProperty("wingsuitLayerTotalDraws", totalDraws); report.addProperty("wingsuitLayerFlyingDraws", wingDraws);
        report.addProperty("wingsuitLayerStowedDraws", stowedDraws); report.addProperty("wingsuitLayerSavedCaptures", saved); active = null;
    }

    private void number(JsonObject row, String name, float value) {
        if (Float.isFinite(value)) row.addProperty(name, value);
        else { row.addProperty(name, Float.toString(value)); failed(new AssertionError("Nonfinite native parent limb " + name)); }
    }
    private void failed(Throwable failure) { if (!report.has("wingsuitPresentationError")) report.addProperty("wingsuitPresentationError", failure.toString()); }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
