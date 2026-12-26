package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.OptionalIntegrations;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.shader.program.ShaderProgram;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shadows.ShadowRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL13C.*;
import static org.lwjgl.opengl.GL20C.*;
import static org.lwjgl.opengl.GL30C.*;

/** Actual Veil wrapper calls and native GL targets; no shader replacement or simulated framebuffer. */
public final class ClientVeilFramebufferProbe {
    private static ClientVeilFramebufferProbe active;
    private final Map<String, JsonObject> contexts = new LinkedHashMap<>();
    private final boolean adapted;
    private Throwable failure;
    private int attempts;
    private String missingPrograms = "";
    private int shadowEntries;
    private int requestedShadowDistance = -1, effectiveShadowDistance = -1;

    ClientVeilFramebufferProbe() {
        try {
            var root = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize(); var marker = root.resolve("grassrise-world-fixture.json");
            check(root.getFileName().toString().startsWith("skyweave-grassrise-") && Files.isRegularFile(marker) && Files.size(marker) < 4096, "Owned framebuffer fixture required");
            var input = JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
            check(input.get("owner").getAsString().equals("portfolio8-grassrise-world") && input.get("veilFramebuffer").getAsBoolean(), "Explicit framebuffer fixture marker required");
        } catch (Exception error) { throw new IllegalStateException("Framebuffer fixture marker unavailable", error); }
        String mode = System.getProperty("skyweave_compat.probe.framebufferMode", "");
        check(mode.equals("on") || mode.equals("off") || mode.equals("native"), "Explicit framebuffer control required");
        adapted = mode.equals("on");
        check(!mode.equals("native") || net.neoforged.fml.ModList.get().getModContainerById("veil").orElseThrow().getModInfo().getVersion().toString().matches("4[.]6[.][01]"), "Exact native framebuffer owner required");
        active = this;
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) observe(ShadowRenderer.ACTIVE ? "shadow" : "world");
        });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post event) -> observe("frame"));
    }

    static boolean ready() {
        if (active == null) throw new AssertionError("Framebuffer observer absent");
        if (active.failure != null) throw new AssertionError("Native framebuffer control failed", active.failure);
        String prefix = key();
        boolean shadowRequired = Boolean.getBoolean("skyweave_compat.probe.framebufferShadow")
                && Iris.getPipelineManager().getPipeline().orElse(null) instanceof IrisRenderingPipeline;
        return active.contexts.containsKey(prefix + "/world") && active.contexts.containsKey(prefix + "/frame")
                && (!shadowRequired || active.contexts.containsKey(prefix + "/shadow"));
    }

    public static void shadowEntry() {
        if (active == null) return;
        active.shadowEntries++;
        active.requestedShadowDistance = net.irisshaders.iris.gui.option.IrisVideoSettings.shadowDistance;
        active.effectiveShadowDistance = net.irisshaders.iris.gui.option.IrisVideoSettings.getOverriddenShadowDistance(active.requestedShadowDistance);
    }

    public static void shadowViewport() {
        if (active == null) return;
        if (!ShadowRenderer.ACTIVE) { active.failure = new AssertionError("Original shadow callback is not active"); flush(); return; }
        active.observe("shadow");
    }

    private static String key() {
        var pipeline = Iris.getPipelineManager().getPipeline().orElse(null);
        return Iris.getCurrentPackName() + ":" + System.identityHashCode(pipeline);
    }

    private void observe(String phase) {
        var client = Minecraft.getInstance();
        if (failure != null || client.level == null || client.player == null || client.screen != null || client.getOverlay() != null) return;
        attempts++;
        if (Iris.getPipelineManager().getPipeline().isEmpty()) return;
        String key = key() + "/" + phase;
        if (contexts.containsKey(key)) return;
        if (contexts.size() >= 24) { failure = new AssertionError("Framebuffer context bound exceeded"); flush(); return; }
        var first = VeilRenderSystem.renderer().getShaderManager().getShader(ResourceLocation.parse("veil:blit_screen"));
        var second = VeilRenderSystem.renderer().getShaderManager().getShader(ResourceLocation.parse("veil:blit_depth"));
        if (first == null || second == null) {
            String missing = "blit_screen=" + (first == null) + ",blit_depth=" + (second == null);
            if (!missing.equals(missingPrograms)) { missingPrograms = missing; flush(); }
            return;
        }
        missingPrograms = "";
        var row = new JsonObject(); contexts.put(key, row);
        try {
            check(OptionalIntegrations.enabled(Feature.FRAMEBUFFER) == adapted, "Actual feature selection differs");
            RenderSystem.assertOnRenderThread();
            row.addProperty("phase", phase); row.addProperty("shaderPack", Iris.getCurrentPackName());
            row.addProperty("pipeline", Iris.getPipelineManager().getPipeline().orElseThrow().getClass().getName());
            row.addProperty("pipelineIdentity", System.identityHashCode(Iris.getPipelineManager().getPipeline().orElseThrow()));
            row.addProperty("shadow", ShadowRenderer.ACTIVE); row.addProperty("adapted", adapted);
            exercise(first, second, row);
            row.addProperty("passed", true);
        } catch (Throwable error) {
            failure = error; row.addProperty("passed", false); row.addProperty("error", error.toString()); error.printStackTrace();
        }
        flush();
    }

    private void exercise(ShaderProgram first, ShaderProgram second, JsonObject row) {
        var pipeline = Iris.getPipelineManager().getPipeline().orElse(null);
        boolean world = pipeline instanceof IrisRenderingPipeline iris && iris.shouldOverrideShaders() && !ShadowRenderer.ACTIVE;
        row.addProperty("worldOverride", world);
        int entryError = glGetError(); row.addProperty("entryGlError", entryError);
        check(entryError == GL_NO_ERROR, "Preexisting GL error before framebuffer state capture: " + entryError);
        var state = new State(); Target a = null, b = null, c = null;
        ShaderInstance one = null, two = null;
        try {
            int captureError = glGetError(); row.addProperty("stateCaptureGlError", captureError);
            check(captureError == GL_NO_ERROR, "GL error from framebuffer state capture: " + captureError);
            a = new Target(); b = new Target(); c = new Target();
            check(a.framebuffer != b.framebuffer && a.framebuffer != c.framebuffer, "Distinct owned targets required");
            int[] ab = {a.framebuffer, b.framebuffer}, ca = {c.framebuffer, a.framebuffer};
            bind(ab); complete(); bind(ca); complete();
            int[] expectedApply = ab;
            if (world) { bind(ab); ((IrisRenderingPipeline)pipeline).bindDefault(); expectedApply = pair(); complete(); }
            row.add("nativeIrisDefault", pairJson(expectedApply));
            one = first.toShaderInstance(); two = second.toShaderInstance();
            row.addProperty("firstShader", first.getName().toString()); row.addProperty("secondShader", second.getName().toString());
            row.addProperty("wrapperClass", one.getClass().getName());
            check(one.getClass().getName().equals("foundry.veil.impl.client.render.shader.program.ShaderProgramImpl$Wrapper"), "Actual native wrapper required");
            var calls = new JsonArray(); row.add("calls", calls);
            bind(ab); one.clear(); sample(calls, "clear-before-apply", ab);
            one.apply(); sample(calls, "apply", world ? expectedApply : ab);
            bind(ca); one.apply(); sample(calls, "repeated-apply", world ? expectedApply : ab);
            one.clear(); sample(calls, "clear-restores-first", ab);
            bind(ca); one.clear(); sample(calls, "clear-after-retirement", ca);
            one.apply(); sample(calls, "fresh-apply", world ? expectedApply : ca);
            one.clear(); sample(calls, "fresh-clear", ca);
            bind(ab); one.apply(); bind(ca); two.apply();
            sample(calls, "nested-apply", world ? expectedApply : ca);
            two.clear(); sample(calls, "nested-inner-clear", ca);
            one.clear(); sample(calls, "nested-outer-clear", ab);
            int differences = 0;
            for (var entry : calls) if (!entry.getAsJsonObject().get("matches").getAsBoolean()) differences++;
            row.addProperty("differences", differences);
            row.addProperty("restorationMatches", differences == 0);
            check(!(adapted || System.getProperty("skyweave_compat.probe.framebufferMode", "").equals("native")) || differences == 0, "Adapted native wrapper leaked framebuffer bindings: " + calls);
            check(glGetError() == GL_NO_ERROR, "GL error after native wrapper calls");
        } finally {
            try { if (two != null) two.clear(); if (one != null) one.clear(); }
            finally {
                if (c != null) c.close(); if (b != null) b.close(); if (a != null) a.close();
                state.restore();
            }
        }
        row.add("parentRestored", pairJson(pair()));
        check(pair()[0] == state.read && pair()[1] == state.draw, "Probe failed to restore its parent targets");
    }

    private static void sample(JsonArray calls, String name, int[] expected) {
        int[] actual = pair(); complete(); var row = new JsonObject(); row.addProperty("call", name);
        int program = glGetInteger(GL_CURRENT_PROGRAM); row.addProperty("program", program);
        if (name.endsWith("apply") && !name.startsWith("clear-")) check(program > 0 && glIsProgram(program) && glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE, "Native Veil apply did not bind a linked program");
        row.add("expected", pairJson(expected)); row.add("actual", pairJson(actual));
        row.addProperty("matches", actual[0] == expected[0] && actual[1] == expected[1]); calls.add(row);
    }
    private static int[] pair() { return new int[]{glGetInteger(GL_READ_FRAMEBUFFER_BINDING), glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)}; }
    private static JsonArray pairJson(int[] pair) { var result = new JsonArray(); result.add(pair[0]); result.add(pair[1]); return result; }
    private static void bind(int[] pair) { GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, pair[0]); GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, pair[1]); }
    private static void complete() {
        check(glCheckFramebufferStatus(GL_READ_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE, "Incomplete native read target");
        check(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE, "Incomplete native draw target");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }

    static void flush() {
        if (active == null) return;
        try {
            var result = new JsonObject(); var rows = new JsonArray(); active.contexts.values().forEach(rows::add);
            result.add("contexts", rows); result.addProperty("adapted", active.adapted); result.addProperty("passed", active.failure == null && !active.contexts.isEmpty());
            result.addProperty("attempts", active.attempts); result.addProperty("missingPrograms", active.missingPrograms);
            result.addProperty("shadowEntries", active.shadowEntries);
            result.addProperty("requestedShadowDistance", active.requestedShadowDistance); result.addProperty("effectiveShadowDistance", active.effectiveShadowDistance);
            if (active.failure != null) result.addProperty("error", active.failure.toString());
            result.addProperty("scope", "Actual original Veil wrapper apply/clear and complete native GL read/draw targets in observed Iris world/shadow/frame contexts; no geometry, moving-body, arbitrary FBO or performance acceptance");
            Files.writeString(FMLPaths.GAMEDIR.get().resolve("veil-framebuffer-proof.json"), new GsonBuilder().setPrettyPrinting().create().toJson(result));
        } catch (Exception error) { throw new IllegalStateException(error); }
    }

    /** Native GL objects avoid changing Iris's main-target metadata through RenderTarget.bindWrite. */
    private static final class Target {
        private final int framebuffer = glGenFramebuffers(), texture = glGenTextures();
        private Target() {
            try {
                GlStateManager._activeTexture(GL_TEXTURE0); GlStateManager._bindTexture(texture);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 16, 16, 0, GL_RGBA, GL_UNSIGNED_BYTE, (java.nio.ByteBuffer)null);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
                glDrawBuffer(GL_COLOR_ATTACHMENT0); glReadBuffer(GL_COLOR_ATTACHMENT0); complete();
            } catch (RuntimeException | Error error) { close(); throw error; }
        }
        private void close() { glDeleteFramebuffers(framebuffer); GlStateManager._deleteTexture(texture); }
    }

    /** Restore state touched by native target creation, sampler binding, and wrapper cleanup. */
    private static final class State {
        private final int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        private final int program = glGetInteger(GL_CURRENT_PROGRAM), activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        private final int[] viewport = new int[4], textures = new int[8], samplers = new int[8];
        private final float[] clear = new float[4];
        private final double clearDepth = glGetDouble(GL_DEPTH_CLEAR_VALUE);
        private final ShaderProgram veil = VeilRenderSystem.getShader();
        private final boolean depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
        private State() {
            glGetIntegerv(GL_VIEWPORT, viewport); glGetFloatv(GL_COLOR_CLEAR_VALUE, clear);
            for (int index = 0; index < textures.length; index++) {
                GlStateManager._activeTexture(GL_TEXTURE0 + index); textures[index] = glGetInteger(GL_TEXTURE_BINDING_2D);
                samplers[index] = glGetInteger(org.lwjgl.opengl.GL33C.GL_SAMPLER_BINDING);
            }
            GlStateManager._activeTexture(activeTexture);
        }
        private void restore() {
            if (veil != null) veil.bind(); else ShaderProgram.unbind();
            GlStateManager._glUseProgram(program);
            for (int index = 0; index < textures.length; index++) {
                GlStateManager._activeTexture(GL_TEXTURE0 + index); GlStateManager._bindTexture(textures[index]);
                org.lwjgl.opengl.GL33C.glBindSampler(index, samplers[index]);
            }
            GlStateManager._activeTexture(activeTexture);
            bind(new int[]{read, draw}); RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            RenderSystem.clearColor(clear[0], clear[1], clear[2], clear[3]); RenderSystem.depthMask(depthMask);
            GlStateManager._clearDepth(clearDepth);
        }
    }
}
