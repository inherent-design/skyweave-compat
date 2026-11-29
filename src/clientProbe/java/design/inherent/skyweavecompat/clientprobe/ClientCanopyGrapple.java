/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.*;
import com.google.gson.*;
import com.yyon.grapplinghook.client.GrappleModClient;
import com.yyon.grapplinghook.client.ModKeys;
import com.yyon.grapplinghook.content.item.GrapplehookItem;
import com.yyon.grapplinghook.content.physics.PhysicsControllers;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Original Use/Jump/H callbacks with actual hook/controller/source identities; no physics writes. */
final class ClientCanopyGrapple {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject marker,report;
    private final JsonArray inputs,frames=new JsonArray();
    private final Method mouse;
    private final boolean wingFirst,shared;
    private String stage="joining";
    private int sequence,now,stageAt,mouseHeld,jumpHeld,clientJoint,airTicks;
    private boolean captured,pending;
    private ItemStack expected=ItemStack.EMPTY;
    ClientCanopyGrapple(Path root,JsonObject report,JsonArray inputs,JsonObject marker)throws Exception{
        this.root=root;this.marker=marker;this.report=report;this.inputs=inputs;wingFirst=marker.get("canopyGrapple").getAsString().equals("backpack-wing-first");shared=!marker.get("nativeSharedUse").getAsBoolean();mouse=net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress",long.class,int.class,int.class,int.class);mouse.setAccessible(true);report.add("inputs",inputs);report.add("nativeCanopyHookFrames",frames);report.addProperty("canopyHookScope","Actual TCP original H, Use and Jump with native single hook/controller and one rig/BP source. Fixture gear/anchor/floor/initial camera only; no controller, hook, motion, flight-state, fall-distance or damage writes. Separate explicit Shared Use false control; no powered/dual/hardware/shader/general latency or landing qualification.");
    }
    boolean tick(JsonObject state,int ticks)throws Exception{
        now=ticks;check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_FOCUSED)==GLFW.GLFW_TRUE,"Hook canopy lost its owned window");
        if(mouseHeld>0 && --mouseHeld==0)mouse(GLFW.GLFW_RELEASE);if(jumpHeld>0 && --jumpHeld==0)jump(GLFW.GLFW_RELEASE);
        if(stage.equals("finishing")){var end=CanopyTrackingViewerFiles.json(root.resolve("wingsuit-server-trace.json"));if(end.has("passed") && end.get("passed").getAsBoolean()){report.addProperty("passed",true);return true;}return false;}
        if(mc.screen!=null || mc.getOverlay()!=null)return false;
        String phase=state.get("phase").getAsString();var hook=state.getAsJsonObject("grapple");
        var controller=GrappleModClient.get().getClientControllerManager().controllers.get(mc.player.getId());int hookId=hook==null?0:hook.get("hookId").getAsInt();
        boolean owned=controller!=null && controller.getType().equals(PhysicsControllers.GRAPPLING_HOOK) && controller.holder==mc.player && controller.world==mc.level && hookId!=0 && controller.ownsHook(hookId) && hook.get("attached").getAsBoolean();
        boolean open=ParachuteState.fullyOpen(mc.player);if(owned && open)clientJoint++;
        boolean air=controller!=null && controller.getType().equals(PhysicsControllers.AIR_FRICTION) && controller.holder==mc.player && controller.world==mc.level;if(air)airTicks++;
        check(frames.size()<2000,"Canopy hook frame bound exceeded");var frame=new JsonObject();frame.addProperty("tick",ticks);frame.addProperty("phase",phase);frame.addProperty("stage",stage);frame.addProperty("hookId",hookId);frame.addProperty("controller",controller==null?"none":controller.getType().toString());frame.addProperty("ownedAttached",owned);frame.addProperty("canopy",open);frame.addProperty("wing",WingsuitState.flying(mc.player));frame.addProperty("clientJointTicks",clientJoint);frame.addProperty("airTicks",airTicks);frame.addProperty("nativeFallDistance",mc.player.fallDistance);frames.add(frame);
        if(stage.equals("joining") && phase.equals("joined")){
            check(design.inherent.skyweavecompat.OptionalIntegrations.enabled(design.inherent.skyweavecompat.Feature.SKYBOUND_SHARED_USE)==shared && mc.getConnection().hasChannel(design.inherent.skyweavecompat.interaction.SkyboundUsePacket.TYPE)==shared,"Actual client Shared Use switch/channel differs");
            check(mc.getConnection().hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE),"Native canopy source channel missing");
            check(ModKeys.THROW_HOOKS.get()==mc.options.keyUse && ModKeys.DETACH.get()==mc.options.keyJump,"Native hook Use/Jump fallback differs");check(mc.options.keyUse.getKey().getValue()==GLFW.GLFW_MOUSE_BUTTON_RIGHT && mc.options.keyJump.getKey().getValue()==GLFW.GLFW_KEY_SPACE && Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow().getKey().getValue()==GLFW.GLFW_KEY_H,"Native input mappings differ");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);request("begin");stage="ready";
        }else if(state.get("sequence").getAsInt()==sequence){
            if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05 && state.get("fallDistance").getAsFloat()>.05 && mc.player.getMainHandItem().getItem() instanceof GrapplehookItem && WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())){
                if(wingFirst){check(WingsuitState.canFly(mc.player),"Native wing start unavailable");jump(GLFW.GLFW_PRESS);jumpHeld=3;stage="wing-starting";}else{toggle();stage="canopy-starting";}
            }else if(stage.equals("wing-starting") && phase.equals("wing-ready") && WingsuitState.flying(mc.player) && mc.player.getFallFlyingTicks()>=3){mouse(GLFW.GLFW_PRESS);mouseHeld=3;stage="hook-starting";}
            else if(stage.equals("canopy-starting") && phase.equals("canopy-ready") && open){expected=decode(state.get("canopy"));check(ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Initial canopy source differs");mouse(GLFW.GLFW_PRESS);mouseHeld=3;stage="hook-starting";}
            else if(stage.equals("hook-starting") && owned){if(wingFirst){check(WingsuitState.flying(mc.player) && state.get("flying").getAsBoolean(),"Hook did not coexist with original wing flight");toggle();stage="canopy-switching";}else stage="joint";}
            else if(stage.equals("canopy-switching") && open && owned && (phase.equals("canopy-ready") || phase.equals("joint-ready"))){expected=decode(state.get("canopy"));check(ItemStack.matches(expected,ParachuteState.equipped(mc.player)) && !WingsuitState.flying(mc.player),"H did not hand native wing/hook to one canopy");stage="joint";}
            else if(stage.equals("joint") && phase.equals("joint-ready") && owned && clientJoint>=3 && mouseHeld==0){check(open && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Joint native hook changed selected canopy");capture("joint");stage="joint-capture";}
            else if(stage.equals("joint-capture") && captured && !pending){check(owned && open,"Hook/source retired before deliberate detach");jump(GLFW.GLFW_PRESS);jumpHeld=3;stage="detaching";}
            else if(stage.equals("detaching") && phase.equals("detached-ready") && hookId==0 && airTicks>=2 && jumpHeld==0){check(open && !WingsuitState.flying(mc.player),"Native detach replaced the still-open canopy");toggle();stage="closing";stageAt=ticks;}
            else if(stage.equals("closing") && phase.equals("closed") && !ParachuteState.deployed(mc.player) && state.get("phaseTicks").getAsInt()>=6 && mc.player.fallDistance>.05 && state.get("fallDistance").getAsFloat()>.05){toggle();stage="reopening";}
            else if(stage.equals("reopening") && phase.equals("reopened") && open && ItemStack.matches(expected,ParachuteState.equipped(mc.player)) && state.get("phaseTicks").getAsInt()>=8){capture("reopened");stage="reopen-capture";}
            else if(stage.equals("reopen-capture") && captured && !pending){toggle();stage="final-close";}
            else if(stage.equals("final-close") && phase.equals("case-complete") && !ParachuteState.deployed(mc.player)){check(clientJoint>=3 && airTicks>=2 && hookId==0 && mouseHeld==0 && jumpHeld==0,"Incomplete native controller/input retirement");request("finish");stage="finishing";}
        }
        if(stage.equals("closing"))check(ticks-stageAt<120,"Native post-detach falling eligibility did not return; no fall-distance override selected");
        if(!expected.isEmpty() && List.of("joint","joint-capture","detaching","reopen-capture").contains(stage))check(open && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Bound canopy changed through hook/detach");
        return false;
    }
    private ItemStack decode(JsonElement value){return ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),value).getOrThrow();}
    private void capture(String name){captured=false;pending=true;String file="canopy-hook-"+name+".png";Screenshot.grab(root.toFile(),file,mc.getMainRenderTarget(),m->mc.execute(()->{check(Files.isRegularFile(root.resolve("screenshots").resolve(file)),"Native hook capture missing");captured=true;pending=false;}));}
    private void toggle(){check(mc.isWindowActive() && mc.screen==null,"H has no live owner");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_PRESS,0);mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_RELEASE,0);input("KeyboardHandler.keyPress/H",GLFW.GLFW_PRESS);}
    private void mouse(int action)throws Exception{check(mc.isWindowActive() && mc.screen==null,"Hook mouse has no live owner");mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,action,0);input("MouseHandler.onPress/RMB",action);}
    private void jump(int action){check(mc.isWindowActive() && mc.screen==null,"Jump has no live owner");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_SPACE,0,action,0);input("KeyboardHandler.keyPress/Space",action);}
    private void input(String source,int action){var row=new JsonObject();row.addProperty("tick",now);row.addProperty("source",source);row.addProperty("action",action);inputs.add(row);}
    private void request(String operation)throws Exception{var out=new JsonObject();out.addProperty("sequence",++sequence);out.add("nonce",marker.get("nonce"));out.addProperty("case",marker.get("canopyGrapple").getAsString());out.addProperty("operation",operation);CanopyTrackingViewerFiles.publish(root.resolve("canopy-command.json"),out);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
