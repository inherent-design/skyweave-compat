package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.shaders.Uniform;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryStack;

/** Bounded passive GL observations, separate from renderer acceptance. */
public final class ClientRendererUniformProbe {
    private static final Map<String, JsonObject> PROGRAMS = new LinkedHashMap<>();
    private static final Map<Integer, String> CURRENT = new LinkedHashMap<>();
    private static final Map<String, JsonObject> UPLOADS = new LinkedHashMap<>();
    private static final Map<String, JsonObject> APPLIED_ENVIRONMENT = new LinkedHashMap<>();
    private static final JsonArray ERRORS = new JsonArray();
    private static final JsonArray HANDS = new JsonArray();
    private static final JsonArray RAW_UPLOADS = new JsonArray();
    private static long rawUploadCalls;
    private static ClientRendererUniformProbe active;
    private int frames;
    private int handStart = -1;
    private String handSite;
    private long handCalls;
    private int handAttempts;

    ClientRendererUniformProbe() { active = this; NeoForge.EVENT_BUS.addListener(this::frame); }

    public static void locations(int program, String name, String owner, Map<String, Uniform> vanilla) {
        try {
            String key = CURRENT.computeIfAbsent(program, ignored -> program + ":" + PROGRAMS.size());
            if (PROGRAMS.size() >= 512 && !PROGRAMS.containsKey(key)) throw new IllegalStateException("Program observation bound reached");
            var row = new JsonObject(); row.addProperty("program", program); row.addProperty("name", name); row.addProperty("owner", owner);
            row.addProperty("locationUpdates", PROGRAMS.containsKey(key) ? PROGRAMS.get(key).get("locationUpdates").getAsInt() + 1 : 1);
            var uniforms = new JsonArray();
            int count = GL20C.glGetProgrami(program, GL20C.GL_ACTIVE_UNIFORMS);
            int maximum = GL20C.glGetProgrami(program, GL20C.GL_ACTIVE_UNIFORM_MAX_LENGTH);
            if (count > 4096 || maximum > 4096) throw new IllegalStateException("Uniform observation bound reached");
            try (var stack = MemoryStack.stackPush()) {
                var size = stack.mallocInt(1); var type = stack.mallocInt(1);
                for (int index = 0; index < count; index++) {
                    String uniform = GL20C.glGetActiveUniform(program, index, maximum, size, type);
                    if (type.get(0) != GL20C.GL_BOOL) continue;
                    var value = new JsonObject(); value.addProperty("name", uniform); value.addProperty("size", size.get(0));
                    int location = GL20C.glGetUniformLocation(program, uniform);
                    value.addProperty("location", location);
                    if (location >= 0) value.addProperty("linkedValue", GL20C.glGetUniformi(program, location));
                    String base = size.get(0) > 1 && uniform.endsWith("[0]") ? uniform.substring(0, uniform.length() - 3) : uniform;
                    value.addProperty("vanillaMirrorPresent", vanilla.containsKey(base)); uniforms.add(value);
                }
            }
            row.add("booleans", uniforms); PROGRAMS.put(key, row);
        } catch (Throwable failure) { error(failure); }
    }

    public static void upload(int location, int expected, String owner) {
        try {
            int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
            rawUploadCalls++;
            if (RAW_UPLOADS.size() < 16) {
                var raw = new JsonObject(); raw.addProperty("program", program); raw.addProperty("location", location);
                raw.addProperty("written", expected); raw.addProperty("owner", owner); raw.addProperty("knownProgram", CURRENT.containsKey(program)); RAW_UPLOADS.add(raw);
            }
            if (CURRENT.containsKey(program)) {
                var row = PROGRAMS.get(CURRENT.get(program));
                for (var element : row.getAsJsonArray("booleans")) {
                    var uniform = element.getAsJsonObject();
                    if (uniform.get("location").getAsInt() != location) continue;
                    String key = CURRENT.get(program) + ":" + location + ":" + owner;
                    if (UPLOADS.size() >= 2048 && !UPLOADS.containsKey(key)) throw new IllegalStateException("Upload observation bound reached");
                    var upload = new JsonObject(); upload.addProperty("program", program); upload.addProperty("shader", row.get("name").getAsString());
                    upload.addProperty("uniform", uniform.get("name").getAsString()); upload.addProperty("owner", owner);
                    upload.addProperty("location", location); upload.addProperty("written", expected);
                    upload.addProperty("readback", GL20C.glGetUniformi(program, location));
                    upload.addProperty("calls", UPLOADS.containsKey(key) ? UPLOADS.get(key).get("calls").getAsLong() + 1 : 1);
                    UPLOADS.put(key, upload);
                }
            }
        } catch (Throwable failure) { error(failure); }
    }

