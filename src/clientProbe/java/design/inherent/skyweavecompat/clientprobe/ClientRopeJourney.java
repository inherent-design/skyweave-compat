/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import dev.simulated_team.simulated.content.blocks.rope.strand.client.ClientLevelRopeManager;
import dev.simulated_team.simulated.content.blocks.rope.strand.client.ZiplineClientManager;
import java.nio.file.*;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;

/** Original hover/input rider; reads native controller/strand identity without assigning them. */
final class ClientRopeJourney {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonArray samples=new JsonArray(),inputs=new JsonArray();
    private final java.lang.reflect.Field rope;
    private final java.lang.reflect.Method mouse;
    private boolean started,jumped,pressed,dismounted,finished;
    private int sequence,ticks,mouseHeld,jumpHeld,shiftHeld,rideTicks;

    ClientRopeJourney(Path root,JsonObject report)throws Exception{
        this.root=root;
        var type=Class.forName("dev.matejhozlar.climbableropes.client.ride.StrandClimbController");rope=type.getDeclaredField("climbingRope");rope.setAccessible(true);
        mouse=MouseHandler.class.getDeclaredMethod("onPress",long.class,int.class,int.class,int.class);mouse.setAccessible(true);
        report.add("ropeSamples",samples);report.add("ropeInputs",inputs);report.addProperty("ropeScope","Original native Space flight start, hover/Use attach, Shift dismount; actual controller and native strand identity. No hardware/controller/flight/rope state writes. Observation baseline, not a repaired rope policy.");
    }
    boolean tick()throws Exception{
        check(++ticks<700,"Native rope client deadline exceeded");
        if(jumpHeld>0 && --jumpHeld==0)key(GLFW.GLFW_KEY_SPACE,GLFW.GLFW_RELEASE);
        if(mouseHeld>0 && --mouseHeld==0)mouse(GLFW.GLFW_RELEASE);
        if(shiftHeld>0 && --shiftHeld==0)key(GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_RELEASE);
        var path=root.resolve("rope-state.json");if(!Files.isRegularFile(path))return false;
        var state=JsonParser.parseString(Files.readString(path)).getAsJsonObject();check(!state.has("error"),"Rope server failed: "+state);
        String phase=state.get("phase").getAsString();
        check(!phase.equals("detached") || dismounted,"Native rope ride ended before the requested Shift dismount");
        if(phase.equals("ready") && !started){started=true;send("start");return false;}
        if(!started)return false;
        UUID expected=UUID.fromString(state.get("ropeUuid").getAsString());UUID actual=(UUID)rope.get(null);
        var manager=ClientLevelRopeManager.getOrCreate(mc.level);var strand=manager.getStrand(expected);
        boolean riding=expected.equals(actual) && strand!=null && expected.equals(strand.getUuid());
        if(riding)rideTicks++;
        var row=new JsonObject();row.addProperty("actorTick",mc.player.tickCount);row.addProperty("phase",phase);row.addProperty("expectedRope",expected.toString());row.addProperty("actualRope",actual==null?"":actual.toString());row.addProperty("strandPresent",strand!=null);row.addProperty("hoverRope",ZiplineClientManager.hoveringRope==null?"":ZiplineClientManager.hoveringRope.toString());row.addProperty("riding",riding);row.addProperty("rideTicks",rideTicks);row.addProperty("wingFlying",WingsuitState.flying(mc.player));row.addProperty("fallFlying",mc.player.isFallFlying());row.addProperty("onClimbable",mc.player.onClimbable());row.addProperty("suitDamage",WingsuitState.equipped(mc.player).getDamageValue());row.addProperty("x",mc.player.getX());row.addProperty("y",mc.player.getY());row.addProperty("z",mc.player.getZ());check(samples.size()<1000,"Rope sample bound exceeded");samples.add(row);
        if(phase.equals("flight") && !jumped && state.get("nativeStartReady").getAsBoolean() && WingsuitState.canFly(mc.player)){
            check(mc.player.getY()>110 && !mc.player.onGround(),"Native wing start precondition differs");jumped=true;key(GLFW.GLFW_KEY_SPACE,GLFW.GLFW_PRESS);jumpHeld=3;
        }
        if(!pressed && jumped && jumpHeld==0 && !mc.options.keyJump.isDown() && WingsuitState.flying(mc.player) && strand!=null && expected.equals(ZiplineClientManager.hoveringRope)){
            check(mc.player.getMainHandItem().isEmpty(),"Native empty-hand rope admission differs");pressed=true;mouse(GLFW.GLFW_PRESS);mouseHeld=3;
        }
        if(riding && rideTicks>=65 && state.get("rideTicks").getAsInt()>=65 && !dismounted){dismounted=true;key(GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_PRESS);shiftHeld=3;}
        if(dismounted && actual==null && state.get("packetStops").getAsInt()==1 && mouseHeld==0 && shiftHeld==0 && jumpHeld==0 && !finished){finished=true;send("finish");}
        if(phase.equals("complete")){
            var server=JsonParser.parseString(Files.readString(root.resolve("rope-server-trace.json"))).getAsJsonObject();check(server.get("passed").getAsBoolean() && started && jumped && pressed && dismounted && finished && rideTicks>=65,"Incomplete original native rope journey");return true;
        }
        return false;
    }
    private void key(int key,int action){check(mc.screen==null && mc.isWindowActive(),"Native rope keyboard input lost active game");mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),key,0,action,0);input(key==GLFW.GLFW_KEY_SPACE?"Space/wing-start":"Shift/native-dismount",action);}
    private void mouse(int action)throws Exception{check(mc.screen==null && mc.isWindowActive() && mc.mouseHandler.isMouseGrabbed(),"Native rope Use lost active captured game");mouse.invoke(mc.mouseHandler,mc.getWindow().getWindow(),GLFW.GLFW_MOUSE_BUTTON_RIGHT,action,0);input("MouseHandler.onPress/rope-Use",action);}
    private void input(String kind,int action){var row=new JsonObject();row.addProperty("source",kind);row.addProperty("action",action);row.addProperty("actorTick",mc.player.tickCount);inputs.add(row);}
    private void send(String operation)throws Exception{var row=new JsonObject();row.addProperty("operation",operation);row.addProperty("sequence",++sequence);var p=root.resolve("rope-command.json");Files.writeString(root.resolve("rope-command.json.tmp"),row.toString());Files.move(root.resolve("rope-command.json.tmp"),p,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
