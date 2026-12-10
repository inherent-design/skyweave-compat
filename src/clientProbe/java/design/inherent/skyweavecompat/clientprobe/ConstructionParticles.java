package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Read-only station barrier, based on #6's frozen native22 observer; pending queues are explicit too. */
final class ConstructionParticles {
    private static final Field ACTIVE = field(ParticleEngine.class, "particles"), PENDING = field(ParticleEngine.class, "particlesToAdd"),
            EMITTERS = field(ParticleEngine.class, "trackingEmitters"), X = field(Particle.class, "x"), Y = field(Particle.class, "y"), Z = field(Particle.class, "z");
    private ConstructionParticles() {}
    static JsonObject snapshot(Minecraft mc, BlockPos pos) throws Exception {
        var rows = new JsonArray(); int total = 0, near = 0, pendingNear = 0;
        var map = (java.util.Map<?, ?>) ACTIVE.get(mc.particleEngine);
        for (var queue : map.values()) for (var particle : (java.util.Collection<?>) queue) {
            if (++total > 5000) throw new IllegalStateException("Particle observation bound exceeded");
            if (near(particle, pos)) { near++; add(rows, particle, "active"); }
        }
        var pending = (java.util.Collection<?>) PENDING.get(mc.particleEngine);
        for (var particle : pending) {
            if (++total > 5000) throw new IllegalStateException("Pending particle observation bound exceeded");
            if (near(particle, pos)) { pendingNear++; add(rows, particle, "pending"); }
        }
        int veil = 0;
        if (net.neoforged.fml.ModList.get().isLoaded("veil")) {
            Object renderer = Class.forName("foundry.veil.api.client.render.VeilRenderSystem").getMethod("renderer").invoke(null);
            Object manager = renderer.getClass().getMethod("getParticleManager").invoke(renderer);
            veil = ((Number) manager.getClass().getMethod("getParticleCount").invoke(manager)).intValue();
            if (veil < 0) throw new IllegalStateException("Invalid Veil particle count");
        }
        var emitters = (java.util.Collection<?>) EMITTERS.get(mc.particleEngine); var emitterRows = new JsonArray();
        for (var emitter : emitters) add(emitterRows, emitter, "tracking_emitter");
        var result = new JsonObject(); result.add("trackingEmitterDetails", emitterRows); result.addProperty("globalVanillaObserved", total); result.addProperty("stationActive", near);
        result.addProperty("stationPending", pendingNear); result.addProperty("globalEmitters", ((java.util.Collection<?>) EMITTERS.get(mc.particleEngine)).size());
        result.addProperty("veilGlobal", veil); result.add("nearby", rows); return result;
    }
    static boolean settled(JsonObject state) {
        return java.util.List.of("stationActive", "stationPending", "globalEmitters", "veilGlobal").stream().allMatch(k -> state.get(k).getAsInt() == 0);
    }
    private static boolean near(Object particle, BlockPos pos) throws Exception {
        var point = point(particle);
        if (!Double.isFinite(point.x) || !Double.isFinite(point.y) || !Double.isFinite(point.z)) throw new IllegalStateException("Invalid particle position");
        return Vec3.atCenterOf(pos).distanceToSqr(point) <= 9;
    }
    private static Vec3 point(Object particle) throws IllegalAccessException { return new Vec3(X.getDouble(particle), Y.getDouble(particle), Z.getDouble(particle)); }
    private static void add(JsonArray rows, Object particle, String queue) throws Exception {
        if (rows.size() >= 256) throw new IllegalStateException("Station particle bound exceeded");
        var row = new JsonObject(); row.addProperty("queue", queue); row.addProperty("class", particle.getClass().getName());
        row.addProperty("position", point(particle).toString()); rows.add(row);
    }
    private static Field field(Class<?> owner, String name) {
        try { var field = owner.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException failure) { throw new IllegalStateException("Native particle field unavailable", failure); }
    }
}
