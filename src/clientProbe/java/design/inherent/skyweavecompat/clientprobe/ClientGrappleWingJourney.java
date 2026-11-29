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
    private final boolean dual;
    private int mouseHeld,jumpHeld,jointTicks;
    ClientGrappleWingJourney(JsonObject report,JsonObject marker)throws Exception {
        String variant=marker.has("grappleVariant")?marker.get("grappleVariant").getAsString():"single";check(variant.equals("single") || variant.equals("dual"),"Unknown hook variant");dual=variant.equals("dual");report.addProperty("grappleVariant",variant);
        mouse=MouseHandler.class.getDeclaredMethod("onPress",long.class,int.class,int.class,int.class);mouse.setAccessible(true);
        move=MouseHandler.class.getDeclaredMethod("onMove",long.class,double.class,double.class);move.setAccessible(true);
        check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.SKYBOUND_SHARED_USE),"Shared Use adapter must be actually enabled");
        report.add("grappleClientSamples",samples);report.add("grappleInputs",inputs);report.addProperty("grappleInputScope","Original MouseHandler right-click/look and KeyboardHandler Space callbacks, not hardware/raw GLFW input. Native default Use and Jump fallbacks; post-detach mouse-look steers down into the owned floor within the unchanged scene deadline. No direct item/controller/physics/rotation writes.");
    }
    void tick(JsonObject state)throws Exception {
        check(ModKeys.THROW_HOOKS.get()==mc.options.keyUse && ModKeys.DETACH.get()==mc.options.keyJump,"Fixture expects actual native Use/Jump fallbacks");
        if(mouseHeld>0 && --mouseHeld==0)mouse(GLFW.GLFW_RELEASE);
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
        if(detached && stage.equals("detached") && controller!=null && controller.getType().equals(PhysicsControllers.AIR_FRICTION) && controller.holder==mc.player && controller.world==mc.level)sawAirAfterDetach=true;row.addProperty("nativeAirFrictionAfterDetach",sawAirAfterDetach);
        if(stage.equals("throw") && !thrown && WingsuitState.flying(mc.player)) {check(mc.mouseHandler.isMouseGrabbed(),"Native gameplay mouse is not captured");thrown=true;mouse(GLFW.GLFW_PRESS);mouseHeld=3;}
        if(stage.equals("detach") && jointTicks>=3 && !detached){check(joint,"Detach input must target the actual owned attached controller");detached=true;key(GLFW.GLFW_PRESS);jumpHeld=3;}
        if(stage.equals("detached") && detached && !steered){
            check(mc.mouseHandler.isMouseGrabbed() && mc.isWindowActive(),"Native look input lost its active captured mouse");
            move.invoke(mc.mouseHandler,mc.getWindow().getWindow(),mc.mouseHandler.xpos(),mc.mouseHandler.ypos());
            double delta=mc.options.invertYMouse().get()?-2048:2048;
            move.invoke(mc.mouseHandler,mc.getWindow().getWindow(),mc.mouseHandler.xpos(),mc.mouseHandler.ypos()+delta);
            input("MouseHandler.onMove/post-detach-down",0);steered=true;
        }
    }
    void complete(){check(thrown && detached && steered && (!dual || sawAirAfterDetach) && jointTicks>=3 && mouseHeld==0 && jumpHeld==0 && mc.player.getXRot()==90,"Native hook/wing input or final look direction incomplete");}
    private void mouse(int action)throws Exception{check(mc.screen==null && mc.isWindowActive(),"Mouse input lost its active game");mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,action,0);input("MouseHandler.onPress/right",action);}
    private void key(int action){check(mc.screen==null && mc.isWindowActive(),"Detach input lost its active game");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_SPACE,0,action,0);input("KeyboardHandler.keyPress/Space-detach",action);}
    private void input(String kind,int action){var row=new JsonObject();row.addProperty("source",kind);row.addProperty("action",action);row.addProperty("actorTick",mc.player.tickCount);inputs.add(row);}
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
}