    public static void closed(int program) {
        String key = CURRENT.remove(program);
        if (key != null && PROGRAMS.containsKey(key)) PROGRAMS.get(key).addProperty("closed", true);
    }

    /** Read only after the original ExtendedShader has bound its program and updated uniforms. */
    public static void appliedEnvironment() {
        try {
            int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
            String key = CURRENT.get(program);
            if (key == null) return;
            var source = PROGRAMS.get(key); var values = new JsonObject();
            for (var element : source.getAsJsonArray("booleans")) {
                var uniform = element.getAsJsonObject();
                String name = uniform.get("name").getAsString();
                if (!name.equals("skyweaveWorld") && !name.equals("skyweaveVoidVisuals") && !name.equals("skyweaveOpenSky")) continue;
                int location = uniform.get("location").getAsInt();
                if (location >= 0) values.addProperty(name, GL20C.glGetUniformi(program, location));
            }
            if (values.isEmpty()) return;
            if (APPLIED_ENVIRONMENT.size() >= 512 && !APPLIED_ENVIRONMENT.containsKey(key)) throw new IllegalStateException("Applied environment observation bound reached");
            var row = new JsonObject(); row.addProperty("program", program); row.addProperty("shader", source.get("name").getAsString());
            row.addProperty("frame", active == null ? 0 : active.frames);
            row.addProperty("calls", APPLIED_ENVIRONMENT.containsKey(key) ? APPLIED_ENVIRONMENT.get(key).get("calls").getAsLong() + 1 : 1);
            row.add("values", values); APPLIED_ENVIRONMENT.put(key, row);
        } catch (Throwable failure) { error(failure); }
    }

    private void frame(RenderFrameEvent.Post event) {
        if (++frames % 20 != 0) return;
        flush();
    }

