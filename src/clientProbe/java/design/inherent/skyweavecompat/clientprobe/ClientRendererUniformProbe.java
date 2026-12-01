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
    private static final JsonArray ERRORS = new JsonArray();
    private int frames;

    ClientRendererUniformProbe() { NeoForge.EVENT_BUS.addListener(this::frame); }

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

    private void frame(RenderFrameEvent.Post event) {
        if (++frames % 20 != 0) return;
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
            report.add("programs", programs); report.add("uploads", uploads); report.add("errors", ERRORS.deepCopy());
            report.addProperty("frames", frames); report.addProperty("worldPresent", Minecraft.getInstance().level != null);
            report.addProperty("renderer", GL11C.glGetString(GL11C.GL_RENDERER));
            report.addProperty("oitSupported", dev.djefrey.colorwheel.util.GlCompat.SUPPORTS_OIT);
            report.addProperty("readFramebuffer", GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING));
            report.addProperty("drawFramebuffer", GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING));
            report.addProperty("readStatus", GL30C.glCheckFramebufferStatus(GL30C.GL_READ_FRAMEBUFFER));
            report.addProperty("drawStatus", GL30C.glCheckFramebufferStatus(GL30C.GL_DRAW_FRAMEBUFFER));
            report.addProperty("scope", "Passive linked GL_BOOL names, values, and original Iris IntUniform uploads; frame-boundary bindings only, no framebuffer restoration or whole renderer acceptance");
            Files.writeString(FMLPaths.GAMEDIR.get().resolve("renderer-uniform-observation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(report));
        } catch (Throwable failure) { error(failure); }
    }

    private static void error(Throwable failure) { if (ERRORS.size() < 16) ERRORS.add(failure.toString()); }
}
