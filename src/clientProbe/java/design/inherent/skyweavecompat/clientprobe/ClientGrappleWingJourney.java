/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.yyon.grapplinghook.client.GrappleModClient;
import com.yyon.grapplinghook.client.ModKeys;
import com.yyon.grapplinghook.content.physics.PhysicsControllers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;

/** Native mouse/keyboard callbacks plus exact controller/actor/hook reads. No physics writes. */
final class ClientGrappleWingJourney {
    private final Minecraft mc=Minecraft.getInstance();
    private final JsonArray samples=new JsonArray(),inputs=new JsonArray();
    private final java.lang.reflect.Method mouse;
    private final java.lang.reflect.Method move;
    private boolean thrown,detached,steered,sawAirAfterDetach;
    private final boolean dual,motor,rocket;
    private final String permission;
    private int refusedSamples;
    private final GrapplePoweredObservation power;
    private final GrappleRopeObservation rope;
    private int ropePhase,ropeHeld,ropeWaitAt;
    private boolean powerPressed,powerReleased;
    private int powerHeld;
    private int mouseHeld,jumpHeld,jointTicks;
    ClientGrappleWingJourney(JsonObject report,JsonObject marker)throws Exception {
        String variant=marker.has("grappleVariant")?marker.get("grappleVariant").getAsString():"single";check(java.util.Set.of("single","dual","motor","rocket","dual-motor","dual-rocket","retract","dual-retract").contains(variant),"Unknown hook variant");dual=variant.startsWith("dual");motor=variant.endsWith("motor");rocket=variant.endsWith("rocket");report.addProperty("grappleVariant",variant);check(Boolean.getBoolean("skyweave_compat.probe.grapplePowered")== (motor || rocket),"Powered hook observer admission differs");power=motor || rocket?new GrapplePoweredObservation(report,motor):null;check(Boolean.getBoolean("skyweave_compat.probe.grappleRope")==variant.endsWith("retract"),"Rope observer admission differs");rope=variant.endsWith("retract")?new GrappleRopeObservation(report):null;
        permission=marker.has("grapplePermission")?marker.get("grapplePermission").getAsString():"none";
        check(java.util.Set.of("none","deny","consume").contains(permission) && (permission.equals("none") || variant.equals("single")), "Invalid client permission fixture");
        report.addProperty("grapplePermission", permission);
        mouse=MouseHandler.class.getDeclaredMethod("onPress",long.class,int.class,int.class,int.class);mouse.setAccessible(true);
        move=MouseHandler.class.getDeclaredMethod("onMove",long.class,double.class,double.class);move.setAccessible(true);
        check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.SKYBOUND_SHARED_USE),"Shared Use adapter must be actually enabled");
        report.add("grappleClientSamples",samples);report.add("grappleInputs",inputs);report.addProperty("grappleInputScope","Original MouseHandler right-click/look, selected left-Attack rocket pulse, and KeyboardHandler Space/selected Shift motor or A swing then Shift+W retract callbacks, not hardware/raw GLFW input. Native fallback bindings; post-detach mouse-look steers down into the owned floor within the unchanged scene deadline. No direct item/controller/physics/rotation writes.");
    }
    void tick(JsonObject state)throws Exception {
        check(ModKeys.THROW_HOOKS.get()==mc.options.keyUse && ModKeys.DETACH.get()==mc.options.keyJump,"Fixture expects actual native Use/Jump fallbacks");
        if(mouseHeld>0 && --mouseHeld==0)mouse(GLFW.GLFW_RELEASE);
        if(powerHeld>0 && --powerHeld==0){powerInput(GLFW.GLFW_RELEASE);powerReleased=true;power.released();}
        if(ropeHeld>0 && --ropeHeld==0){if(ropePhase==1){ropeKey(GLFW.GLFW_KEY_A,GLFW.GLFW_RELEASE);rope.swingReleased();ropePhase=2;ropeWaitAt=mc.player.tickCount;}else{check(ropePhase==3,"Unexpected rope input phase");ropeKey(GLFW.GLFW_KEY_W,GLFW.GLFW_RELEASE);ropeKey(GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_RELEASE);rope.climbReleased();ropePhase=4;}}
        if(jumpHeld>0 && --jumpHeld==0)key(GLFW.GLFW_RELEASE);
        var nativeState=state.getAsJsonObject("grapple");if(nativeState==null)return;
        var manager=GrappleModClient.get().getClientControllerManager();var controller=manager.controllers.get(mc.player.getId());
        var row=new JsonObject();row.addProperty("actorTick",mc.player.tickCount);row.addProperty("serverStage",nativeState.get("stage").getAsString());
        row.addProperty("wingFlying",WingsuitState.flying(mc.player));row.addProperty("fallFlying",mc.player.isFallFlying());row.addProperty("controller",controller==null?"none":controller.getType().toString());
        row.addProperty("yaw",mc.player.getYRot());row.addProperty("pitch",mc.player.getXRot());
        row.addProperty("holderMatches",controller!=null && controller.holder==mc.player);row.addProperty("worldMatches",controller!=null && controller.world==mc.level);
        int id=nativeState.get("hookId").getAsInt();row.addProperty("serverHookId",id);row.addProperty("ownsHook",controller!=null && id!=0 && controller.ownsHook(id));
        int other=nativeState.has("secondaryHookId")?nativeState.get("secondaryHookId").getAsInt():0;row.addProperty("secondaryServerHookId",other);row.addProperty("ownsSecondaryHook",controller!=null && other!=0 && controller.ownsHook(other));
        boolean joint=(!dual || other!=0 && other!=id && controller!=null && controller.ownsHook(other)) && controller!=null && controller.getType().equals(PhysicsControllers.GRAPPLING_HOOK) && controller.holder==mc.player && controller.world==mc.level && id!=0 && controller.ownsHook(id) && WingsuitState.flying(mc.player);
        if(joint)jointTicks++;row.addProperty("jointTicks",jointTicks);check(samples.size()<1200,"Grapple sample bound exceeded");samples.add(row);
        String stage=nativeState.get("stage").getAsString();
        // Native detach precedes the independent TCP server's next published stage.
        if(detached && controller!=null && controller.getType().equals(PhysicsControllers.AIR_FRICTION) && controller.holder==mc.player && controller.world==mc.level)sawAirAfterDetach=true;row.addProperty("nativeAirFrictionAfterDetach",sawAirAfterDetach);
        if(stage.equals("throw") && !thrown && WingsuitState.flying(mc.player)) {check(mc.mouseHandler.isMouseGrabbed(),"Native gameplay mouse is not captured");thrown=true;mouse(GLFW.GLFW_PRESS);mouseHeld=3;}
        if (!permission.equals("none") && thrown) {
            check(id == 0 && other == 0 && (controller == null || !controller.getType().equals(PhysicsControllers.GRAPPLING_HOOK)), "Client received a hook after server refusal");
            refusedSamples++;
            if (stage.equals("permission-refused") && mouseHeld == 0 && !steered) {
                check(nativeState.get("permissionTicks").getAsInt() >= 20 && !nativeState.getAsJsonArray("permissionEvents").isEmpty(), "Server refusal window absent");
                steerDown();
            }
        }
        if(power!=null && joint && jointTicks>=3 && !powerPressed){powerPressed=true;power.pressed();powerInput(GLFW.GLFW_PRESS);powerHeld=6;}
        if(rope!=null && joint && jointTicks>=3 && ropePhase==0){rope.swingPressed();ropeKey(GLFW.GLFW_KEY_A,GLFW.GLFW_PRESS);ropePhase=1;ropeHeld=6;}
        if(rope!=null && joint && ropePhase==2 && mc.player.tickCount-ropeWaitAt>=3){rope.climbPressed();ropeKey(GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_PRESS);ropeKey(GLFW.GLFW_KEY_W,GLFW.GLFW_PRESS);ropePhase=3;ropeHeld=6;}
        if(stage.equals("detach") && jointTicks>=3 && !detached && (power==null || power.ready()) && (rope==null || rope.ready())){check(joint,"Detach input must target the actual owned attached controller");detached=true;key(GLFW.GLFW_PRESS);jumpHeld=3;}
        if(stage.equals("detached") && detached && !steered){
            steerDown();
        }
    }
    private void steerDown() throws Exception {check(mc.mouseHandler.isMouseGrabbed() && mc.isWindowActive(),"Native look input lost its active captured mouse");move.invoke(mc.mouseHandler,mc.getWindow().getWindow(),mc.mouseHandler.xpos(),mc.mouseHandler.ypos());double delta=mc.options.invertYMouse().get()?-2048:2048;move.invoke(mc.mouseHandler,mc.getWindow().getWindow(),mc.mouseHandler.xpos(),mc.mouseHandler.ypos()+delta);input("MouseHandler.onMove/"+(permission.equals("none")?"post-detach-down":"post-refusal-down"),0);steered=true;}
    void complete(){if(!permission.equals("none")){check(thrown && !detached && steered && refusedSamples>=20 && jointTicks==0 && mouseHeld==0 && jumpHeld==0 && mc.player.getXRot()==90,"Native refused hook input or landing incomplete");return;}if(power!=null){check(powerPressed && powerReleased && powerHeld==0,"Powered input still held or missing");power.complete();}if(rope!=null){check(ropePhase==4 && ropeHeld==0,"Rope input still held or missing");rope.complete();}check(thrown && detached && steered && (!(dual || power!=null || rope!=null) || sawAirAfterDetach) && jointTicks>=3 && mouseHeld==0 && jumpHeld==0 && mc.player.getXRot()==90,"Native hook/wing input or final look direction incomplete");}
    private void ropeKey(int key,int action){check(mc.screen==null && mc.isWindowActive(),"Rope input lost its active game");check(ModKeys.CLIMB.get()==mc.options.keyShift && mc.options.keyUp.matches(GLFW.GLFW_KEY_W,0) && mc.options.keyLeft.matches(GLFW.GLFW_KEY_A,0),"Native rope fallback or movement bindings differ");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),key,0,action,0);input("KeyboardHandler.keyPress/"+(key==GLFW.GLFW_KEY_A?"A-swing":key==GLFW.GLFW_KEY_W?"W-retract":"Shift-climb"),action);}
    private void powerInput(int action)throws Exception {
        check(mc.screen==null && mc.isWindowActive(),"Powered native input lost its active game");
        if(motor){check(ModKeys.TOGGLE_MOTOR.get()==mc.options.keyShift,"Native motor Shift fallback differs");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_LEFT_SHIFT,0,action,0);input("KeyboardHandler.keyPress/Shift-motor",action);}
        else {check(rocket && ModKeys.ROCKET.get()==mc.options.keyAttack,"Native rocket Attack fallback differs");mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_LEFT,action,0);input("MouseHandler.onPress/left-rocket",action);}
    }
    private void mouse(int action)throws Exception{check(mc.screen==null && mc.isWindowActive(),"Mouse input lost its active game");mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,action,0);input("MouseHandler.onPress/right",action);}
    private void key(int action){check(mc.screen==null && mc.isWindowActive(),"Detach input lost its active game");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_SPACE,0,action,0);input("KeyboardHandler.keyPress/Space-detach",action);}
    private void input(String kind,int action){var row=new JsonObject();row.addProperty("source",kind);row.addProperty("action",action);row.addProperty("actorTick",mc.player.tickCount);inputs.add(row);}
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
}
