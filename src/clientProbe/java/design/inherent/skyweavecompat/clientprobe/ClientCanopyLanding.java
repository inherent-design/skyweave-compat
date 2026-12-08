/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.yyon.grapplinghook.client.GrappleModClient;
import com.yyon.grapplinghook.client.ModKeys;
import java.lang.reflect.Method;
import java.nio.file.Path;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Original H, Use, and Jump callbacks; the server arranges gear/geometry before the sequence. */
public final class ClientCanopyLanding {
    private static ClientCanopyLanding active;
    private final JsonArray stateWrites = new JsonArray();
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root;
    private final JsonObject report, marker;
    private final JsonArray inputs, frames = new JsonArray();
    private final String kind;
    private final Method mouse;
    private String stage = "joining";
    private int now, sequence, stageAt, mouseHeld, jumpHeld;

    ClientCanopyLanding(Path root, JsonObject report, JsonArray inputs, JsonObject marker) throws Exception {
        active = this;
        report.add("nativeClientStateWrites", stateWrites);
        this.root = root;
        this.report = report;
        this.inputs = inputs;
        this.marker = marker;
        kind = marker.get("canopyLanding").getAsString();
        mouse = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
        mouse.setAccessible(true);
        report.add("landingInputs", inputs);
        report.add("landingClientFrames", frames);
        report.addProperty("scope", "Actual TCP native H/Use/Jump callbacks through ceiling attachment, detach and impact. Initial gear, camera and world geometry are fixture setup. No motion/controller/damage/fall-distance writes or hardware/latency claim.");
    }

