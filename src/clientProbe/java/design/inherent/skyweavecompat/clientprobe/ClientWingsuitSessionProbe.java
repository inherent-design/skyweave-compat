/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import java.nio.file.*;
import java.security.MessageDigest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Native jump input and real player/packet flight; observation and fixture requests only. */
public final class ClientWingsuitSessionProbe {
    private static ClientWingsuitSessionProbe active;
    private final Minecraft mc = Minecraft.getInstance();
    private final Path root = FMLPaths.GAMEDIR.get();
    private final JsonObject report = new JsonObject();
    private final JsonArray samples = new JsonArray();
    private final JsonArray landings = new JsonArray();
    private final JsonArray focusStates = new JsonArray();
    private String previousFocusState;
    private JsonObject marker;
    private int ticks, sequence, completed, phaseTicks, jumpHeld, landingWait;
    private int worldFrames;
    private boolean opened, stopped, requested, focusRequested;
    private String mode = "none";
    private boolean climbing, forwardHeld, flightCorrection, earlyPacket, flightLifetime;
    private final java.util.Set<String> packetRequests = new java.util.HashSet<>();
    private final JsonArray packetOrderJournal = new JsonArray();
    private ClientInstrumentJourney instrumentJourney;
    private ClientWingsuitProgressionJourney progressionJourney;
    private ClientGrappleWingJourney grappleJourney;
    private ClientRopeJourney ropeJourney;
    private ClientWingsuitPresentation presentation;
    private ClientWingsuitTrackingViewer trackingViewer;
    private CreativeConfigReadback creativeConfigReadback;
    private boolean creativeConfigJoined;
    private boolean trackingPrimary;
    private java.util.List<String> modeNames;
    private final java.util.Set<String> jumped = new java.util.HashSet<>();

