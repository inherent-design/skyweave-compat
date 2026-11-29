/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Native H drives deployment; files only request declared fixture tracking/source transitions. */
final class ClientCanopyTrackingTransitions {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root,peer;
    private final JsonObject marker,report;
    private final JsonArray inputs;
    private final List<String> modes=List.of("rig","backpack");
    private int sequence,index;
    private String stage="joining";
    private ItemStack expected=ItemStack.EMPTY;
    ClientCanopyTrackingTransitions(Path root,JsonObject report,JsonArray inputs,JsonObject marker)throws Exception {
        this.root=root;this.report=report;this.inputs=inputs;this.marker=marker;peer=CanopyTrackingViewerFiles.peer(root,marker,"primary");report.add("inputs",inputs);
        report.addProperty("trackingTransitionScope","Actual native TCP H and spectator departure/reentry while bound canopy remains deployed, then fixture source withdrawal into player inventory. No synthetic remote actor or packet/state writes, automatic failover, hardware, shader, late-connection login or full-cohort claim.");
    }
    boolean tick(JsonObject state,int tick)throws Exception {
        check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_FOCUSED)==GLFW.GLFW_TRUE,"Canopy transition actor lost its owned window");
        if(stage.equals("finishing")){var end=CanopyTrackingViewerFiles.json(root.resolve("wingsuit-server-trace.json"));if(end.has("passed") && end.get("passed").getAsBoolean()){report.addProperty("passed",true);return true;}return false;}
        if(mc.screen!=null || mc.getOverlay()!=null)return false;
        var out=CanopyTrackingViewerFiles.descriptor(root,marker);out.addProperty("stage",stage);out.addProperty("case",index<modes.size()?modes.get(index):"complete");out.add("expected",ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),expected).getOrThrow());CanopyTrackingViewerFiles.publish(root.resolve("canopy-owner-view.json"),out);
        if(stage.equals("await-viewer-finish")){
            var file=root.resolve("canopy-viewer-done.json");if(!Files.isRegularFile(file))return false;var done=CanopyTrackingViewerFiles.read(file,peer,marker);
            check(done.get("passed").getAsBoolean() && done.get("windows").getAsInt()==6 && done.get("resultSha256").getAsString().equals(CanopyTrackingViewerFiles.hash(peer.resolve("wingsuit-client-result.json"))),"Unmatched completed transition viewer");report.add("nativeCanopyViewerProof",done);request("finish");stage="finishing";return false;
        }
        String phase=state.get("phase").getAsString();
        if(stage.equals("joining") && phase.equals("joined")){
            if(!Files.isRegularFile(root.resolve("canopy-viewer-connected.json")))return false;CanopyTrackingViewerFiles.read(root.resolve("canopy-viewer-connected.json"),peer,marker);request("begin");stage="ready";
        }else if(state.get("sequence").getAsInt()==sequence) {
            if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05f && state.get("fallDistance").getAsFloat()>.05f && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())){
                mc.options.hideGui=true;var key=Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow();check(key.getKey().getValue()==GLFW.GLFW_KEY_H,"Transition expects native H");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_PRESS,0);mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),GLFW.GLFW_KEY_H,0,GLFW.GLFW_RELEASE,0);var input=new JsonObject();input.addProperty("case",modes.get(index));input.addProperty("tick",tick);input.addProperty("source","KeyboardHandler.keyPress/H");inputs.add(input);stage="opening";
            }else if(stage.equals("opening") && phase.equals("opened") && ParachuteState.fullyOpen(mc.player)){
                expected=decode(state.get("canopy"));check(!expected.isEmpty() && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Opening source did not replicate");stage="await-open-view";
            }else if(stage.equals("await-open-view") && ack("opened")){request("tracking-depart");stage="await-departure";}
            else if(stage.equals("await-departure") && phase.equals("tracking-away") && ack("departed")){request("tracking-return");stage="await-return";}
            else if(stage.equals("await-return") && phase.equals("tracking-returning") && ack("returned")){request("tracking-withdraw");stage="await-withdrawal";}
            else if(stage.equals("await-withdrawal") && phase.equals("tracking-retired") && state.get("phaseTicks").getAsInt()>=20 && !ParachuteState.deployed(mc.player) && ack("withdrawn")){request("tracking-complete");stage="completing";}
            else if(stage.equals("completing") && phase.equals("case-complete")){if(++index<modes.size()){expected=ItemStack.EMPTY;request("begin");stage="ready";}else stage="await-viewer-finish";}
        }
        if(List.of("await-open-view","await-departure","await-return").contains(stage))check(ParachuteState.deployed(mc.player) && ItemStack.matches(expected,ParachuteState.equipped(mc.player)),"Tracking changed the owner's native source");
        return false;
    }
    private ItemStack decode(JsonElement value){return ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),value).getOrThrow();}
    private boolean ack(String suffix)throws Exception{var file=root.resolve("canopy-viewer-ack.json");return Files.isRegularFile(file) && CanopyTrackingViewerFiles.read(file,peer,marker).get("label").getAsString().equals(modes.get(index)+"-"+suffix);}
    private void request(String operation)throws Exception{var out=new JsonObject();out.addProperty("sequence",++sequence);out.add("nonce",marker.get("nonce"));out.addProperty("operation",operation);out.addProperty("case",index<modes.size()?modes.get(index):"complete");CanopyTrackingViewerFiles.publish(root.resolve("canopy-command.json"),out);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
