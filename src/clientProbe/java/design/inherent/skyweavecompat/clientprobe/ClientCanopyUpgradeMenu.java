/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.diggydwarff.parachutist.ParachuteState;
import com.tiviacz.travelersbackpack.client.screens.BackpackScreen;
import com.tiviacz.travelersbackpack.client.screens.widgets.UpgradeWidgetBase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Original GUI callbacks drive native packets; file commands only start, inspect and finish the fixture. */
final class ClientCanopyUpgradeMenu {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final JsonArray inputs,rows=new JsonArray();
    private String stage="joining";
    private int sequence,tick,at;
    private boolean captureDone;
    private String captureError;
    ClientCanopyUpgradeMenu(Path root,JsonObject report,JsonArray inputs){
        this.root=root;this.report=report;this.inputs=inputs;
        report.addProperty("scope","Actual TCP native keyboard and GUI callbacks open the worn backpack, remove/reinsert its upgrade, retire/reenter the source and recover exact recipe payloads through inventory crafting. No hardware, hostile packet, fresh-JVM or complete visual acceptance claim.");
        report.add("menuSamples",rows);report.add("inputs",inputs);
    }
    boolean tick(JsonObject state,int tick) throws Exception {
        this.tick=tick;
        check(captureError==null,"Native menu screenshot failed: "+captureError);
        check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(),GLFW.GLFW_FOCUSED)==GLFW.GLFW_TRUE,"Native menu window lost focus");
        String phase=state.get("phase").getAsString();
        var row=new JsonObject();row.addProperty("tick",tick);row.addProperty("stage",stage);row.addProperty("serverPhase",phase);row.addProperty("screen",mc.screen==null?"game":mc.screen.getClass().getName());row.addProperty("clientOpen",ParachuteState.deployed(mc.player));check(rows.size()<2500,"Menu observation bound exceeded");rows.add(row);
        if(stage.equals("finishing")){var terminal=com.google.gson.JsonParser.parseString(Files.readString(root.resolve("wingsuit-server-trace.json"))).getAsJsonObject();if(terminal.has("passed") && terminal.get("passed").getAsBoolean()){report.addProperty("passed",true);return true;}return false;}
        if(stage.equals("joining") && phase.equals("joined")){request("begin");advance("ready");return false;}
        if(state.get("sequence").getAsInt()!=sequence)return false;
        if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05f && state.get("fallDistance").getAsFloat()>.05f
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())){
            pulse("key.parachutist.toggle",GLFW.GLFW_KEY_H);advance("opening");
        }else if(stage.equals("opening") && phase.equals("opened") && ParachuteState.deployed(mc.player)){
            check(ItemStack.matches(decode(state,"canopy"),ParachuteState.equipped(mc.player)),"Menu source payload not replicated");pulse("key.travelersbackpack.inventory",GLFW.GLFW_KEY_B);advance("menu-opening");
        }else if(stage.equals("menu-opening") && mc.screen instanceof BackpackScreen screen && tick-at>=6){
            check(screen.getMenu().upgradeSlot.size()==2,"Native menu upgrade count differs");
            check(!screen.getMenu().upgradeSlot.get(1).mayPlace(mc.player.getInventory().getItem(9)) && !screen.getMenu().upgradeSlot.get(1).mayPlace(mc.player.getInventory().getItem(10)),"Client menu duplicate/foreign upgrade admission differs");
            net.minecraft.client.Screenshot.grab(root.toFile(),"canopy-backpack-menu.png",mc.getMainRenderTarget(),message->mc.execute(()->{
                try{check(Files.size(root.resolve("screenshots/canopy-backpack-menu.png"))>0,"Missing menu capture");report.addProperty("nativeMenuCapture","screenshots/canopy-backpack-menu.png");captureDone=true;}catch(Exception failure){captureError=failure.toString();}
            }));advance("menu-capture");
        }else if(stage.equals("menu-capture") && captureDone && mc.screen instanceof BackpackScreen screen){remove(screen);advance("removing");
        }else if(stage.equals("removing") && phase.equals("removed") && state.get("moduleSlot").getAsInt()>=0 && mc.screen instanceof BackpackScreen screen){
            check(!ParachuteState.deployed(mc.player),"Client retained removed menu source");clickInventory(screen,state.get("moduleSlot").getAsInt());advance("picked-module");
        }else if(stage.equals("picked-module") && mc.screen instanceof BackpackScreen screen && !screen.getMenu().getCarried().isEmpty() && tick-at>=3){
            click(screen,screen.getMenu().upgradeSlot.getFirst());advance("reinserting");
        }else if(stage.equals("reinserting") && phase.equals("reinstalled") && mc.screen instanceof BackpackScreen screen && screen.getMenu().getCarried().isEmpty()){
            close();advance("closed-menu");
        }else if(stage.equals("closed-menu") && mc.screen==null && phase.equals("reinstalled") && state.get("phaseTicks").getAsInt()>=20){
            check(!ParachuteState.deployed(mc.player),"Upgrade reinsertion auto-deployed canopy");pulse("key.parachutist.toggle",GLFW.GLFW_KEY_H);advance("reopening");
        }else if(stage.equals("reopening") && phase.equals("reopened") && ParachuteState.deployed(mc.player)){
            check(ItemStack.matches(decode(state,"canopy"),ParachuteState.equipped(mc.player)),"Reinserted menu payload differs");advance("reopen-settling");
        }else if(stage.equals("reopen-settling") && tick-at>=6 && state.get("phaseTicks").getAsInt()>=6){pulse("key.parachutist.toggle",GLFW.GLFW_KEY_H);advance("closing");
        }else if(stage.equals("closing") && phase.equals("closed") && !ParachuteState.deployed(mc.player)){
            pulse("key.travelersbackpack.inventory",GLFW.GLFW_KEY_B);advance("second-menu");
        }else if(stage.equals("second-menu") && mc.screen instanceof BackpackScreen screen && tick-at>=6){remove(screen);advance("second-removal");
        }else if(stage.equals("second-removal") && phase.equals("recovering") && state.get("moduleSlot").getAsInt()>=0 && mc.screen instanceof BackpackScreen){close();advance("inventory-open");
        }else if(stage.equals("inventory-open") && mc.screen==null){pulse("key.inventory",GLFW.GLFW_KEY_E);advance("inventory-ready");
        }else if(stage.equals("inventory-ready") && mc.screen instanceof InventoryScreen screen && tick-at>=3){
            clickInventory(screen,state.get("moduleSlot").getAsInt());advance("craft-picked");
        }else if(stage.equals("craft-picked") && mc.screen instanceof InventoryScreen screen && !screen.getMenu().getCarried().isEmpty() && tick-at>=3){click(screen,screen.getMenu().getSlot(1));advance("craft-inserted");
        }else if(stage.equals("craft-inserted") && mc.screen instanceof InventoryScreen screen && screen.getMenu().getCarried().isEmpty() && !screen.getMenu().getSlot(0).getItem().isEmpty() && tick-at>=3){
            check(screen.getMenu().getSlot(0) instanceof net.minecraft.world.inventory.ResultSlot && ItemStack.matches(screen.getMenu().getSlot(0).getItem(),decode(state,"blank")),"Native inventory recovery result differs");click(screen,screen.getMenu().getSlot(0));advance("blank-picked");
        }else if(stage.equals("blank-picked") && mc.screen instanceof InventoryScreen screen && ItemStack.matches(screen.getMenu().getCarried(),decode(state,"blank")) && tick-at>=3){clickInventory(screen,12);advance("blank-stored");
        }else if(stage.equals("blank-stored") && mc.screen instanceof InventoryScreen screen && screen.getMenu().getCarried().isEmpty() && tick-at>=3){
            check(ItemStack.matches(screen.getMenu().getSlot(1).getItem(),decode(state,"assembly")),"Native inventory canopy remainder differs");click(screen,screen.getMenu().getSlot(1));advance("assembly-picked");
        }else if(stage.equals("assembly-picked") && mc.screen instanceof InventoryScreen screen && ItemStack.matches(screen.getMenu().getCarried(),decode(state,"assembly")) && tick-at>=3){clickInventory(screen,13);advance("assembly-stored");
        }else if(stage.equals("assembly-stored") && mc.screen instanceof InventoryScreen screen && screen.getMenu().getCarried().isEmpty() && phase.equals("recovered")){close();advance("recovery-closed");
        }else if(stage.equals("recovery-closed") && mc.screen==null && phase.equals("recovered")){check(ParachuteState.equipped(mc.player).isEmpty(),"Loose assembly unexpectedly grants a client source");pulse("key.parachutist.toggle",GLFW.GLFW_KEY_H);advance("refusal");
        }else if(stage.equals("refusal") && phase.equals("recovered") && tick-at>=12){check(!ParachuteState.deployed(mc.player) && ParachuteState.equipped(mc.player).isEmpty(),"Loose assembly activated after H");request("inspect-menu-refusal");advance("inspecting-refusal");
        }else if(stage.equals("inspecting-refusal") && phase.equals("case-complete") && !ParachuteState.deployed(mc.player)){request("finish");advance("finishing");}
        return false;
    }
    private void advance(String value){stage=value;at=tick;}
    private void pulse(String mapping,int code){
        check(mc.screen==null,"Keyboard callback requires game owner");
        var key=java.util.Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals(mapping)).findFirst().orElseThrow();check(key.getKey().getValue()==code,"Unexpected native key: "+mapping);
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),code,0,GLFW.GLFW_PRESS,0);mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),code,0,GLFW.GLFW_RELEASE,0);
        input("KeyboardHandler.keyPress",mapping);
    }
    private void close(){check(mc.screen!=null && mc.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0),"Native screen did not accept Escape");input("Screen.keyPressed","Escape");}
    private void remove(BackpackScreen screen){
        var widgets=screen.children().stream().filter(x->x instanceof UpgradeWidgetBase<?>).map(x->(UpgradeWidgetBase<?>)x).toList();check(widgets.size()==1,"Native upgrade removal widget missing/ambiguous");
        var bounds=widgets.getFirst().getWidgetSizeAndPos();click(screen,bounds[0]+8,bounds[1]+8);input("native upgrade widget","remove");
    }
    private void clickInventory(AbstractContainerScreen<?> screen,int index){
        var slots=screen.getMenu().slots.stream().filter(s->s.container==mc.player.getInventory() && s.getContainerSlot()==index).toList();check(slots.size()==1,"Native player inventory slot missing/ambiguous: "+index);click(screen,slots.getFirst());
    }
    private void click(AbstractContainerScreen<?> screen,Slot slot){click(screen,screen.getGuiLeft()+slot.x+8,screen.getGuiTop()+slot.y+8);input("Screen.mouseClicked slot",Integer.toString(slot.index));}
    private void click(AbstractContainerScreen<?> screen,double x,double y){check(mc.screen==screen,"Click owner changed");check(screen.mouseClicked(x,y,0),"Native screen refused click");screen.mouseReleased(x,y,0);}
    private ItemStack decode(JsonObject state,String key){return ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),state.get(key)).getOrThrow();}
    private void input(String source,String action){var row=new JsonObject();row.addProperty("tick",tick);row.addProperty("source",source);row.addProperty("action",action);inputs.add(row);}
    private void request(String operation)throws Exception{var out=new JsonObject();out.addProperty("sequence",++sequence);out.add("nonce",com.google.gson.JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject().get("nonce"));out.addProperty("operation",operation);out.addProperty("case",operation.equals("finish")?"complete":"backpack-menu");var pending=root.resolve("canopy-command.pending");Files.writeString(pending,out.toString());Files.move(pending,root.resolve("canopy-command.json"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