    ClientWingsuitSessionProbe() {
        try {
            marker = JsonParser.parseString(Files.readString(root.resolve("wingsuit-client-fixture.json"))).getAsJsonObject();
            String role=marker.has("trackingRole")?marker.get("trackingRole").getAsString():"none";
            check(java.util.List.of("none","primary","viewer").contains(role),"Unknown tracking role");trackingPrimary=role.equals("primary");
            boolean viewer=role.equals("viewer");
            climbing = marker.has("climbing") && marker.get("climbing").getAsBoolean();
            flightCorrection = marker.has("flightCorrection") && marker.get("flightCorrection").getAsBoolean();
            flightLifetime = marker.has("flightLifetime") && marker.get("flightLifetime").getAsBoolean();
            modeNames = climbing ? java.util.List.of("ladder-jump", "flight-into-ladder") : flightCorrection
                    ? java.util.List.of("never-flew", "severe-flight", "post-flight-walkoff", "corrected-after-flight", "exhausted-after-flight")
                    : java.util.List.of("never-flew", "severe-flight", "post-flight-walkoff", "exhausted-after-flight");
            earlyPacket = marker.has("flightEarlyPacket") && marker.get("flightEarlyPacket").getAsBoolean();
            boolean progression = marker.has("progression") && marker.get("progression").getAsBoolean();
            boolean instruments = marker.has("instruments") && marker.get("instruments").getAsBoolean();
            boolean rope = marker.has("ropeWing") && marker.get("ropeWing").getAsBoolean();
            if (rope) ropeJourney = new ClientRopeJourney(root,report);
            if (earlyPacket) { var modes = new java.util.ArrayList<>(modeNames); modes.add(1, "early-packet-flight"); modeNames = java.util.List.copyOf(modes); }
            if (flightLifetime) { var modes = new java.util.ArrayList<>(modeNames); modes.addAll(java.util.List.of("removed-after-flight", "replaced-after-flight", "native-stop-after-flight")); modeNames = java.util.List.copyOf(modes); }
            if(marker.has("grappleWing") && marker.get("grappleWing").getAsBoolean()){modeNames=java.util.List.of("wing-grapple-detach");grappleJourney=new ClientGrappleWingJourney(report,marker);}
            if (progression) progressionJourney = new ClientWingsuitProgressionJourney(root, report, marker.has("acquisition") && marker.get("acquisition").getAsBoolean(), marker.has("acquisitionReopen") && marker.get("acquisitionReopen").getAsBoolean());
            if (!climbing && !instruments && !rope && !progression) check(marker.get("flightCaseCount").getAsInt() == modeNames.size(), "Wrong current client flight roster");
            check(marker.get("owner").getAsString().equals("skyweave-wingsuit-session"), "Wrong client fixture owner");
            check(root.toRealPath().equals(Path.of(System.getProperty("neighbors.probe.wingsuitRoot")).toRealPath()), "Shared session root mismatch");
            check(mc.getUser().getName().equals(viewer?"E0WingViewer":"E0WingProbe"), "Unexpected disposable profile");
            for (var pair : java.util.Map.of("skyweave_compat", "productSha256", "parachutist", "providerSha256").entrySet()) {
                var file = ModList.get().getModFileById(pair.getKey()).getFile().getFilePath();
                check(hash(file).equals(marker.get(pair.getValue()).getAsString()), "Loaded archive mismatch: " + pair.getKey());
            }
            boolean protection = marker.has("safeLanding") && marker.get("safeLanding").getAsBoolean();
            check(!protection, "Custom safe landing is retired from the current candidate");
            report.addProperty("safeLanding", protection);
            report.add("marker", marker); report.add("samples", samples); report.add("landings", landings);
            report.add("focusStates", focusStates);
            report.addProperty("owoDebug", (Boolean)Class.forName("io.wispforest.owo.Owo").getField("DEBUG").get(null));
            var enabled = Class.forName("io.wispforest.owo.network.OwoHandshake").getDeclaredField("ENABLED");
            enabled.setAccessible(true); report.addProperty("owoHandshakeEnabled", enabled.getBoolean(null));
            check(enabled.getBoolean(null), "Native library handshake checks must be enabled");
            report.addProperty("scope", "Native client jump callback, actual player movement/start packets and independently journaled server fall; setup uses owned fixture requests, no fabricated movement or fall event");
            if (progression) report.addProperty("scope", marker.get("scope").getAsString());
            if (instruments) { instrumentJourney = new ClientInstrumentJourney(root, report); report.addProperty("scope", "Original registered instrument HUD tick state across actual native immediate death/respawn, separate level/Y/player identities; no HUD state writes, no clearance/cost or whole-E0 claim"); }
            if (Boolean.getBoolean("skyweave_compat.probe.instrumentGeometry")) report.addProperty("scope", marker.get("scope").getAsString());
            if (climbing) report.addProperty("scope", "Native jump while actually on a ladder, then native airborne start and movement into a ladder; observation only, not a repaired climbing policy");
            if(grappleJourney!=null)report.addProperty("scope",marker.get("scope").getAsString());
            if(ropeJourney!=null)report.addProperty("scope",marker.has("ropePlunger") && marker.get("ropePlunger").getAsBoolean()?"Native launcher projectile pair/empty-hand hover Use/Shift and actual plunger controller/entity identities; flight/wear baseline, not hardware, repaired policy or safe-landing proof":"Native static-rope hover/Use/Shift and actual controller/strand identity; flight/wear baseline observation, not a repaired rope policy or safe-landing proof");
            if(ropeJourney!=null && marker.has("ropeRestart") && marker.get("ropeRestart").getAsBoolean())report.addProperty("scope","Native original keyboard wing start, hover/Use rope attach, Jump detach and deliberate wing restart; actual client controller and server flight-command order. No direct controller/flight writes, hardware or full-E0 proof.");
            if(ropeJourney!=null && marker.has("ropeLanding") && !marker.get("ropeLanding").getAsString().isEmpty())report.addProperty("scope","Native pre-tick rope keyboard journey through actual supported landing, selected restart/stowed control, original client camera turn, final fall dispatch and replicated health. No direct flight/controller/damage writes or hardware/full-E0 proof.");
            if(ropeJourney!=null && marker.has("ropeZipline") && marker.get("ropeZipline").getAsBoolean())report.addProperty("scope","Native horizontal plunger launcher pair, tagged wrench hover/Use zipline and Shift release; actual controller/source, flight and wear. No hardware, moving-host, tracked rendering or whole-E0 claim.");
            if(ropeJourney!=null && marker.has("ropeCanopy") && !marker.get("ropeCanopy").getAsString().isEmpty())report.addProperty("scope",marker.get("scope").getAsString());
            if (ModList.get().isLoaded("dynamic_fps")) {
                var config = Class.forName("dynamic_fps.impl.config.DynamicFPSConfig");
                Object instance = config.getField("INSTANCE").get(null);
                check(!(Boolean)config.getMethod("enabled").invoke(instance), "Dynamic FPS is enabled");
                check((Boolean)Class.forName("dynamic_fps.impl.DynamicFPSMod").getMethod("isDisabled").invoke(null), "Dynamic FPS effective suppression remains active");
                report.addProperty("dynamicFps", "installed and natively disabled");
            } else report.addProperty("dynamicFps", "absent in explicit minimum cohort");
        } catch (Exception e) { throw new IllegalStateException("Refusing client outside owned session", e); }
        active = this; report.add("packetOrderJournal", packetOrderJournal);
        try {
            if(Boolean.getBoolean("skyweave_compat.probe.creativeConfigReadback") || Boolean.getBoolean("skyweave_compat.probe.creativeConfigTrace"))creativeConfigReadback=new CreativeConfigReadback(root,report,marker);
            if(marker.has("trackingRole") && marker.get("trackingRole").getAsString().equals("viewer"))trackingViewer=new ClientWingsuitTrackingViewer(root,report,marker);
            else if (marker.has("flightPresentation") && marker.get("flightPresentation").getAsBoolean()) presentation = new ClientWingsuitPresentation(root, report);
        }catch(Exception failure){throw new IllegalStateException("Refusing unmatched tracking viewer",failure);}
        if (earlyPacket) report.addProperty("packetOrderScope", "One explicit authenticated START_FALL_FLYING plus same-target position packet after original teleport handling; adversarial order, not native keyboard/physical input. Other cases retain original keyboard and movement.");
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                worldFrames++;
                if (presentation != null) presentation.afterFrame();
            }
        });
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre event) -> {
            if(stopped || ropeJourney==null)return;
            try {ropeJourney.beforeTick();}
            catch(Throwable failure){failure.printStackTrace();report.addProperty("passed",false);report.addProperty("error",failure.toString());stop();}
        });
    }

    private void tick(ClientTickEvent.Post event) {
        if (stopped || mc.getOverlay() != null) return;
        try {
            observeFocus();
            check(++ticks < (trackingViewer==null?2000:7200), "Client session tick bound exceeded");
            if (opened && mc.screen != null && mc.screen.getClass().getSimpleName().endsWith("DisconnectedScreen"))
                throw new AssertionError("Native connection refused: " + mc.screen.getNarrationMessage().getString());
            if (!opened && mc.screen instanceof TitleScreen) {
                Path ready = root.resolve("wingsuit-title-ready.json");
                if (!Files.exists(ready)) {
                    var value = new JsonObject(); value.addProperty("pid", ProcessHandle.current().pid());
                    value.addProperty("root", root.toRealPath().toString());
                    value.addProperty("windowFocused", mc.isWindowActive());
                    Files.writeString(ready, value.toString());
                }
                Path admission = root.resolve("wingsuit-initial-focus.json");
                if (!Files.isRegularFile(admission)) return;
                check(Files.size(admission) < 2048, "Initial focus admission bound exceeded");
                var request = JsonParser.parseString(Files.readString(admission)).getAsJsonObject();
                check(request.get("pid").getAsLong() == ProcessHandle.current().pid()
                        && Path.of(request.get("root").getAsString()).toRealPath().equals(root.toRealPath()),
                        "Initial focus admission targets another process/root");
                if (!focusRequested) {
                    // One explicit initial selection before the workload; never regain lost focus mid-scene.
                    GLFW.glfwFocusWindow(mc.getWindow().getWindow()); focusRequested = true;
                    report.addProperty("explicitInitialFixtureFocus", true); return;
                }
                if (!mc.isWindowActive()) return;
                opened = true; mc.options.pauseOnLostFocus = false;
                mc.options.renderDistance().set(3); mc.options.simulationDistance().set(3);
                mc.options.enableVsync().set(false); mc.options.framerateLimit().set(60);
                if (marker.has("tcpPort")) {
                    if(creativeConfigReadback!=null)creativeConfigReadback.capture("before_native_connect");
                    int port = marker.get("tcpPort").getAsInt(); check(port >= 1024 && port <= 65535, "Invalid loopback fixture port");
                    String address = "127.0.0.1:" + port;
                    ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                            new ServerData("Wingsuit fixture", address, ServerData.Type.OTHER), false, null);
                } else {
                    if(marker.has("acquisitionReopen") && marker.get("acquisitionReopen").getAsBoolean()) {
                        check(Files.isRegularFile(root.resolve("saves/wingsuit-session/level.dat")),"Copied acquisition world missing");
                        mc.createWorldOpenFlows().openWorld("wingsuit-session",()->report.addProperty("acquisitionReopenCancelled",true));return;
                    }
                    check(!Files.exists(root.resolve("saves/wingsuit-session")), "Fresh owned world required");
                    mc.createWorldOpenFlows().createFreshLevel("wingsuit-session",
                            new LevelSettings("Wingsuit session", GameType.SURVIVAL, false, Difficulty.PEACEFUL,
                                    true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                            registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                    .get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(), mc.screen);
                }
                return;
            }
            check(!report.has("acquisitionReopenCancelled"),"Native acquisition reopen was cancelled");
            if (mc.player == null || mc.level == null || worldFrames < 3) return;
            if(creativeConfigReadback!=null) {
                if(mc.screen!=null)return;
                if(!creativeConfigJoined)creativeConfigJoined=creativeConfigReadback.joined();
                if(Boolean.getBoolean("skyweave_compat.probe.creativeConfigReadback")) {
                    if(creativeConfigJoined){report.addProperty("passed",true);report.addProperty("scope","Native TCP login/config readback only; no flight/tracking gameplay acceptance");stop();}
                    return;
                }
                if(!creativeConfigJoined)return;
            }
            if(trackingViewer!=null){if(mc.screen!=null)return;if(trackingViewer.tick()){report.addProperty("passed",true);stop();trackingViewer.publishReady();}return;}
            // A native server failure must remain observable on a death or other GUI
            // screen; do not wait for the scene-wide tick bound after it is published.
            Path statePath = root.resolve("wingsuit-server-state.json");
            JsonObject state = Files.isRegularFile(statePath)
                    ? JsonParser.parseString(Files.readString(statePath)).getAsJsonObject() : null;
            check(state == null || !state.has("error"), "Server session failed: " + state);
            if (progressionJourney != null) {
                check(mc.isWindowActive(), "Quest fixture lost foreground");
                if (progressionJourney.tick()) { report.addProperty("passed", true); report.addProperty("worldFrames", worldFrames); stop(); }
                return;
            }
            if(instrumentJourney!=null && instrumentJourney.allowsScreens()) {
                check(mc.isWindowActive(),"Instrument geometry lost foreground");
                if(instrumentJourney.tick()){report.addProperty("passed",true);report.addProperty("worldFrames",worldFrames);stop();}return;
            }
            if(ropeJourney!=null && Files.isRegularFile(root.resolve("rope-state.json"))) {
                var ropeState=JsonParser.parseString(Files.readString(root.resolve("rope-state.json"))).getAsJsonObject();
                check(!ropeState.has("error"),"Rope server failed: "+ropeState);
            }
            if (mc.screen != null) return;
            // Waiting for the passive viewer after the final native input performs no further gameplay action.
            boolean passiveTrackingFinish=trackingPrimary && state!=null && state.get("phase").getAsString().equals("complete");
            if(!passiveTrackingFinish)check(mc.isWindowActive(), "Owned fixture window lost focus before native input");
            check(!mc.isPaused(), "Native client paused");
            if(trackingPrimary && !Files.isRegularFile(root.resolve("tracking-viewer-connected.json")))return;
            if (presentation != null) presentation.tick();
            if (instrumentJourney != null) {
                if (instrumentJourney.tick()) { report.addProperty("passed", true); report.addProperty("worldFrames", worldFrames); stop(); }
                return;
            }
            if (ropeJourney != null) {
                if (ropeJourney.tick()) { report.addProperty("passed",true);report.addProperty("worldFrames",worldFrames);stop(); }
                return;
            }
            if (jumpHeld > 0 && --jumpHeld == 0) key(GLFW.GLFW_RELEASE);
            if (state == null) return;
            String phase = state.get("phase").getAsString();
            int count = state.get("completedCases").getAsInt();
            if ((phase.equals("ready") || phase.equals("landed")) && count < modeNames.size() && !requested) {
                if (count == 0) {
                    long window = mc.getWindow().getWindow();
                    report.addProperty("windowFocused", GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED));
                    report.addProperty("windowVisible", GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_VISIBLE));
                    report.addProperty("windowIconified", GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED));
                    report.addProperty("frameCap", mc.options.framerateLimit().get());
                    report.addProperty("vsync", mc.options.enableVsync().get());
                    report.addProperty("renderer", org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
                    report.addProperty("glVersion", org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VERSION));
                }
                completed = count; mode = modeNames.get(count);
                send("start", mode); requested = true; phaseTicks = landingWait = 0; return;
            }
            if (phase.equals("airborne")) {
                if (state.get("case").getAsString().equals(mode)) {
                    phaseTicks++;
                    if(grappleJourney!=null)grappleJourney.tick(state);
                    if (climbing && mode.equals("ladder-jump") && !jumped.contains(mode)
                            && mc.player.onClimbable() && state.get("onClimbable").getAsBoolean()) {
                        check(!mc.player.onGround() && !mc.player.isFallFlying(), "Native ladder jump precondition differs");
                        key(GLFW.GLFW_PRESS); jumpHeld = 40; jumped.add(mode);
                    }
                    if (mode.equals("post-flight-walkoff") && !forwardHeld && phaseTicks >= 10 && mc.player.onGround()) {
                        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_W, 0, GLFW.GLFW_PRESS, 0); forwardHeld = true;
                    }
                    if (!mode.equals("early-packet-flight") && !mode.equals("never-flew") && !mode.equals("post-flight-walkoff") && !mode.equals("ladder-jump") && !jumped.contains(mode)
                            && state.get("nativeStartReady").getAsBoolean() && mc.player.getY() > 110 && WingsuitState.canFly(mc.player)
                            && (!climbing || (mc.player.getY() > 205 && !mc.player.onClimbable()))) {
                        check(!mc.player.onGround() && !mc.player.isFallFlying(), "Native airborne start precondition differs");
                        if (presentation != null) presentation.prepareFlightLook(mode);
                        key(GLFW.GLFW_PRESS); jumpHeld = 3; jumped.add(mode);
                    }
                    if (samples.size() < 1600) {
                        var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("clientTick", ticks);
                        row.addProperty("worldFrames", worldFrames); row.addProperty("y", mc.player.getY());
                        row.addProperty("x", mc.player.getX()); row.addProperty("z", mc.player.getZ());
                        row.addProperty("wingFlying", WingsuitState.flying(mc.player)); row.addProperty("fallFlying", mc.player.isFallFlying());
                        row.addProperty("onGround", mc.player.onGround()); row.addProperty("health", mc.player.getHealth());
                        row.addProperty("onClimbable", mc.player.onClimbable());
                        row.addProperty("clientPitch", mc.player.getXRot()); row.addProperty("clientYaw", mc.player.getYRot());
                        row.addProperty("jumpDown", mc.options.keyJump.isDown());
                        row.addProperty("bodySuitDamage", WingsuitState.equipped(mc.player).getDamageValue()); samples.add(row);
                    }
                }
            }
            if (phase.equals("landed") && count > completed) {
                check(++landingWait <= 100, "Native health/equipment publication did not settle after landing");
                if (forwardHeld) { mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_W, 0, GLFW.GLFW_RELEASE, 0); forwardHeld = false; }
                if (!equipment().equals(state.getAsJsonObject("equipment")) || mc.player.getHealth() != state.get("health").getAsFloat()
                        || WingsuitState.equipped(mc.player).getDamageValue() != state.get("suitDamage").getAsInt()
                        || (!climbing && !mc.player.onGround())) return;
                var row = new JsonObject(); row.addProperty("case", mode); row.addProperty("clientHealth", mc.player.getHealth());
                row.addProperty("serverHealth", state.get("health").getAsFloat());
                row.addProperty("clientSuitDamage", WingsuitState.equipped(mc.player).getDamageValue());
                row.addProperty("serverSuitDamage", state.get("suitDamage").getAsInt());
                row.addProperty("worldFrames", worldFrames); row.addProperty("onGround", mc.player.onGround());
                row.add("equipment", equipment());
                landings.add(row); requested = false; completed = count;
            }
            if (phase.equals("landed") && count == modeNames.size() && !requested) { send("finish", "none"); requested = true; }
            if (phase.equals("complete")) {
                var server = JsonParser.parseString(Files.readString(root.resolve("wingsuit-server-trace.json"))).getAsJsonObject();
                check(server.get("passed").getAsBoolean() && server.getAsJsonArray("cases").size() == modeNames.size(), "Incomplete native server proof");
                check(server.get("memoryConnection").getAsBoolean() == !marker.has("tcpPort"), "Native transport differs");
                check(packetRequests.size() == (earlyPacket ? 1 : 0), "Explicit packet-order case missing/duplicated");
                check(jumped.size() == (grappleJourney!=null ? 1 : (flightCorrection ? 3 : 2) + (flightLifetime ? 3 : 0)) && worldFrames > 20, "Native input/render progress incomplete");
                if(grappleJourney!=null)grappleJourney.complete();
                if(trackingPrimary){
                    var ready=root.resolve("tracking-viewer-done.json");if(!Files.isRegularFile(ready))return;
                    var proof=JsonParser.parseString(Files.readString(ready)).getAsJsonObject();var peer=Path.of(marker.get("trackingPeerRoot").getAsString()).toRealPath();
                    check(proof.get("owner").getAsString().equals("skyweave-tracked-viewer") && proof.get("trackingNonce").equals(marker.get("trackingNonce"))
                            && Path.of(proof.get("viewerRoot").getAsString()).toRealPath().equals(peer) && proof.get("subjectUuid").getAsString().equals(mc.player.getUUID().toString())
                            && hash(peer.resolve("wingsuit-client-result.json")).equals(proof.get("resultSha256").getAsString()),"Unmatched completed tracking viewer");report.add("nativeTrackingViewerProof",proof);
                }
                if(presentation!=null && !presentation.finishReady())return;
                if (presentation != null) presentation.complete();
                report.addProperty("passed", true); report.addProperty("worldFrames", worldFrames);
                report.addProperty("completedCases", modeNames.size()); report.addProperty("jumpCases", jumped.size());
                stop();
            }
        } catch (Throwable failure) {
            failure.printStackTrace(); report.addProperty("passed", false); report.addProperty("error", failure.toString()); stop();
        }
    }

    public static void originalTeleportHandled(net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket packet) {
        var self = active;
        if (self == null || self.stopped || !self.earlyPacket || !self.mode.equals("early-packet-flight") || self.packetRequests.contains(self.mode)
                || !self.mc.isSameThread() || self.mc.player == null || packet.getY() != 160) return;
        try {
            check(self.requested && self.mc.screen == null && self.mc.isWindowActive(), "Early packet control has no owned active game");
            var row = new JsonObject(); row.addProperty("case", self.mode); row.addProperty("teleportId", packet.getId());
            row.addProperty("clientTick", self.ticks); row.addProperty("targetY", packet.getY()); row.addProperty("source", "original ClientPacketListener.handleMovePlayer RETURN");
            self.packetRequests.add(self.mode);
            self.mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket(self.mc.player,
                    net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
            self.mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(packet.getX(), packet.getY(), packet.getZ(), false));
            self.packetOrderJournal.add(row);
        } catch (Throwable failure) { failure.printStackTrace(); self.report.addProperty("passed", false); self.report.addProperty("error", failure.toString()); self.stop(); }
    }

    private JsonObject equipment() {
        var out = new JsonObject(); var inv = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(mc.player).orElseThrow();
        for (String name : java.util.List.of("body", "back")) out.add(name, net.minecraft.world.item.ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, mc.player.registryAccess()), inv.getStacksHandler(name).orElseThrow().getStacks().getStackInSlot(0)).getOrThrow());
        out.add("chest", net.minecraft.world.item.ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, mc.player.registryAccess()), mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST)).getOrThrow());
        if (flightLifetime) {
            out.add("offhand", net.minecraft.world.item.ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, mc.player.registryAccess()), mc.player.getOffhandItem()).getOrThrow());
            var inventory = new JsonArray();
            for (var stack : mc.player.getInventory().items) inventory.add(net.minecraft.world.item.ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, mc.player.registryAccess()), stack).getOrThrow());
            out.add("inventory", inventory);
        }
        if(grappleJourney!=null)out.add("mainhand",net.minecraft.world.item.ItemStack.OPTIONAL_CODEC.encodeStart(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,mc.player.registryAccess()),mc.player.getMainHandItem()).getOrThrow());
        return out;
    }

    private void key(int action) {
        check(mc.screen == null && mc.player != null, "Native jump input has no current game owner");
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_SPACE, 0, action, 0);
    }
    private void observeFocus() {
        long window = mc.getWindow().getWindow();
        int focused = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED);
        int iconified = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED);
        String state = mc.isWindowActive() + ":" + focused + ":" + iconified + ":" + (mc.player != null);
        if (state.equals(previousFocusState)) return;
        previousFocusState = state;
        if (focusStates.size() >= 64) { report.addProperty("focusStateLimitReached", true); return; }
        var row = new JsonObject(); row.addProperty("clientTick", ticks); row.addProperty("worldFrames", worldFrames);
        row.addProperty("gameActive", mc.isWindowActive()); row.addProperty("glfwFocused", focused);
        row.addProperty("iconified", iconified); row.addProperty("visible", GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_VISIBLE));
        row.addProperty("playerPresent", mc.player != null); row.addProperty("case", mode);
        row.addProperty("screen", mc.screen == null ? "none" : mc.screen.getClass().getName());
        if (opened && mc.player != null && !mc.isWindowActive()) observeForegroundOwner(row);
        focusStates.add(row);
    }
    static void observeForegroundOwner(JsonObject row) {
        // Read-only macOS attribution after focus is already lost; never bring any application forward.
        if (!Files.isExecutable(Path.of("/usr/bin/lsappinfo"))) return;
        try {
            String front = applicationInfo("front");
            row.addProperty("frontApplication", front);
            if (!front.isBlank()) row.addProperty("frontApplicationIdentity", applicationInfo("info", "-only", "pid,name,bundleid", front));
        } catch (Exception failure) { row.addProperty("foregroundDiagnosticError", failure.toString()); }
    }
    private static String applicationInfo(String... arguments) throws Exception {
        var command = new java.util.ArrayList<String>(); command.add("/usr/bin/lsappinfo");
        command.addAll(java.util.List.of(arguments));
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (!process.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)) {
            process.destroyForcibly(); throw new java.io.IOException("Foreground diagnostic deadline exceeded");
        }
        return new String(process.getInputStream().readNBytes(1024), java.nio.charset.StandardCharsets.UTF_8).strip();
    }
    private void send(String operation, String name) throws java.io.IOException {
        var request = new JsonObject(); request.addProperty("sequence", ++sequence);
        request.addProperty("operation", operation); request.addProperty("case", name);
        Path target = root.resolve("wingsuit-command.json"), pending = root.resolve("wingsuit-command.pending");
        Files.writeString(pending, request.toString()); Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
    private void stop() {
        stopped = true;
        if(creativeConfigReadback!=null)creativeConfigReadback.finish();
        if (trackingViewer==null && mc.player != null && mc.screen == null) { key(GLFW.GLFW_RELEASE); mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), GLFW.GLFW_KEY_W, 0, GLFW.GLFW_RELEASE, 0); }
        report.addProperty("ticks", ticks); report.addProperty("worldFrames", worldFrames);
        try { Files.writeString(root.resolve("wingsuit-client-result.json"), report.toString()); }
        catch (Exception e) { throw new IllegalStateException(e); }
        // Sets running=false; native disconnect occurs after this tick has returned to the main loop.
        mc.stop();
    }
    private static String hash(Path file) throws Exception {
        return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