    boolean tick(JsonObject state, int ticks) throws Exception {
        now = ticks;
        check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE, "Landing fixture lost its owned window");
        if (mouseHeld > 0 && --mouseHeld == 0) mouse(GLFW.GLFW_RELEASE);
        if (jumpHeld > 0 && --jumpHeld == 0) jump(GLFW.GLFW_RELEASE);
        String phase = state.get("phase").getAsString();
        if (stage.equals("finishing")) {
            // Completion uses the bounded control document, not the potentially larger packet trace.
            // The runner independently validates the final original server report after retirement.
            if (phase.equals("complete") && state.get("sequence").getAsInt() == sequence) {
                report.addProperty("passed", true);
                return true;
            }
            return false;
        }
        var controller = GrappleModClient.get().getClientControllerManager().controllers.get(mc.player.getId());
        var frame = new JsonObject();
        frame.addProperty("tick", ticks);
        frame.addProperty("stage", stage);
        frame.addProperty("serverPhase", phase);
        frame.addProperty("deployed", ParachuteState.deployed(mc.player));
        frame.addProperty("fullyOpen", ParachuteState.fullyOpen(mc.player));
        frame.addProperty("onGround", mc.player.onGround());
        frame.addProperty("fallDistance", mc.player.fallDistance);
        frame.addProperty("y", mc.player.getY());
        frame.addProperty("health", mc.player.getHealth());
        frame.addProperty("controller", controller == null ? "none" : controller.getType().toString());
        check(frames.size() < 2000, "Landing client trace bound exceeded");
        frames.add(frame);
        if (phase.equals("case-complete")) {
            check(mouseHeld == 0 && jumpHeld == 0, "Landing ended with held input");
            request("finish");
            stage = "finishing";
            return false;
        }
        if (mc.screen != null || mc.getOverlay() != null) return false;
        if (stage.equals("joining") && phase.equals("joined")) {
            check(ModKeys.THROW_HOOKS.get() == mc.options.keyUse && ModKeys.DETACH.get() == mc.options.keyJump, "Native hook fallback bindings differ");
            check(mc.getConnection().hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE), "Canopy source channel missing");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            request("begin");
            stage = "ready";
        } else if (state.get("sequence").getAsInt() == sequence) {
            var hook = state.getAsJsonObject("grapple");
            boolean attached = hook != null && hook.get("attached").getAsBoolean();
            if (stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance > .05 && state.get("fallDistance").getAsDouble() > .05) {
                mc.player.setYRot(180);
                mc.player.setXRot(-80); // Initial camera arrangement only; original Use launches the hook.
                if (kind.equals("canopy-first") || kind.equals("retract") || kind.equals("canopy-only")) {
                    toggle();
                    stage = "opening";
                } else {
                    throwHook();
                    stage = "hook-starting";
                }
            } else if (stage.equals("opening") && (phase.equals("canopy-ready") || kind.equals("canopy-only") && phase.equals("landing-open")) && ParachuteState.fullyOpen(mc.player)) {
                if (kind.equals("canopy-only")) stage = "landing";
                else { throwHook(); stage = "hook-starting"; }
            } else if (stage.equals("hook-starting") && attached) {
                if (kind.equals("hook-first") || kind.equals("source-loss")) {
                    toggle();
                    stage = "joint";
                } else stage = "joint";
            } else if (stage.equals("joint") && kind.equals("source-loss") && phase.equals("source-closed-attached")
                    && !ParachuteState.deployed(mc.player) && mouseHeld == 0) {
                detach();
            } else if (stage.equals("joint") && !kind.equals("source-loss") && phase.equals("joint-ready") && mouseHeld == 0) {
                if (kind.equals("retract")) {
                    toggle();
                    stage = "retracting";
                } else detach();
            } else if (stage.equals("retracting") && phase.equals("closed-attached") && !ParachuteState.deployed(mc.player)) {
                detach();
            } else if (stage.equals("detaching") && phase.equals("detached-ready") && jumpHeld == 0 && ticks - stageAt >= 8) {
                if ((kind.equals("retract") || kind.equals("fling-rehook")) && mc.player.fallDistance > .05 && state.get("fallDistance").getAsDouble() > .05) {
                    toggle();
                    stage = "landing";
                } else if (kind.equals("hook-only") || kind.equals("source-loss")) stage = "landing";
            } else if (stage.equals("detaching") && phase.equals("landing-open") && jumpHeld == 0) stage = "landing";
            else if (stage.equals("landing") && kind.equals("fling-rehook") && phase.equals("landing-open") && ParachuteState.fullyOpen(mc.player)) {
                mc.player.setXRot(80); // Aim the second native projectile at the existing floor.
                stage = "aiming-second"; stageAt = ticks;
            } else if (stage.equals("aiming-second") && Math.abs(state.get("pitch").getAsDouble()-80)<.01) {
                throwHook(); stage = "second-hook"; stageAt = ticks;
            } else if (stage.equals("second-hook") && attached) {
                check(hook.get("hookY").getAsDouble()<mc.player.getY(),"Second hook attached above actor; original rotation delivery did not reach the intended floor shot");
                stage = "second-hook-attached";
            }
        }
        return false;
    }

    public static void nativeState(net.minecraft.world.entity.player.Player player, boolean open, int age, boolean after) {
        var a=active;
        if(a==null || a.mc.player!=player) return;
        check(a.stateWrites.size()<4000,"Client state-write trace bound exceeded");
        var row=new JsonObject();
        row.addProperty("tick",a.now);row.addProperty("nativeActorTick",player.tickCount);
        row.addProperty("operation",after?"applyClientState-return":"applyClientState-head");
        row.addProperty("requestedOpen",open);row.addProperty("requestedAge",age);
        row.addProperty("deployed",ParachuteState.deployed(player));row.addProperty("fullyOpen",ParachuteState.fullyOpen(player));
        row.addProperty("onGround",player.onGround());row.addProperty("y",player.getY());
        if(!after)row.addProperty("caller",StackWalker.getInstance().walk(s->s.skip(2).limit(18).map(f->f.getClassName()+"."+f.getMethodName()).toList()).toString());
        a.stateWrites.add(row);
    }

    private void detach() {
        jump(GLFW.GLFW_PRESS);
        jumpHeld = 2;
        stageAt = now;
        stage = "detaching";
    }
    private void throwHook() throws Exception { mouse(GLFW.GLFW_PRESS); mouseHeld = 2; }
    private void toggle() {
        key(GLFW.GLFW_KEY_H, GLFW.GLFW_PRESS);
        key(GLFW.GLFW_KEY_H, GLFW.GLFW_RELEASE);
    }
    private void jump(int action) { key(GLFW.GLFW_KEY_SPACE, action); }
    private void key(int key, int action) {
        check(mc.screen == null && mc.isWindowActive(), "Original landing key lost its owner");
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, action, 0);
        input("KeyboardHandler.keyPress", key, action);
    }
    private void mouse(int action) throws Exception {
        check(mc.screen == null && mc.isWindowActive(), "Original landing Use lost its owner");
        mouse.invoke(mc.mouseHandler, mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT, action, 0);
        input("MouseHandler.onPress", GLFW.GLFW_MOUSE_BUTTON_RIGHT, action);
    }
    private void input(String source, int key, int action) {
        var row = new JsonObject();
        row.addProperty("tick", now); row.addProperty("source", source); row.addProperty("key", key); row.addProperty("action", action);
        inputs.add(row);
    }
    private void request(String operation) throws Exception {
        var value = new JsonObject();
        value.addProperty("sequence", ++sequence); value.add("nonce", marker.get("nonce"));
        value.addProperty("case", marker.get("canopyGrapple").getAsString()); value.addProperty("operation", operation);
        CanopyTrackingViewerFiles.publish(root.resolve("canopy-command.json"), value);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