    /** Change only the disposable client's native main-hand preference and wait for real draws. */
    public static boolean hands(Minecraft client) {
        if (active == null) throw new IllegalStateException("Uniform observer is absent");
        active.handAttempts++;
        if (HANDS.size() == 4) return true;
        if (client.player.getMainHandItem().isEmpty()) return false;
        // Prime LEFT before the original RIGHT/LEFT/RIGHT sequence: Iris skips unchanged values.
        var arm = HANDS.size() % 2 == 0 ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT;
        if (active.handStart < 0) {
            client.options.mainHand().set(arm); active.handStart = active.frames;
        }
        if (active.frames - active.handStart < 10) return false;
        int expected = arm == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : 0;
        for (var entry : UPLOADS.entrySet()) {
            var upload = entry.getValue();
            if (!upload.get("uniform").getAsString().equals("isRightHanded") || upload.get("written").getAsInt() != expected) continue;
            if (active.handSite != null && !active.handSite.equals(entry.getKey())) continue;
            if (upload.get("calls").getAsLong() <= active.handCalls) continue;
            int program = upload.get("program").getAsInt(), location = upload.get("location").getAsInt();
            if (!GL20C.glIsProgram(program) || GL20C.glGetUniformi(program, location) != expected) continue;
            var phase = upload.deepCopy(); phase.addProperty("phase", HANDS.size()); phase.addProperty("nativeMainHand", client.options.mainHand().get().name());
            phase.addProperty("frame", active.frames); phase.addProperty("actualReadback", GL20C.glGetUniformi(program, location));
            phase.addProperty("heldItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(client.player.getMainHandItem().getItem()).toString());
            HANDS.add(phase); active.handSite = entry.getKey(); active.handCalls = upload.get("calls").getAsLong(); active.handStart = -1;
            flush(); return HANDS.size() == 4;
        }
        return false;
    }

    public static void flush() {
        try {
            var report = new JsonObject(); var programs = new JsonArray(); var uploads = new JsonArray();
            for (var entry : PROGRAMS.entrySet()) {
                var source = entry.getValue();
                var row = source.deepCopy(); int program = row.get("program").getAsInt();
                boolean alive = entry.getKey().equals(CURRENT.get(program)) && GL20C.glIsProgram(program); row.addProperty("alive", alive);
                if (alive) for (var element : row.getAsJsonArray("booleans")) {
                    var uniform = element.getAsJsonObject();
                    int location = uniform.get("location").getAsInt();
                    if (location >= 0) uniform.addProperty("frameValue", GL20C.glGetUniformi(program, location));
                }
                programs.add(row);
            }
            UPLOADS.values().forEach(uploads::add);
            report.add("programs", programs); report.add("uploads", uploads); report.add("errors", ERRORS.deepCopy()); report.add("handPhases", HANDS.deepCopy());
            var applied = new JsonArray(); APPLIED_ENVIRONMENT.values().forEach(applied::add); report.add("appliedEnvironment", applied);
            report.add("firstRawUploads", RAW_UPLOADS.deepCopy()); report.addProperty("rawUploadCalls", rawUploadCalls);
            report.addProperty("handAttempts", active == null ? 0 : active.handAttempts);
            var client = Minecraft.getInstance(); var state = new JsonObject();
            state.addProperty("mainHandOption", client.options.mainHand().get().name());
            state.addProperty("cameraType", client.options.getCameraType().name()); state.addProperty("hideGui", client.options.hideGui);
            if (client.player != null) {
                state.addProperty("spectator", client.player.isSpectator()); state.addProperty("mainArm", client.player.getMainArm().name());
                state.addProperty("heldItem", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(client.player.getMainHandItem().getItem()).toString());
                state.addProperty("heldCount", client.player.getMainHandItem().getCount());
            }
            report.add("nativeClientState", state);
            if (Boolean.getBoolean("skyweave_compat.probe.islandUniforms") && client.level != null) {
                var environment = new JsonObject();
                environment.addProperty("dimensionType", client.level.dimensionTypeRegistration().getRegisteredName());
                environment.addProperty("islandWorld", design.inherent.skyweavecompat.climate.IslandClimate.applies(client.level));
                environment.addProperty("openSky", design.inherent.skyweavecompat.client.IslandSkyExposure.openSky());
                environment.addProperty("environmentFeature", design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.ISLAND_SHADER_ENVIRONMENT));
                environment.addProperty("voidFeature", design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.ISLAND_VOID));
                environment.addProperty("voidFogPreference", design.inherent.skyweavecompat.client.RenderingPreferences.VOID_FOG.get());
                environment.addProperty("cameraPosition", client.gameRenderer.getMainCamera().getPosition().toString());
                environment.addProperty("gameTick", client.level.getGameTime()); report.add("environment", environment);
            }
            report.addProperty("frames", active == null ? 0 : active.frames); report.addProperty("worldPresent", Minecraft.getInstance().level != null);
            report.addProperty("renderer", GL11C.glGetString(GL11C.GL_RENDERER));
            report.addProperty("oitSupported", dev.djefrey.colorwheel.util.GlCompat.SUPPORTS_OIT);
            report.addProperty("readFramebuffer", GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING));
            report.addProperty("drawFramebuffer", GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING));
            report.addProperty("readStatus", GL30C.glCheckFramebufferStatus(GL30C.GL_READ_FRAMEBUFFER));
            report.addProperty("drawStatus", GL30C.glCheckFramebufferStatus(GL30C.GL_DRAW_FRAMEBUFFER));
            report.addProperty("scope", "Passive linked GL_BOOL names, values, and original Iris integer and cached-boolean uploads; frame-boundary bindings only, no framebuffer restoration or whole renderer acceptance");
            Files.writeString(FMLPaths.GAMEDIR.get().resolve("renderer-uniform-observation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report));
        } catch (Throwable failure) { error(failure); }
    }

    private static void error(Throwable failure) { if (ERRORS.size() < 16) ERRORS.add(failure.toString()); }
}
