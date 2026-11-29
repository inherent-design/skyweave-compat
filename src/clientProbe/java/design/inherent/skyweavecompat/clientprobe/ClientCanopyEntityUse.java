/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.*;
import com.google.gson.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

/** Native keyboard/mouse entity Use; camera aiming and entity/equipment setup are explicit fixtures. */
final class ClientCanopyEntityUse {
    private static final List<String> MODES=List.of("rig-shear-main","backpack-shear-off","backpack-stand-main","wing-shear-off","wing-stand-main","backpack-shear-deny");
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject marker,report;
    private final JsonArray inputs,cases=new JsonArray(),clicks=new JsonArray();
    private final Method mouse;
    private String stage="joining";
    private int index,sequence,stageAt,now,jumpReleaseAt;
    private ItemStack original=ItemStack.EMPTY,canopy=ItemStack.EMPTY;
    private LivingEntity target;
    private boolean captured,pending;
    ClientCanopyEntityUse(Path root,JsonObject report,JsonArray inputs,JsonObject marker)throws Exception {
        this.root=root;this.report=report;this.inputs=inputs;this.marker=marker;mouse=net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress",long.class,int.class,int.class,int.class);mouse.setAccessible(true);report.add("inputs",inputs);report.add("nativeEntityUseCases",cases);
        report.add("nativeEntityInputEvents",clicks);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,true,(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event)->{
            if(!event.isUseItem() || !stage.equals("using"))return;var row=new JsonObject();row.addProperty("case",MODES.get(index));row.addProperty("hand",event.getHand().name());row.addProperty("canceled",event.isCanceled());row.addProperty("hitType",mc.hitResult==null?"null":mc.hitResult.getType().name());row.addProperty("hitId",mc.hitResult instanceof EntityHitResult h?h.getEntity().getId():-1);row.addProperty("expectedTargetId",target==null?-1:target.getId());row.addProperty("playerY",mc.player.getY());row.addProperty("wing",WingsuitState.flying(mc.player));clicks.add(row);
        });
        report.addProperty("entityUseScope","Original TCP native Jump/H and MouseHandler Use, actual native ray-picked entity, shearing/drop/tool wear or named armor transfer, wing refusal and foreign server permission denial. Fixture equipment/entity spawn and fixture camera aiming; no direct interaction, hit-result assignment, subject motion override, hardware, shader or full-cohort claim.");
    }
    boolean tick(JsonObject state,int ticks)throws Exception {
        now=ticks;
        check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_FOCUSED)==GLFW.GLFW_TRUE,"Entity Use lost its owned window");
        if(jumpReleaseAt>0 && ticks>=jumpReleaseAt){mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),mc.options.keyJump.getKey().getValue(),0,GLFW.GLFW_RELEASE,0);jumpReleaseAt=0;}
        if(target!=null && target.isAlive() && (stage.equals("aiming") || stage.equals("using")))mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target.position().add(0,target.getBbHeight()*.5,0));
        if(stage.equals("finishing")){var end=CanopyTrackingViewerFiles.json(root.resolve("wingsuit-server-trace.json"));if(end.has("passed") && end.get("passed").getAsBoolean()){report.addProperty("passed",true);return true;}return false;}
        if(mc.screen!=null || mc.getOverlay()!=null)return false;
        String mode=MODES.get(index),phase=state.get("phase").getAsString();boolean wing=mode.startsWith("wing"),denied=wing || mode.endsWith("-deny");InteractionHand hand=mode.endsWith("-off")?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        if(stage.equals("joining") && phase.equals("joined")){mc.options.setCameraType(CameraType.FIRST_PERSON);request("begin");stage="ready";}
        else if(state.get("sequence").getAsInt()==sequence){
            if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05f && state.get("fallDistance").getAsFloat()>.05f && WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString()) && mc.player.getItemInHand(hand).getHoverName().getString().equals("Entity fixture "+mode)){
                check(Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow().getKey().getValue()==GLFW.GLFW_KEY_H,"Native H binding differs");if(wing)check(WingsuitState.canFly(mc.player),"Native wing start not eligible");original=mc.player.getItemInHand(hand).copy();target=null;canopy=ItemStack.EMPTY;key(wing?mc.options.keyJump.getKey().getValue():GLFW.GLFW_KEY_H);stage="starting";
            }else if(stage.equals("starting") && (wing?state.get("flying").getAsBoolean() && WingsuitState.flying(mc.player):phase.equals("opened") && ParachuteState.fullyOpen(mc.player))){
                if(!wing)canopy=ParachuteState.equipped(mc.player).copy();request("arrange-entity");stage="target-arriving";
            }else if(stage.equals("target-arriving") && phase.equals("entity-ready")){
                var data=state.getAsJsonObject("entityUse");var actor=mc.level.getEntity(data.get("targetId").getAsInt());if(actor==null)return false;
                check(actor instanceof LivingEntity && actor.getUUID().toString().equals(data.get("targetUuid").getAsString()),"Target is not the actual native tracked entity");target=(LivingEntity)actor;
                mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target.position().add(0,target.getBbHeight()*.5,0));stage="aiming";stageAt=ticks;
            }else if(stage.equals("aiming") && ticks-stageAt>=2){
                var aim=new JsonObject();aim.addProperty("targetId",target.getId());aim.addProperty("hitType",mc.hitResult==null?"null":mc.hitResult.getType().name());aim.addProperty("hitId",mc.hitResult instanceof EntityHitResult h?h.getEntity().getId():-1);aim.addProperty("eyeDistance",mc.player.getEyePosition().distanceTo(target.position().add(0,target.getBbHeight()*.5,0)));aim.addProperty("playerY",mc.player.getY());aim.addProperty("targetY",target.getY());aim.addProperty("wing",WingsuitState.flying(mc.player));report.add("nativeEntityAim/"+mode,aim);
                check(mc.hitResult instanceof EntityHitResult hit && hit.getEntity()==target,"Native ray did not select declared entity");check(mc.options.keyUse.getKey().getValue()==GLFW.GLFW_MOUSE_BUTTON_RIGHT,"Native RMB Use binding differs");
                mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,GLFW.GLFW_PRESS,0);mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,GLFW.GLFW_RELEASE,0);var row=new JsonObject();row.addProperty("case",mode);row.addProperty("source","MouseHandler.onPress/RMB");row.addProperty("tick",ticks);row.addProperty("targetId",target.getId());row.addProperty("targetUuid",target.getUUID().toString());row.addProperty("nativeRayEntity",true);inputs.add(row);stage="using";stageAt=ticks;
            }else if(stage.equals("using") && ticks-stageAt>=8){check(!mc.options.keyUse.isDown(),"Native Use release missing");request("inspect-entity");stage="inspecting";stageAt=ticks;}
            else if(stage.equals("inspecting") && phase.equals("used")){
                check(ticks-stageAt<40,"Native client entity effect/held custody failed to synchronize");
                if(target instanceof Sheep sheep){var expected=original.copy();if(!denied)expected.setDamageValue(1);if(!ItemStack.matches(expected,mc.player.getItemInHand(hand)) || sheep.isSheared()==denied)return false;}
                else if(denied? !ItemStack.matches(original,mc.player.getItemInHand(hand)) || !target.getItemBySlot(EquipmentSlot.FEET).isEmpty(): !mc.player.getItemInHand(hand).isEmpty() || !ItemStack.matches(original,target.getItemBySlot(EquipmentSlot.FEET)))return false;
                var done=state.getAsJsonObject("entityUse").deepCopy();done.addProperty("case",mode);done.addProperty("passed",true);done.addProperty("clientTargetUuid",target.getUUID().toString());done.addProperty("clientEffectMatchesServer",true);cases.add(done);
                captured=false;pending=true;String name="canopy-entity-"+mode+".png";Screenshot.grab(root.toFile(),name,mc.getMainRenderTarget(),m->mc.execute(()->{check(Files.isRegularFile(root.resolve("screenshots").resolve(name)),"Entity capture missing");captured=true;pending=false;}));stage="capture";
            }else if(stage.equals("capture") && captured && !pending){if(wing){request("complete-entity");stage="completing";}else{key(GLFW.GLFW_KEY_H);stage="closing";}}
            else if(stage.equals("closing") && !ParachuteState.deployed(mc.player) && !state.get("open").getAsBoolean()){request("complete-entity");stage="completing";}
            else if(stage.equals("completing") && phase.equals("case-complete")){if(++index<MODES.size()){request("begin");stage="ready";}else{request("finish");stage="finishing";}}
        }
        if(!wing && !canopy.isEmpty() && !List.of("ready","starting","closing","completing","finishing").contains(stage))check(ParachuteState.fullyOpen(mc.player) && ItemStack.matches(canopy,ParachuteState.equipped(mc.player)),"Entity Use changed the original selected canopy");
        return false;
    }
    private void key(int code){check(mc.screen==null && mc.getOverlay()==null && mc.isWindowActive(),"Input has no active world");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),code,0,GLFW.GLFW_PRESS,0);if(code==mc.options.keyJump.getKey().getValue())jumpReleaseAt=now+2;else mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),code,0,GLFW.GLFW_RELEASE,0);var row=new JsonObject();row.addProperty("case",MODES.get(index));row.addProperty("source","KeyboardHandler.keyPress");row.addProperty("key",code);inputs.add(row);}
    private void request(String op)throws Exception{var out=new JsonObject();out.addProperty("sequence",++sequence);out.add("nonce",marker.get("nonce"));out.addProperty("operation",op);out.addProperty("case",index<MODES.size()?MODES.get(index):"complete");CanopyTrackingViewerFiles.publish(root.resolve("canopy-command.json"),out);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
