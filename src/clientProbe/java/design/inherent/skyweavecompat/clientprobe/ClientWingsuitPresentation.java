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
    private final JsonArray draws = new JsonArray();
    private final JsonArray boundaries = new JsonArray();
    private int frame, boundarySequence;
    private JsonObject current;
    private Matrix4f entry;
    private int parts, quads, vertices, totalDraws, wingDraws, stowedDraws, saved;
    private boolean selectedCamera, capturedStowed, capturedFlight;

    ClientWingsuitPresentation(Path root, JsonObject report) {
        this.root = root; this.report = report; active = this;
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
        report.addProperty("wingsuitPresentationScope", "Actual local third-person body layer, original cloth renders and membrane vertex submissions; one native skin/default shader-off view. No tracked actor, cape, alternate skin, shader or full pose-fitting acceptance.");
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
        if (!capturedFlight && mc.player.isFallFlying() && mc.player.getFallFlyingTicks() >= 8 && mc.player.hurtTime == 0) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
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

    public static void part(ModelPart limb, boolean slim, boolean arm) {
        var self = active; if (self == null || self.current == null) return;
        self.parts++;
        var row = new JsonObject(); row.addProperty("arm", arm); row.addProperty("slim", slim);
        self.number(row, "x", limb.x); self.number(row, "y", limb.y); self.number(row, "z", limb.z);
        self.number(row, "xRot", limb.xRot); self.number(row, "yRot", limb.yRot); self.number(row, "zRot", limb.zRot);
        self.current.getAsJsonArray("limbs").add(row);
    }

    public static void quad() { if (active != null && active.current != null) active.quads++; }
    public static void vertex() { if (active != null && active.current != null) active.vertices++; }

    public static void end(AbstractClientPlayer player, PoseStack pose) {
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
            if (self.draws.size() < 256 && (self.totalDraws <= 10 || player.tickCount % 10 == 0)) self.draws.add(self.current);
        } catch (Throwable failure) { self.failed(failure); }
        finally { self.current = null; }
    }

    void afterFrame() {
        frame++;
        if (mc.player == null || mc.screen != null || !selectedCamera) return;
        String name = null;
        if (!capturedStowed && stowedDraws >= 3 && !WingsuitState.equipped(mc.player).isEmpty() && !WingsuitState.flying(mc.player)) { capturedStowed = true; name = "wingsuit-stowed.png"; }
        else if (!capturedFlight && wingDraws >= 3 && WingsuitState.flying(mc.player) && mc.player.getFallFlyingTicks() >= 8 && mc.player.hurtTime == 0 && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) { capturedFlight = true; name = "wingsuit-flight.png"; }
        if (name == null) return;
        final String file = name;
        Screenshot.grab(root.toFile(), file, mc.getMainRenderTarget(), message -> mc.execute(() -> {
            if (Files.isRegularFile(root.resolve("screenshots").resolve(file))) saved++;
            else failed(new AssertionError("Native body-layer capture missing: " + file));
        }));
    }

    void complete() {
        check(!report.has("wingsuitPresentationError"), "Native body-layer observer failed");
        check(totalDraws > 20 && wingDraws > 3 && stowedDraws > 3 && saved == 2, "Incomplete native body-layer/capture proof");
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
