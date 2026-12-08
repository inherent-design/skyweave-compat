/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.ParachuteState;
import com.google.gson.*;
import java.nio.file.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.glfw.GLFW;

/** Real native keyboard toggle and TCP replication; file requests arrange fixture equipment only. */
final class ClientCanopySessionProbe {
    private static final List<String> CASES = List.of("rig", "backpack", "both", "backpack-bound");
    private static final List<String> ACTION_CASES = List.of("rig-use", "backpack-use", "rig-sneak-use", "closed-rig-sneak-use", "wing-use");
    private static final List<String> USE_CASES = List.of("wing-bow", "rig-apple", "backpack-apple", "rig-bow", "backpack-bow");
    private static final List<String> CLIMB_CASES = List.of("rig-ladder", "backpack-ladder", "exhausted-rig-ladder");
    private static final List<String> LIFECYCLE_CASES = List.of("rig-dimension", "backpack-dimension", "rig-death", "backpack-death");
    private static final List<String> RECONNECT_CASES = List.of("rig-reconnect", "backpack-reconnect");
    private boolean lifecycle,reconnect;
    private ClientCanopyUpgradeMenu upgradeMenu;
    private ClientCanopyPresentation presentation;
    private ClientCanopyEntityUse entityUse;
    private ClientCanopyGrapple grappleCanopy;
    private ClientCanopyLanding grappleLanding;
    private ClientCanopyInstruments instruments;
    private ClientCanopyTrackingViewer canopyViewer;
    private ClientCanopyTrackingTransitions trackingTransitions;
    private net.minecraft.client.player.LocalPlayer lifecycleOld;
    private net.minecraft.client.multiplayer.ClientLevel lifecycleLevel;
    private net.minecraft.client.multiplayer.ClientPacketListener lifecycleConnection;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject report = new JsonObject();
    private final JsonArray samples = new JsonArray();
    private JsonObject marker;
    private boolean connected, focusSelected, stopped, capture;
    private boolean actions, unboundChecked, ongoing;
    private boolean transitionUse;
    private boolean climbing;
    private int movementCode, movementTicks;
    private int ticks, sequence, caseIndex, frames, keyHeld, stageAt, captureRequests, captureFinished;
    private int heldCode, mouseHeld;
    private java.lang.reflect.Method mousePress;
    private final JsonArray inputs = new JsonArray();
    private String stage = "await-title";
    private ItemStack opened = ItemStack.EMPTY;
    private KeyMapping toggle;

    ClientCanopySessionProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            check(marker.get("owner").getAsString().equals("skyweave-canopy-session") && marker.get("canopySession").getAsBoolean(), "Wrong canopy client root");
            actions = marker.has("canopyActions") && marker.get("canopyActions").getAsBoolean();
            ongoing = marker.has("canopyOngoingUse") && marker.get("canopyOngoingUse").getAsBoolean();
            transitionUse = marker.has("canopyUseTransitions") && marker.get("canopyUseTransitions").getAsBoolean();
            reconnect=marker.has("canopyReconnect") && marker.get("canopyReconnect").getAsBoolean();
            lifecycle = marker.has("canopyLifecycle") && marker.get("canopyLifecycle").getAsBoolean();
            if(marker.has("canopyInstruments") && marker.get("canopyInstruments").getAsBoolean())instruments=new ClientCanopyInstruments(root,report,inputs,marker);
            if(marker.has("canopyLanding") && !marker.get("canopyLanding").isJsonNull())grappleLanding=new ClientCanopyLanding(root,report,inputs,marker);
            else if(marker.has("canopyGrapple") && !marker.get("canopyGrapple").isJsonNull())grappleCanopy=new ClientCanopyGrapple(root,report,inputs,marker);
            if(marker.has("canopyEntityUse") && marker.get("canopyEntityUse").getAsBoolean())entityUse=new ClientCanopyEntityUse(root,report,inputs,marker);
            if(marker.has("canopyUpgradeMenu") && marker.get("canopyUpgradeMenu").getAsBoolean())upgradeMenu=new ClientCanopyUpgradeMenu(root,report,inputs);
            if(marker.has("canopyTrackingRole") && marker.get("canopyTrackingRole").getAsString().equals("viewer"))canopyViewer=new ClientCanopyTrackingViewer(root,report,inputs,marker);
            else if(marker.has("canopyTrackingTransitions") && marker.get("canopyTrackingTransitions").getAsBoolean())trackingTransitions=new ClientCanopyTrackingTransitions(root,report,inputs,marker);
            else if(marker.has("canopyPresentation") && marker.get("canopyPresentation").getAsBoolean())presentation=new ClientCanopyPresentation(root,report,inputs,marker);
            climbing = marker.has("canopyClimbing") && marker.get("canopyClimbing").getAsBoolean();
            for (var id : List.of("skyweave_compat", "parachutist", "travelersbackpack")) {
                var path = net.neoforged.fml.ModList.get().getModFileById(id).getFile().getFilePath();
                check(hash(path).equals(marker.getAsJsonObject("inputs").getAsJsonObject(id).get("sha256").getAsString()), "Actual client archive differs: " + id);
            }
            if(marker.has("canopyPlaying"))ClientCanopyPlaying.timing(report);
            else check(!net.neoforged.fml.ModList.get().isLoaded("dynamic_fps"), "This explicit minimum control requires Dynamic FPS absent");
            if (upgradeMenu == null) report.addProperty("scope", "Original native KeyboardHandler deployment/retraction with actual TCP source replication and source withdrawal; fixture equipment, teleport, camera, and file setup only. No physical hardware, real menu/disk, shared Use, remote viewer, shaders, or full E0 claim");
            if (actions) {
                report.addProperty("scope", "Native KeyMapping rebind to J, H rejection, original keyboard/MouseHandler callbacks and TCP block placement/debit; SneakUse and wing/canopy policy. Fixture equipment/wall/teleport only; no hardware, Controls-screen interaction, menu, grapple, remote viewer or whole-cohort claim");
                mousePress = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class); mousePress.setAccessible(true);
                report.add("inputs", inputs);
            }
            if (ongoing) report.addProperty("scope", "Original mouse apple Use then Jump wing entry with Use held; actual client/server item state, count and hunger. Fixture hunger/equipment/teleport only, no hardware, hook or whole-cohort claim");
            if (transitionUse) report.addProperty("scope", "Original H and mouse Use/release; preflight charged bow must retire in wing flight, while rig/backpack canopy apple and charged-bow effects remain native. TCP, explicit fixture equipment/hunger/ammo/teleport; no hardware, within-tick release, hit/damage, rendered-actor or whole-cohort claim");
            if (climbing) report.addProperty("scope", "Original H native deployment/descent into a real ladder, forward climb/strafe exit and fresh-H reentry over TCP; rig/backpack/exhausted-rig sources. Fixture equipment/ladder/teleport only; no hardware, custom ropes, actor presentation, shader or whole-cohort claim");
            if(lifecycle) {report.add("inputs",inputs);report.addProperty("scope","Actual TCP original H deployment; native dimension/automatic-respawn actor replacement and source retirement, twenty closed server ticks, fresh-H exact-payload reentry. Fixture equipment, keepInventory and native transition initiation only; no portal-block/reconnect/fresh-JVM/default death-drop/remote-render/full-E0 claim.");}
            if(reconnect)report.addProperty("scope","Original H with actual TCP native logout/login on the same client/server JVMs; new client level/player/connection, exact loaded source, retired tracked payload, twenty closed ticks and fresh-H same-payload reentry. Network close initiation only, no synchronous ClientTick world disconnect, fresh-JVM, hardware, remote rendering or full-E0 claim.");
        } catch (Exception e) { throw new IllegalStateException("Refusing unmarked canopy client", e); }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || stopped) return;
            frames++;
            if (capture) {
                capture = false;
                String name = "canopy-" + modes().get(caseIndex) + (stage.equals("reopened") ? "-reopened" : "") + ".png";
                captureRequests++;
                Screenshot.grab(root.toFile(), name, mc.getMainRenderTarget(), message -> mc.execute(() -> {
                    try { check(Files.size(root.resolve("screenshots").resolve(name)) > 0, "Native screenshot not retained"); }
                    catch (Exception failure) { fail(failure.toString()); return; }
                    captureFinished++;
                    var out = new JsonObject(); out.addProperty("file", "screenshots/" + name); out.addProperty("message", message.getString());
                    report.add("capture-" + name, out);
                }));
            }
        });
    }
    private void tick() {
        if (stopped) return;
        try {
            check(++ticks < (marker.has("canopyTrackingRole")?7200:4000), "Canopy client lifetime exceeded");
            check(!(mc.screen instanceof DisconnectedScreen) || reconnect && stage.equals("disconnecting"), "Native connection ended before canopy completion; inspect native disconnect reason");
            if (Files.exists(root.resolve("canopy-stop-requested"))) { fail("Caller stopped the owned canopy fixture"); return; }
            if (!connected && mc.screen instanceof TitleScreen title) {
                var ready = new JsonObject(); ready.addProperty("pid", ProcessHandle.current().pid()); ready.addProperty("root", root.toRealPath().toString());
                Files.writeString(root.resolve("wingsuit-initial-ready.json"), ready.toString());
                Path admission = root.resolve("wingsuit-initial-focus.json");
                if (!Files.isRegularFile(admission)) return;
                check(Files.size(admission) < 2048, "Focus admission bound exceeded");
                var value = JsonParser.parseString(Files.readString(admission)).getAsJsonObject();
                check(value.get("pid").getAsLong() == ProcessHandle.current().pid()
                        && Path.of(value.get("root").getAsString()).toRealPath().equals(root.toRealPath()), "Focus admission belongs to another root/process");
                if (!focusSelected) { GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focusSelected = true; return; }
                if (!mc.isWindowActive()) return;
                connected = true; stage = "joining";
                var address = "127.0.0.1:" + marker.get("tcpPort").getAsInt();
                ConnectScreen.startConnecting(title, mc, ServerAddress.parseString(address), new ServerData("Owned canopy fixture", address, ServerData.Type.OTHER), false, null);
                return;
            }
            if(canopyViewer!=null && mc.player!=null && mc.level!=null && mc.screen==null) {
                if(canopyViewer.tick()){report.addProperty("passed",true);stop();canopyViewer.publishDone();}return;
            }
            var stateFile = root.resolve("canopy-state.json"); if (!Files.isRegularFile(stateFile)) return;
            var state = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
            var serverReport = JsonParser.parseString(Files.readString(root.resolve("wingsuit-server-trace.json"))).getAsJsonObject();
            check(!serverReport.has("error"), "Server canopy fixture failed: " + serverReport.get("error"));
            if(reconnect && stage.equals("disconnecting") && mc.screen instanceof DisconnectedScreen && mc.level==null && mc.player==null
                    && state.get("phase").getAsString().equals("await-reconnect")) {
                check(mc.isWindowActive(),"Reconnect lost its owned window");
                var address="127.0.0.1:"+marker.get("tcpPort").getAsInt();
                ConnectScreen.startConnecting(new TitleScreen(),mc,ServerAddress.parseString(address),new ServerData("Owned canopy reconnect",address,ServerData.Type.OTHER),false,null);
                stage="transitioning";return;
            }
            if (stage.equals("finishing")) {
                var terminal = root.resolve("wingsuit-server-trace.json");
                var value = JsonParser.parseString(Files.readString(terminal)).getAsJsonObject();
                if (value.has("error")) throw new AssertionError(value.get("error"));
                if (value.has("passed") && value.get("passed").getAsBoolean() && captureRequests == (lifecycle ? modes().size()*2 : actions ? modes().size() : 6) && captureFinished == captureRequests) { report.addProperty("passed", true); stop(); }
                return;
            }
            if(instruments!=null && mc.player!=null && mc.level!=null) {if(instruments.tick(state,ticks))stop();return;}
            if(grappleLanding!=null && mc.player!=null && mc.level!=null) {if(grappleLanding.tick(state,ticks))stop();return;}
            if(grappleCanopy!=null && mc.player!=null && mc.level!=null) {if(grappleCanopy.tick(state,ticks))stop();return;}
            if(entityUse!=null && mc.player!=null && mc.level!=null) {if(entityUse.tick(state,ticks))stop();return;}
            if(trackingTransitions!=null && mc.player!=null && mc.level!=null) {if(trackingTransitions.tick(state,ticks))stop();return;}
            if(presentation!=null && mc.player!=null && mc.level!=null) {if(presentation.tick(state,ticks))stop();return;}
            if(upgradeMenu!=null && mc.player!=null && mc.level!=null) {
                if(upgradeMenu.tick(state,ticks))stop();
                return;
            }
            if (mc.player == null || mc.level == null || mc.screen != null) return;
            check(mc.isWindowActive() && GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE,
                    "Owned canopy window lost focus before gameplay input");
            if (keyHeld > 0 && --keyHeld == 0) key(heldCode, GLFW.GLFW_RELEASE);
            if (mouseHeld > 0 && --mouseHeld == 0) mouse(GLFW.GLFW_RELEASE);
            if (movementTicks > 0 && --movementTicks == 0) { key(movementCode, GLFW.GLFW_RELEASE); movementCode = 0; }
            if (toggle == null) {
                toggle = java.util.Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.parachutist.toggle")).findFirst().orElseThrow();
                check(toggle.getKey().getValue() == GLFW.GLFW_KEY_H, "This profile expects native deployment H");
                check(mc.getConnection().hasChannel(design.inherent.skyweavecompat.parachutist.CanopySourcePacket.TYPE), "Actual source channel missing");
                report.addProperty("actualDeploymentKey", toggle.saveString());
                if (actions && !transitionUse && !climbing) {
                    toggle.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_J));
                    KeyMapping.resetMapping(); report.addProperty("reboundDeploymentKey", toggle.saveString());
                }
                if (actions) check(mc.options.keyUse.getKey().getValue() == GLFW.GLFW_MOUSE_BUTTON_RIGHT, "Action fixture requires native right mouse Use");
                mc.options.setCameraType(actions ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK); // Explicit camera setup, not a tested F5 action.
            }
            if (stage.equals("joining") && state.get("phase").getAsString().equals("joined")) { request("begin"); stage = "ready"; return; }
            if (state.get("sequence").getAsInt() != sequence) return;
            if(lifecycle) {lifecycleTick(state);return;}
            if (actions) { actionTick(state); return; }
            String serverPhase = state.get("phase").getAsString();
            if (stage.equals("ready") && serverPhase.equals("ready") && mc.player.fallDistance > .05f && frames > 5
                    && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())) {
                press(); stage = "opening"; stageAt = ticks;
            } else if (stage.equals("opening") && serverPhase.equals("opened") && ParachuteState.deployed(mc.player)) {
                opened = expected(state); check(!opened.isEmpty() && ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Selected source was not actually replicated to client");
                check(ParachuteState.fullyOpen(mc.player) && !mc.player.isFallFlying(), "Client canopy did not immediately replace wing state");
                stage = "opened"; stageAt = ticks; capture = true;
            } else if (stage.equals("opened") && ticks - stageAt > 12) {
                check(ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Open client source changed");
                if (CASES.get(caseIndex).equals("both")) { request("withdraw"); stage = "closing-loss"; }
                else if (CASES.get(caseIndex).equals("backpack-bound")) { request("add-rig"); stage = "adding-rig"; }
                else { press(); stage = "closing"; }
            } else if (stage.equals("adding-rig") && serverPhase.equals("rig-added") && state.get("phaseTicks").getAsInt() > 10) {
                check(ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Adding rig changed already-bound client source");
                request("withdraw"); stage = "closing-loss";
            } else if (stage.equals("closing-loss") && serverPhase.equals("retracted") && state.get("phaseTicks").getAsInt() > 20) {
                check(!ParachuteState.deployed(mc.player), "Client retained lost source or automatically failed over");
                press(); stage = "reopening";
            } else if (stage.equals("reopening") && serverPhase.equals("reopened") && ParachuteState.deployed(mc.player)) {
                var replacement = expected(state);
                check(!ItemStack.matches(opened, replacement) && ItemStack.matches(replacement, ParachuteState.equipped(mc.player)), "Fresh press did not replicate the newly selected source");
                opened = replacement; stage = "reopened"; stageAt = ticks; capture = true;
            } else if (stage.equals("reopened") && ticks - stageAt > 12) { press(); stage = "closing"; }
            else if (stage.equals("closing") && serverPhase.equals("case-complete") && !ParachuteState.deployed(mc.player)) {
                if (++caseIndex < CASES.size()) { request("begin"); stage = "ready"; }
                else { request("finish"); stage = "finishing"; }
            }
            var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("case", state.get("case").getAsString()); row.addProperty("stage", stage);
            row.addProperty("serverPhase", serverPhase); row.addProperty("clientOpen", ParachuteState.deployed(mc.player));
            check(samples.size() < 2000, "Client canopy journal bound exceeded"); samples.add(row);
        } catch (Throwable failure) { failure.printStackTrace(); fail(failure.toString()); }
    }
    private ItemStack expected(JsonObject state) {
        return ItemStack.OPTIONAL_CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, mc.player.registryAccess()), state.get("canopy")).getOrThrow();
    }
    private List<String> modes() { return lifecycle ? reconnect?RECONNECT_CASES:LIFECYCLE_CASES : climbing ? CLIMB_CASES : transitionUse ? USE_CASES : ongoing ? List.of("wing-ongoing-use") : actions ? ACTION_CASES : CASES; }
    private void lifecycleTick(JsonObject state) throws Exception {
        String phase=state.get("phase").getAsString(),mode=modes().get(caseIndex);
        var row=new JsonObject();row.addProperty("tick",ticks);row.addProperty("stage",stage);row.addProperty("serverPhase",phase);row.addProperty("case",mode);
        row.addProperty("dimension",mc.level.dimension().location().toString());row.addProperty("clientOpen",ParachuteState.deployed(mc.player));row.addProperty("trackedPayloadEmpty",((design.inherent.skyweavecompat.parachutist.CanopySources.Owner)mc.player).skyweave$trackedCanopy().isEmpty());
        check(samples.size()<2000,"Lifecycle client journal bound exceeded");samples.add(row);
        if(stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance>.05f && state.get("fallDistance").getAsFloat()>.05f
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())) {
            press();stage="opening";
        } else if(stage.equals("opening") && phase.equals("opened") && ParachuteState.deployed(mc.player)) {
            opened=expected(state);check(!opened.isEmpty() && ItemStack.matches(opened,ParachuteState.equipped(mc.player)),"Initial lifecycle source not replicated");stage="opened";stageAt=ticks;capture=true;
        } else if(stage.equals("opened") && ticks-stageAt>12 && captureFinished==captureRequests) {
            lifecycleOld=mc.player;lifecycleLevel=mc.level;lifecycleConnection=mc.getConnection();request("transition");stage=reconnect?"disconnecting-prepare":"transitioning";
        } else if(stage.equals("disconnecting-prepare") && phase.equals("disconnecting-ready")) {
            // Close only the native network connection; normal outer-loop handling owns level teardown.
            mc.getConnection().getConnection().disconnect(net.minecraft.network.chat.Component.literal("Owned canopy reconnect"));stage="disconnecting";
        } else if(stage.equals("transitioning") && phase.equals("lifecycle-closed") && mc.player.isAlive()
                && mc.level.dimension().location().toString().equals(state.get("dimension").getAsString())
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())) {
            check((reconnect?mc.getConnection()!=lifecycleConnection:mc.getConnection()==lifecycleConnection) && mc.player!=lifecycleOld,"Native lifecycle actor/connection replacement differs");
            check(mode.endsWith("dimension") || reconnect?mc.level!=lifecycleLevel:mc.level==lifecycleLevel,"Native client level replacement differs");
            check(!ParachuteState.deployed(mc.player) && ((design.inherent.skyweavecompat.parachutist.CanopySources.Owner)mc.player).skyweave$trackedCanopy().isEmpty(),"Client retained retired lifecycle state/payload");
            if(mc.player.fallDistance>.05f && state.get("fallDistance").getAsFloat()>.05f) {press();stage="reopening";}
        } else if(stage.equals("reopening") && phase.equals("reopened") && ParachuteState.deployed(mc.player)) {
            check(ItemStack.matches(opened,expected(state)) && ItemStack.matches(opened,ParachuteState.equipped(mc.player)),"Lifecycle reentry source/payload differs");stage="reopened";stageAt=ticks;capture=true;
        } else if(stage.equals("reopened") && ticks-stageAt>12 && captureFinished==captureRequests) {press();stage="closing";}
        else if(stage.equals("closing") && phase.equals("case-complete") && !ParachuteState.deployed(mc.player)) {
            if(++caseIndex<modes().size()){request("begin");stage="ready";}else{request("finish");stage="finishing";}
        }
    }
    private void actionTick(JsonObject state) throws Exception {
        String mode = modes().get(caseIndex), phase = state.get("phase").getAsString();
        var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("case", mode); row.addProperty("stage", stage); row.addProperty("serverPhase", phase);
        row.addProperty("clientCanopy", ParachuteState.deployed(mc.player)); row.addProperty("clientWing", com.diggydwarff.parachutist.WingsuitState.flying(mc.player)); row.addProperty("sneaking", mc.player.isShiftKeyDown());
        check(samples.size() < 2000, "Action journal bound exceeded"); samples.add(row);
        if (climbing) { row.addProperty("onClimbable", mc.player.onClimbable()); row.addProperty("y", mc.player.getY()); climbingTick(state); return; }
        if (transitionUse) { row.addProperty("usingItem", mc.player.isUsingItem()); row.addProperty("heldCount", mc.player.getMainHandItem().getCount()); row.addProperty("heldDamage", mc.player.getMainHandItem().getDamageValue()); transitionTick(state); return; }
        if (ongoing) { row.addProperty("usingItem", mc.player.isUsingItem()); row.addProperty("heldCount", mc.player.getMainHandItem().getCount()); ongoingTick(state); return; }
        if (stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance > .05f
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())) {
            if (!unboundChecked) { press(GLFW.GLFW_KEY_H); stage = "checking-unbound"; stageAt = ticks; }
            else if (mode.equals("wing-use")) { check(com.diggydwarff.parachutist.WingsuitState.canFly(mc.player), "Wing action start unavailable"); press(mc.options.keyJump.getKey().getValue()); stage = "wing-starting"; }
            else if (mode.equals("closed-rig-sneak-use")) { stage = "action-ready"; }
            else { press(); stage = "opening"; }
        } else if (stage.equals("checking-unbound") && ticks - stageAt >= 6) {
            check(!ParachuteState.deployed(mc.player) && !state.get("open").getAsBoolean() && state.get("nativeToggles").getAsInt() == 0, "Old H still deployed after native rebind");
            unboundChecked = true; stage = "ready";
        } else if (stage.equals("opening") && phase.equals("opened") && ParachuteState.deployed(mc.player)) {
            opened = expected(state); check(!opened.isEmpty() && ItemStack.matches(opened, ParachuteState.equipped(mc.player)) && ParachuteState.fullyOpen(mc.player), "Action source/config did not replicate");
            stage = "action-ready";
        } else if (stage.equals("wing-starting") && state.get("flying").getAsBoolean() && com.diggydwarff.parachutist.WingsuitState.flying(mc.player)) { stage = "action-ready"; }
        else if (stage.equals("action-ready")) {
            if (mode.contains("sneak")) { key(mc.options.keyShift.getKey().getValue(), GLFW.GLFW_PRESS); stage = "sneak-ready"; }
            else performUse(mode);
        } else if (stage.equals("sneak-ready") && mc.player.isShiftKeyDown() && state.get("sneaking").getAsBoolean()) { performUse(mode); }
        else if (stage.equals("using") && ticks - stageAt >= 8 && mouseHeld == 0) {
            check(!mc.options.keyUse.isDown(), "Use release did not reach native mapping");
            if (mode.contains("sneak")) key(mc.options.keyShift.getKey().getValue(), GLFW.GLFW_RELEASE);
            request("inspect-use"); stage = "inspecting-use";
        } else if (stage.equals("inspecting-use") && phase.equals("used")) {
            var hand = mode.equals("backpack-use") ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
            check(mc.player.getItemInHand(hand).getCount() == (mode.equals("wing-use") ? 64 : 63), "Client native torch count did not match accepted action");
            capture = true; stage = "use-capture"; stageAt = ticks;
        } else if (stage.equals("use-capture") && ticks - stageAt >= 6 && captureFinished == captureRequests) {
            if (ParachuteState.deployed(mc.player)) { press(); stage = "closing-action"; }
            else { request("complete-action"); stage = "action-completing"; }
        } else if (stage.equals("closing-action") && !ParachuteState.deployed(mc.player) && !state.get("open").getAsBoolean()) {
            request("complete-action"); stage = "action-completing";
        } else if (stage.equals("action-completing") && phase.equals("case-complete")) {
            if (++caseIndex < modes().size()) { request("begin"); stage = "ready"; }
            else { request("finish"); stage = "finishing"; }
        }
    }
    private void ongoingTick(JsonObject state) throws Exception {
        String phase = state.get("phase").getAsString();
        if (stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance > .05f
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())
                && mc.player.getMainHandItem().is(net.minecraft.world.item.Items.APPLE)) {
            check(!com.diggydwarff.parachutist.WingsuitState.flying(mc.player), "Apple Use must start before flight");
            // Hold through the native server barrier, not a separate client-clock deadline.
            // The owned session/focus guards still bound failure and shutdown.
            mouse(GLFW.GLFW_PRESS); stage = "preflight-using";
        } else if (stage.equals("preflight-using") && mc.player.isUsingItem() && state.get("usingItem").getAsBoolean()) {
            press(mc.options.keyJump.getKey().getValue()); stage = "entering-wing-use";
        } else if (stage.equals("entering-wing-use") && phase.equals("wing-entered") && com.diggydwarff.parachutist.WingsuitState.flying(mc.player)) {
            stage = "watching-wing-use";
        } else if (stage.equals("watching-wing-use") && phase.equals("used")) {
            check(mc.options.keyUse.isDown() && !mc.player.isUsingItem() && mc.player.getMainHandItem().getCount() == 2, "Wing use did not retire while original input remained held");
            mouse(GLFW.GLFW_RELEASE); mouseHeld = 0; capture = true; stage = "ongoing-capture"; stageAt = ticks;
        } else if (stage.equals("ongoing-capture") && ticks - stageAt >= 4 && captureFinished == captureRequests) {
            check(!mc.options.keyUse.isDown(), "Ongoing Use release missing"); request("complete-action"); stage = "ongoing-completing";
        } else if (stage.equals("ongoing-completing") && phase.equals("case-complete")) { caseIndex++; request("finish"); stage = "finishing"; }
    }
    private void transitionTick(JsonObject state) throws Exception {
        String mode = modes().get(caseIndex), phase = state.get("phase").getAsString();
        boolean wing = mode.startsWith("wing-"), bow = mode.endsWith("bow");
        if (stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance > .05f && state.get("fallDistance").getAsFloat() > .05f
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())
                && mc.player.getMainHandItem().is(bow ? net.minecraft.world.item.Items.BOW : net.minecraft.world.item.Items.APPLE)) {
            check(!com.diggydwarff.parachutist.WingsuitState.flying(mc.player), "Use started after wing entry");
            if (wing) { mouse(GLFW.GLFW_PRESS); stage = "charging-before-wing"; }
            else { press(); stage = "opening-for-use"; }
        } else if (stage.equals("opening-for-use") && phase.equals("opened") && ParachuteState.deployed(mc.player)) {
            opened = expected(state); check(!opened.isEmpty() && ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Use canopy source did not replicate");
            mouse(GLFW.GLFW_PRESS); stage = "canopy-using";
        } else if (stage.equals("charging-before-wing") && phase.equals("charged") && mc.player.isUsingItem()) {
            press(mc.options.keyJump.getKey().getValue()); stage = "charged-wing-entering";
        } else if (stage.equals("charged-wing-entering") && phase.equals("wing-entered") && com.diggydwarff.parachutist.WingsuitState.flying(mc.player)) {
            stage = "charged-wing-watching";
        } else if (stage.equals("canopy-using") && bow && phase.equals("charged")) {
            check(ParachuteState.deployed(mc.player) && mc.player.isUsingItem() && ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Charged release lost actual canopy/use");
            mouse(GLFW.GLFW_RELEASE); stage = "awaiting-native-shot";
        } else if ((stage.equals("canopy-using") || stage.equals("awaiting-native-shot") || stage.equals("charged-wing-watching")) && phase.equals("used")) {
            if (!stage.equals("awaiting-native-shot")) { check(mc.options.keyUse.isDown(), "Original Use was released before native barrier"); mouse(GLFW.GLFW_RELEASE); }
            stage = "use-result-sync";
        } else if (stage.equals("use-result-sync") && !mc.player.isUsingItem()
                && mc.player.getMainHandItem().getCount() == state.get("heldCount").getAsInt()
                && mc.player.getMainHandItem().getDamageValue() == state.get("heldDamage").getAsInt()
                && mc.player.getFoodData().getFoodLevel() == state.get("food").getAsInt()) {
            check(!mc.options.keyUse.isDown(), "Native release mapping is still held");
            capture = true; stage = "transition-capture"; stageAt = ticks;
        } else if (stage.equals("transition-capture") && ticks - stageAt >= 4 && captureFinished == captureRequests) {
            if (ParachuteState.deployed(mc.player)) { press(); stage = "closing-transition"; }
            else { request("complete-action"); stage = "transition-completing"; }
        } else if (stage.equals("closing-transition") && !ParachuteState.deployed(mc.player) && !state.get("open").getAsBoolean()) {
            request("complete-action"); stage = "transition-completing";
        } else if (stage.equals("transition-completing") && phase.equals("case-complete")) {
            if (++caseIndex < modes().size()) { request("begin"); stage = "ready"; }
            else { request("finish"); stage = "finishing"; }
        }
    }
    private void climbingTick(JsonObject state) throws Exception {
        String phase = state.get("phase").getAsString();
        if (stage.equals("ready") && phase.equals("ready") && mc.player.fallDistance > .05f && state.get("fallDistance").getAsFloat() > .05f
                && com.diggydwarff.parachutist.WingsuitState.equipped(mc.player).getHoverName().getString().equals(state.get("setupName").getAsString())) {
            check(!mc.player.onClimbable() && !state.get("onClimbable").getAsBoolean(), "Canopy must deploy before ladder contact");
            press(); stage = "opening-climb";
        } else if (stage.equals("opening-climb") && phase.equals("opened") && ParachuteState.deployed(mc.player)) {
            opened = expected(state); check(!opened.isEmpty() && ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Climb source did not replicate"); stage = "descending-to-ladder";
        } else if (stage.equals("descending-to-ladder") && phase.equals("climb-ready") && mc.player.onClimbable()) {
            check(!ParachuteState.deployed(mc.player), "Client retained canopy during ladder ownership");
            movementCode = mc.options.keyUp.getKey().getValue(); key(movementCode, GLFW.GLFW_PRESS); movementTicks = 12; stage = "climbing-up";
        } else if (stage.equals("climbing-up") && movementTicks == 0) {
            check(!mc.options.keyUp.isDown(), "Forward climb input remained held"); request("inspect-climb"); stage = "inspecting-climb";
        } else if (stage.equals("inspecting-climb") && phase.equals("walk-off")) {
            movementCode = mc.options.keyRight.getKey().getValue(); key(movementCode, GLFW.GLFW_PRESS); movementTicks = 40; stage = "exiting-ladder";
        } else if ((stage.equals("inspecting-climb") || stage.equals("exiting-ladder")) && phase.equals("freefall")) {
            if (movementCode != 0) { key(movementCode, GLFW.GLFW_RELEASE); movementCode = movementTicks = 0; }
            stage = "waiting-fresh-key";
        } else if (stage.equals("waiting-fresh-key") && state.get("phaseTicks").getAsInt() >= 20 && mc.player.fallDistance > .05f
                && !mc.player.onClimbable() && state.get("fallDistance").getAsFloat() > .05f) {
            check(!ParachuteState.deployed(mc.player) && !com.diggydwarff.parachutist.WingsuitState.flying(mc.player), "Movement resumed automatically after ladder exit");
            press(); stage = "reopening-climb";
        } else if (stage.equals("reopening-climb") && phase.equals("reopened") && ParachuteState.deployed(mc.player)) {
            check(ItemStack.matches(opened, expected(state)) && ItemStack.matches(opened, ParachuteState.equipped(mc.player)), "Fresh ladder reentry changed source payload");
            capture = true; stage = "climb-capture"; stageAt = ticks;
        } else if (stage.equals("climb-capture") && ticks - stageAt >= 4 && captureFinished == captureRequests) {
            check(movementCode == 0 && !mc.options.keyUp.isDown() && !mc.options.keyRight.isDown(), "Movement keys leaked from ladder control"); press(); stage = "closing-climb";
        } else if (stage.equals("closing-climb") && phase.equals("case-complete") && !ParachuteState.deployed(mc.player)) {
            if (++caseIndex < modes().size()) { request("begin"); stage = "ready"; }
            else { request("finish"); stage = "finishing"; }
        }
    }
    private void performUse(String mode) throws Exception {
        check(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && hit.getBlockPos().getX() == 0 && hit.getBlockPos().getZ() == 4
                && hit.getDirection() == net.minecraft.core.Direction.NORTH, "Actual native crosshair does not target owned wall: " + mc.hitResult);
        var hand = mode.equals("backpack-use") ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        check(mc.player.getItemInHand(hand).is(net.minecraft.world.item.Items.TORCH) && mc.player.getItemInHand(hand).getCount() == 64, "Native held torch setup differs");
        check(com.diggydwarff.parachutist.WingsuitState.flying(mc.player) == mode.equals("wing-use"), "Wrong effective movement at original Use input");
        mouse(GLFW.GLFW_PRESS); mouseHeld = 2; stage = "using"; stageAt = ticks;
    }
    private void mouse(int action) throws Exception {
        check(mc.screen == null && mc.isWindowActive() && mc.mouseHandler.isMouseGrabbed(), "Original Use callback lost its game/mouse owner");
        mousePress.invoke(mc.mouseHandler, mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT, action, mc.player.isShiftKeyDown() ? GLFW.GLFW_MOD_SHIFT : 0);
        var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("source", "MouseHandler.onPress/Use"); row.addProperty("action", action); inputs.add(row);
    }
    private void press() { press(toggle.getKey().getValue()); }
    private void press(int code) { key(code, GLFW.GLFW_PRESS); heldCode = code; keyHeld = 1; }
    private void key(int code, int action) {
        check(mc.player != null && mc.screen == null && mc.isWindowActive(), "Canopy input no longer has its game/window owner");
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), code, 0, action, 0);
        if (actions || lifecycle) { var row = new JsonObject(); row.addProperty("tick", ticks); row.addProperty("source", "KeyboardHandler.keyPress"); row.addProperty("key", code); row.addProperty("action", action); inputs.add(row); }
    }
    private void request(String operation) throws Exception {
        var value = new JsonObject(); value.addProperty("sequence", ++sequence); value.add("nonce", marker.get("nonce"));
        value.addProperty("operation", operation); value.addProperty("case", caseIndex < modes().size() ? modes().get(caseIndex) : "complete");
        var pending = root.resolve("canopy-command.pending"); Files.writeString(pending, value.toString());
        Files.move(pending, root.resolve("canopy-command.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private void fail(String error) { report.addProperty("error", error); stop(); }
    private void stop() {
        stopped = true; report.addProperty("captureRequests", captureRequests); report.addProperty("captureFinished", captureFinished); report.add("samples", samples); report.addProperty("frames", frames); report.addProperty("ticks", ticks);
        try { Files.writeString(root.resolve("wingsuit-client-result.json"), report.toString()); } catch (Exception e) { throw new IllegalStateException(e); }
        // Native shutdown runs from the outer loop after this tick, rather than disconnecting inside ClientTick.
        mc.stop();
    }
    private static String hash(Path path) throws Exception { return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
