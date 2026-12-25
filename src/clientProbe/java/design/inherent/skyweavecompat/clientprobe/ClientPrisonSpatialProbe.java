/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import static org.lwjgl.opengl.GL11C.*;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.client.NightCeiling;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import design.inherent.skyweaveprison.world.*;
import java.lang.ref.WeakReference;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;

/** Fresh, separately owned structural scene. Arranged views are not a navigated route claim. */
final class ClientPrisonSpatialProbe {
    private static final Gson CHECKPOINT = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final String WORLD="prison-spatial-walk";
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root=mc.gameDirectory.toPath().toAbsolutePath().normalize();
    private final JsonObject marker,report=new JsonObject();
    private final JsonArray checks=new JsonArray(),views=new JsonArray();
    private final List<net.minecraft.core.BlockPos> wallWitnesses;
    private final PrisonWalkTiming timing=new PrisonWalkTiming();
    private final boolean reader;
    private final boolean courts, pairedWalk, galleryLanes;
    private final Map<String,BlockPos> galleryTargets=new LinkedHashMap<>();
    private final JsonObject gallerySides=new JsonObject();
    private PrisonGalleryWalk walk;
    private final boolean statusTour,contactWalk;
    private PrisonContactWalk contact;
    private PrisonChalkWalk chalk;
    private final boolean rationTrial;
    private volatile PrisonRationWalk rations;
    private final boolean pingTrial;
    private PrisonPingWalk ping;
    private final boolean hallTrial, restroomTrial;
    private PrisonHallWalk hall;
    private final boolean chalkReopen;
    private final JsonObject chalkSave=new JsonObject();
    private volatile WeakReference<MinecraftServer> closing;
    private volatile int chalkStops;
    private PrisonStatusView statusView;
    private final boolean exitChatTrial=Boolean.getBoolean("skyweave_compat.probe.prisonExitChat");
    private net.minecraft.client.gui.screens.ChatScreen historyScreen;
    private PrisonStatusView.Snapshot historyState;
    private final PrisonEntryTrace entryTrace=new PrisonEntryTrace();
    private final boolean reloadBetween,reloadAfterTour;
    private PrisonSkySample sample,west;
    private JsonObject earlier;
    private final JsonArray opticalFailures=new JsonArray();
    private CourtNetwork.Socket socket;
    private record View(String name, BlockPos feet, float yaw, float pitch, boolean sky) {}
    private List<View> route;
    private Map<BlockPos,BlockState> expectedBody;
    private BlockPos sky, arrival;
    private String command="prison enter";
    private String[] names={"compressed-tunnel","cell-block","hall-ground","hall-bridge","hall-high"};
    private int phase,ticks,phaseTicks,view,frames;
    private java.util.concurrent.CompletableFuture<Void> reload;
    private int priorReloads;
    private boolean finished,capturePending;
    private PrisonSpatialPlanner.Result plan;
    private SpatialPrisonGenerator generator;
    private int offset;
    private Vec3 start;

    ClientPrisonSpatialProbe() {
        try {
            var owner=root.resolve("prison-spatial-client-fixture.json");
            require(!Files.isSymbolicLink(owner)&&Files.size(owner)<=4096,"Bounded spatial client owner required");
            marker=JsonParser.parseString(Files.readString(owner)).getAsJsonObject();
            reader=marker.has("reader")?marker.get("reader").getAsBoolean():Boolean.getBoolean("skyweave_compat.probe.prisonSpatialReader");
            require(!marker.has("yard")||!marker.get("yard").getAsBoolean(),"The template yard fixture is retired");
            require(!marker.has("populate")||!marker.get("populate").getAsBoolean(),"World population is not a spatial reader operation");
            var witnesses=new ArrayList<net.minecraft.core.BlockPos>();
            if(marker.has("wallWitnesses")) {
                require(reader&&marker.has("sourceWorldProfile"),"Wall witnesses require the exact existing reader profile");
                var points=marker.getAsJsonArray("wallWitnesses");
                require(!points.isEmpty()&&points.size()<=32,"Bounded wall witness list required");
                for(var point:points) {
                    var coordinates=point.getAsJsonArray();require(coordinates.size()==3,"Three world coordinates required");
                    var at=new net.minecraft.core.BlockPos(coordinates.get(0).getAsBigDecimal().intValueExact(),
                        coordinates.get(1).getAsBigDecimal().intValueExact(),coordinates.get(2).getAsBigDecimal().intValueExact());
                    require(at.getX()>=0&&at.getX()<256&&at.getY()>=0&&at.getY()<256&&at.getZ()>=0&&at.getZ()<256
                        &&!witnesses.contains(at),"Distinct local world witness required");
                    witnesses.add(at);
                }
            }
            wallWitnesses=List.copyOf(witnesses);
            courts=marker.has("courts")&&marker.get("courts").getAsBoolean();
            pairedWalk=marker.has("pairedWalk")&&marker.get("pairedWalk").getAsBoolean();
            require(!pairedWalk||courts&&marker.has("pairedTour")&&marker.get("pairedTour").getAsBoolean(),
                    "Gallery walk requires the paired court tour");
            statusTour=marker.has("statusTour")&&marker.get("statusTour").getAsBoolean();
            require(!statusTour||pairedWalk,"Exit feedback requires the gallery walk");
            reloadBetween=marker.has("reload")&&marker.get("reload").getAsBoolean();
            reloadAfterTour=marker.has("reloadAfterTour")&&marker.get("reloadAfterTour").getAsBoolean();
            require(!reloadAfterTour||courts&&!reloadBetween,"Use one reload schedule for a court tour");
            contactWalk=marker.has("contactWalk")&&marker.get("contactWalk").getAsBoolean();
            galleryLanes=marker.has("galleryLanes");
            if(galleryLanes)require(new JsonPrimitive(true).equals(marker.get("galleryLanes"))
                    &&statusTour&&!contactWalk&&!reloadBetween&&!reloadAfterTour
                    &&!marker.has("housingTour")&&!marker.has("depthControl")&&!marker.has("expectedSkySources")
                    &&!marker.has("auditOnly")
                    &&marker.has("sourceWorldProfile")&&new JsonPrimitive("off").equals(marker.get("expectedShader")),
                    "Use a separate three-lane gallery and status fixture with shaders off");
            boolean chalkTrial=marker.has("chalkWalk")&&marker.get("chalkWalk").getAsBoolean();
            hallTrial=marker.has("hallWalk")&&marker.get("hallWalk").getAsBoolean();
            require(PrisonHallGuide.observeDraws()==new JsonPrimitive(true).equals(marker.get("guideChat"))
                    && (!PrisonHallGuide.observeDraws() || hallTrial && Boolean.getBoolean("skyweave_compat.probe.prisonSpatial")),
                    "Guide chat requires a hall walk and matching draw witness");
            restroomTrial=marker.has("restroomWalk");
            require(!restroomTrial || hallTrial && new JsonPrimitive(true).equals(marker.get("restroomWalk")),
                    "Restroom requires the full hall walk");
            rationTrial=marker.has("rationWalk")&&marker.get("rationWalk").getAsBoolean();
            require(!rationTrial||contactWalk&&!chalkTrial,"Rations require a separate fresh contact walk");
            pingTrial=marker.has("pingWalk")&&marker.get("pingWalk").getAsBoolean();
            require(exitChatTrial==new JsonPrimitive(true).equals(marker.get("exitChat"))
                    && (!exitChatTrial || contactWalk&&!hallTrial&&!pingTrial&&!rationTrial&&!chalkTrial
                    && Boolean.getBoolean("skyweave_compat.probe.prisonSpatial")),
                    "Exit chat requires its own contact walk and matching draw witness");
            require(!hallTrial || new JsonPrimitive(true).equals(marker.get("hallWalk"))
                    &&contactWalk&&!chalkTrial&&!rationTrial&&!pingTrial,"Hall requires a separate fresh contact walk");
            require(pingTrial==Boolean.getBoolean("skyweave_compat.probe.prisonPing")
                    && (!pingTrial || contactWalk&&!rationTrial&&!chalkTrial
                    && Boolean.getBoolean("skyweave_compat.probe.prisonSpatial")),
                    "Ping Wheel requires a separate fresh contact walk and matching packet witness");
            chalkReopen=marker.has("chalkReopen")&&marker.get("chalkReopen").getAsBoolean();
            require(!chalkReopen||chalkTrial,"Chalk reopen requires a fresh Chalk walk");
            require(chalkTrial==Boolean.getBoolean("skyweave_compat.probe.prisonChalk")
                    &&(!chalkTrial||contactWalk&&Boolean.getBoolean("skyweave_compat.probe.prisonSpatial")),
                    "Chalk requires its own fresh contact walk and matching witness selection");
            if(contactWalk)require(!reader&&courts&&!pairedWalk&&!statusTour&&!reloadBetween&&!reloadAfterTour
                    &&!marker.has("housingTour")&&!marker.has("pairedTour")&&!marker.has("depthControl")
                    &&!marker.has("auditOnly")&&marker.has("sourceWorldProfile")
                    &&marker.get("expectedShader").getAsString().equals("off"),
                    "Use a separate fresh contact walk");
            if(courts) {
                require(!reader||marker.has("sourceWorldProfile"),"Court reader requires the writer profile");
                require(wallWitnesses.isEmpty(),"Legacy wall witnesses do not identify a court");
            }
            require(marker.get("owner").getAsString().equals("prison-spatial-client")
                    &&marker.get("world").getAsString().equals(WORLD),"Wrong spatial client fixture");
            require(Files.exists(root.resolve("saves/"+WORLD))==reader&&!Files.exists(output()),
                    "Fresh writer or existing owned reader with fresh output required");
            report.addProperty("pid",ProcessHandle.current().pid());report.addProperty("passed",false);
            report.addProperty("reader",reader);
            var providers=new JsonObject();
            var mods=net.neoforged.fml.ModList.get();
            for(String id:List.of("iris","sodium","veil","dynamic_fps"))
                providers.addProperty(id,mods.getModContainerById(id).map(mod->mod.getModInfo().getVersion().toString()).orElse("absent"));
            report.add("renderProviders",providers);
            report.addProperty("reloadSchedule",reloadBetween?"between":reloadAfterTour?"after-tour":"none");
            report.add("checks",checks);
            report.add("views",views);
            report.addProperty("scope","Arranged native client views and short native input; no owner acceptance, continuous tour, or full modpack result");
            if(pairedWalk)report.addProperty("scope","Arranged court views and one continuous gallery round trip with native input");
            if(galleryLanes) {
                report.addProperty("scope","Three separate Survival gallery round trips and two exit replies");
                report.add("gallerySides",gallerySides);
            }
            if(contactWalk)report.addProperty("scope","Survival exit discovery and release from the original arrival");
            if(hallTrial)report.addProperty("scope","Survival discovery, ground hall and return on foot");
            if(restroomTrial)report.addProperty("scope","Survival discovery, hall and lower restroom round trip");
            if(pingTrial) {
                require(mods.getModContainerById("pingwheel").orElseThrow().getModInfo().getVersion().toString().equals("1.12.2"),
                        "Use the selected Ping Wheel provider");
                report.addProperty("scope","Survival discovery and one integrated Ping Wheel location input");
            }
            if(rationTrial) {
                report.addProperty("scope","Survival exit discovery, placement refusal and native ration inputs");
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,
                        (net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event)->{
                    if(rations!=null)rations.target(event);
                });
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,
                        (net.neoforged.neoforge.event.entity.ProjectileImpactEvent event)->{
                    if(rations!=null)rations.impact(event);
                });
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,true,(LivingEntityUseItemEvent.Start event)->{
                    if(rations!=null)rations.consumption(event,"start",event.isCanceled());
                });
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(LivingEntityUseItemEvent.Finish event)->{
                    if(rations!=null)rations.consumption(event,"finish",false);
                });
            }
            if(chalkTrial) {
                require(mods.getModContainerById("chalk").orElseThrow().getModInfo().getVersion().toString().equals("2.0.6"),
                        "Use the selected Chalk provider");
                report.addProperty("scope","Survival exit discovery and native Chalk use and attack inputs");
                if(chalkReopen) {
                    report.add("chalkSave",chalkSave);
                    NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event)->{
                        var prior=closing;
                        if(prior!=null&&event.getServer()==prior.get())chalkStops++;
                    });
                }
            }
            if(contactWalk)timing.register();
            if(statusTour||contactWalk)NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,entryTrace::afterTick);
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre event)->{sample=null;earlier=null;timing.frame(mc,arrival);});
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,this::projection);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,(RenderLevelStageEvent event)->{
                if(!finished && sample!=null && event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL
                        && event.getCamera()==mc.gameRenderer.getMainCamera()) {
                    try { sample.after(); } catch(RuntimeException failure) { fail(failure); }
                }
            });
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post event)->capture());
        } catch(Exception failure) {throw new IllegalStateException("Spatial client admission",failure);}
    }
    private void access() throws Exception {
        var path=root.resolve("prison-spatial-client-control.json");
        require(!Files.isSymbolicLink(path)&&Files.size(path)<=4096,"Bounded desktop control required");
        var control=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        long now=System.currentTimeMillis(),until=control.get("validUntilEpochMillis").getAsLong();
        require(!control.get("paused").getAsBoolean()&&control.get("session").equals(marker.get("session"))
                &&until>now&&until<=now+95_000,"Desktop pause, expiry, or foreign owner");
    }
    private design.inherent.reform.minecraft.client.ClientEditingWorkflow mirrorWorkflow;
    private java.util.concurrent.CompletableFuture<design.inherent.reform.minecraft.client.ClientEditor<?>> mirrorEditor;
    private design.inherent.reform.operation.OperationHandle<?> mirrorOperation;
    private int mirrorStep, mirrorOpenTick;

    private boolean editingMirrors() throws Exception {
        if (mirrorEditor == null && marker.has("standaloneMirrors") && mirrorStep == 0) {
            var mod = net.neoforged.fml.ModList.get().getModContainerById("reflection").orElseThrow();
            var page = mod.getCustomExtension(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class)
                    .orElseThrow().createScreen(mod, mc.screen);
            require(page != null && page != mc.screen, "Missing re:flection screen");
            mc.setScreen(page);
            mirrorOpenTick = ticks;
            mirrorStep = -1;
            return true;
        }
        if (mirrorStep == -1) {
            // A native close while the registered draft is loading intentionally leaves it open.
            require(ticks-mirrorOpenTick < 160, "Mirror editor did not return to the title screen");
            if ((ticks-mirrorOpenTick)%20 != 0) return true;
            require(mc.screen.getTitle().getString().equals(
                    net.minecraft.network.chat.Component.translatable("reflection.settings.mirrors").getString()),
                    "Unexpected mirror settings screen");
            mc.screen.onClose();
            if (!(mc.screen instanceof TitleScreen)) return true;
            check(true, "standalone-mirror-settings");
            mirrorStep = -2;
            return true;
        }
        if (mirrorEditor == null) {
            mirrorStep = 0;
            var screen = ClientConfigurationProbe.openScreen(mc.screen);
            var field = screen.getClass().getDeclaredField("this$0");
            field.setAccessible(true);
            mirrorWorkflow = (design.inherent.reform.minecraft.client.ClientEditingWorkflow) field.get(screen);
            mirrorEditor = mirrorWorkflow.openEditor(design.inherent.reform.definition.DocumentId.parse("reflection:client"))
                    .toCompletableFuture();
            return true;
        }
        if (!mirrorEditor.isDone()) return true;
        var editor = mirrorEditor.join();
        if (mirrorOperation != null) {
            var status = mirrorOperation.snapshot();
            if (status.state() != design.inherent.reform.operation.OperationSnapshot.State.COMPLETED) {
                require(status.state() == design.inherent.reform.operation.OperationSnapshot.State.RUNNING ||
                        status.state() == design.inherent.reform.operation.OperationSnapshot.State.QUEUED,
                        "Mirror edit step "+mirrorStep+" "+status.state()+" "+status.report());
                return true;
            }
        }
        var settings = Class.forName("design.inherent.reflection.MirrorOptions").getMethod("current").invoke(null);
        int actual = (Integer) settings.getClass().getMethod("depth").invoke(settings);
        int expected = mirrorStep==2 || mirrorStep==3 ? 16 : 8;
        require(actual==expected, "Mirror depth at step "+mirrorStep+" was "+actual+" expected "+expected);
        var gui = design.inherent.reform.operation.OperationDescriptor.EntryPoint.GUI;
        switch(mirrorStep++) {
            case 0 -> mirrorOperation = editor.actions().edit(gui,"reflectionDepth","16");
            case 1,3 -> mirrorOperation = editor.actions().save(gui);
            case 2 -> mirrorOperation = editor.actions().edit(gui,"reflectionDepth","8");
            default -> {
                mirrorWorkflow.close();
                check(true,"reform-mirror-draft-save-live-8-16-8");
                return false;
            }
        }
        return true;
    }

    private void tick(ClientTickEvent.Post ignored) {
        if(finished)return;
        try {
            access();require(++ticks<4800&&++phaseTicks<(restroomTrial&&phase==16 ? 3000 : 1800),"Spatial client timeout at phase "+phase);
            if(ticks%100==0||(statusTour||contactWalk)&&phase==6&&phaseTicks%20==0)progress();
            if(phase==0) {
                if(mc.getOverlay()!=null || (mirrorStep!=-1 && !(mc.screen instanceof TitleScreen)))return;
                if(marker.has("mirrorSettings") && editingMirrors())return;
                if(net.neoforged.fml.ModList.get().isLoaded("axiom")) {
                    var bindings=ClientAxiomInputProbe.bindings(mc);
                    Files.writeString(root.resolve("axiom-bindings-"+(reader?"reader":"writer")+".json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(bindings),StandardOpenOption.CREATE_NEW);
                    check(true,"read-only-original-axiom-registered-conflict-audit");
                }
                if(marker.has("auditOnly")&&marker.get("auditOnly").getAsBoolean()) {
                    require(net.neoforged.fml.ModList.get().isLoaded("axiom")&&!reader,"Title-only Axiom audit requires no world or yard mode");
                    report.addProperty("scope","Read-only title-screen Axiom registration audit; no world, generation, yard, or gameplay qualification");
                    report.addProperty("passed",true);finish();return;
                }
                if(reader) {
                    mc.createWorldOpenFlows().openWorld(WORLD,()->fail(new IllegalStateException("Owned spatial world did not reopen")));
                    next(1);return;
                }
                var rules=new GameRules();rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,null);
                rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0,null);
                mc.createWorldOpenFlows().createFreshLevel(WORLD,new LevelSettings(WORLD,contactWalk?GameType.SURVIVAL:GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    rules,WorldDataConfiguration.DEFAULT),new WorldOptions(42,false,false),
                    registries->registries.registryOrThrow(Registries.WORLD_PRESET).get(courts
                            ? ResourceLocation.parse("skyweave_compat:islands_v1") : ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(),new TitleScreen());
                next(1);return;
            }
            if(phase==5) {
                if(mc.getSingleplayerServer()!=null||mc.level!=null||!(mc.screen instanceof TitleScreen))return;
                if(chalkReopen) {
                    if(chalkStops<2)return;
                    check(chalkStops==2,"chalk-restored-server-stopped");
                    chalkSave.addProperty("stoppedAt",ticks);
                }
                if(pairedWalk)check(report.getAsJsonObject("galleryWalk").get("complete").getAsBoolean(),
                        "native-gallery-round-trip");
                if(courts)check(NightCeiling.released(),"client-ceiling-cache-retired");
                if(marker.has("mirrorTour")) {
                    for(String key:List.of("tiles","nearby","panels","texture","targetRequested","origin","drawnPanels")) {
                        var field=Class.forName("design.inherent.reflection.client.MirrorPass").getDeclaredField(key);
                        field.setAccessible(true);
                        Object value=field.get(null);
                        check(value==null || Boolean.FALSE.equals(value) || Integer.valueOf(0).equals(value)
                                || value instanceof java.util.Map<?,?> m && m.isEmpty()
                                || value instanceof java.util.Collection<?> c && c.isEmpty(),"retired-mirror-"+key);
                    }
                }
                check(true,"native-world-and-integrated-server-retired");
                if(contactWalk)check(views.size()==2&&contact!=null&&checks.contains(new JsonPrimitive("walked-into-exit-and-back")),
                        "native-contact-views");
                else if(galleryLanes) {
                    check(views.size()==8&&gallerySides.size()==2&&gallerySides.entrySet().stream()
                            .allMatch(side->side.getValue().getAsJsonObject().get("complete").getAsBoolean()),
                            "three-native-gallery-round-trips");
                } else if(courts&&!Boolean.getBoolean("skyweave_prison.staticCeiling")) {
                    report.addProperty("opticalControlsPassed",opticalFailures.isEmpty());
                    require(opticalFailures.isEmpty(),"Failed completed-frame sky controls "+opticalFailures);
                    checks.add("completed-frame-sky-controls");
                }
                if(pingTrial) {
                    String delivery=report.getAsJsonObject("pingWalk").get("delivery").getAsString();
                    require(delivery.equals("matched"),delivery);
                    check(true,"native-ping-received");
                }
                report.addProperty("passed",true);finish();return;
            }
            if((reader&&phase==1||chalkReopen&&phase==12)&&mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen
                    &&mc.screen.getTitle().getString().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental").getString())) {
                require(!report.has("nativeExperimentalReopenConfirmed"),"Repeated experimental confirmation refused");
                require(mc.screen.children().stream().noneMatch(child->child instanceof net.minecraft.client.gui.components.Checkbox box&&box.selected()),
                        "Cache erasure is not selected");
                String label=net.minecraft.network.chat.Component.translatable("selectWorld.backupJoinSkipButton").getString();
                var button=mc.screen.children().stream().filter(child->child instanceof net.minecraft.client.gui.components.Button b&&b.active&&b.getMessage().getString().equals(label))
                        .map(child->(net.minecraft.client.gui.components.Button)child).findFirst().orElseThrow();
                report.addProperty("nativeExperimentalReopenConfirmed",true);button.onPress();return;
            }
            if(phase==11) {
                if(chalkStops!=1||mc.getSingleplayerServer()!=null||mc.level!=null
                        ||mc.getOverlay()!=null||!(mc.screen instanceof TitleScreen))return;
                var save=root.resolve("saves").resolve(WORLD);
                check(NightCeiling.released()&&!Files.isSymbolicLink(save)
                        &&Files.isRegularFile(save.resolve("level.dat"),LinkOption.NOFOLLOW_LINKS),
                        "chalk-world-retired-with-save");
                chalkSave.addProperty("retiredAt",ticks);
                progress();
                next(12);
                mc.createWorldOpenFlows().openWorld(WORLD,()->fail(new IllegalStateException("Chalk world did not reopen")));
                return;
            }
            if(phase==12) {
                if(mc.player==null||mc.level==null||mc.screen!=null||mc.getOverlay()!=null
                        ||mc.getSingleplayerServer()==null||mc.player.tickCount<30)return;
                check(mc.getSingleplayerServer()!=closing.get()&&mc.isWindowActive()&&!mc.isPaused(),
                        "chalk-new-integrated-server");
                closing=null;
                chalkCheckpoint(true);
                next(13);
                progress();
                return;
            }
            if(phase==18) {
                require(mc.screen==historyScreen && mc.isWindowActive() && mc.getOverlay()==null && !mc.isPaused()
                        && phaseTicks<60,"Interrupted exit history");
                if(!report.has("openExitChat"))return;
                require(historyScreen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE,0,0) && mc.screen==null
                        && historyState.equals(statusSnapshot()),"Exit history changed standing state");
                check(true,"exit-chat-history-restored");
                progress();
                advance();
                return;
            }
            if(phase==16||phase==17) {
                require(mc.player!=null&&mc.level!=null&&mc.getOverlay()==null
                        &&(phase==17 ? hall.ownsScreen(mc) : mc.screen==null)
                        &&mc.getSingleplayerServer()!=null&&mc.isWindowActive()&&!mc.isPaused(),
                        "Interrupted hall walk");
                if(phase==17) {
                    if(hall.readGuide(mc)) {
                        server(()->{hall.unchanged(actor());return null;});
                        check(true,"native-hall-directions");
                        next(16);
                        progress();
                    }
                    return;
                }
                if(hall.step(mc,server(()->hall.observe(actor())))) {
                    server(()->{hall.finish(actor());return null;});
                    check(true,"native-hall-round-trip");
                    progress();
                    advance();
                } else if(phaseTicks%40==0)progress();
                return;
            }
            if(phase==15) {
                require(mc.player!=null&&mc.level!=null&&mc.screen==null&&mc.getOverlay()==null
                        &&mc.getSingleplayerServer()!=null&&mc.isWindowActive()&&!mc.isPaused(),
                        "Interrupted ping walk");
                if(ping.step(mc,server(()->ping.observe(actor())),ticks)) {
                    ping.close();
                    ping=null;
                    progress();
                    advance();
                } else if(phaseTicks%20==0)progress();
                return;
            }
            if(phase==14) {
                require(mc.player!=null&&mc.level!=null&&mc.screen==null&&mc.getOverlay()==null
                        &&mc.getSingleplayerServer()!=null&&mc.isWindowActive()&&!mc.isPaused(),
                        "Interrupted ration walk");
                if(rations.step(mc,server(()->rations.observe(actor())),ticks)) {
                    check(true,"native-ration-use");
                    progress();
                    advance();
                } else if(phaseTicks%20==0)progress();
                return;
            }
            if(phase==10||phase==13) {
                require(mc.player!=null&&mc.level!=null&&mc.screen==null&&mc.getOverlay()==null
                        &&mc.getSingleplayerServer()!=null&&mc.isWindowActive()&&!mc.isPaused(),
                        "Interrupted Chalk walk");
                var observation=server(()->chalk.observe(actor()));
                if(phase==13) {
                    if(chalk.restored(mc,chalkSave.getAsJsonObject("restored"),observation)) {
                        check(true,"chalk-both-faces-reloaded");
                        chalkSave.addProperty("readyAt",ticks);
                        next(10);
                        progress();
                    }
                } else if(chalk.step(mc,observation,ticks)) {
                    check(true,"chalk-native-use-and-attack");
                    advance();
                    progress();
                } else if(chalk.readyToSave()) {
                    chalkCheckpoint(false);
                    generator=null;
                    expectedBody=null;
                    progress();
                    disconnect(11);
                } else if(phaseTicks%20==0)progress();
                return;
            }
            if(phase==9) {
                require(mc.player!=null&&mc.level!=null&&mc.screen==null&&mc.getOverlay()==null
                        &&mc.getSingleplayerServer()!=null&&mc.isWindowActive()&&!mc.isPaused(),
                        "Interrupted exit walk");
                if(contact.step(mc,server(()->contact.observe(actor())))) {
                    PrisonGalleryWalk.release(mc);
                    check(true,"walked-into-exit-and-back");
                    advance();
                    progress();
                }
                return;
            }
            if(phase==8) {
                require(mc.player!=null&&mc.level!=null&&mc.screen==null&&mc.getOverlay()==null
                        &&mc.getSingleplayerServer()!=null&&mc.isWindowActive()&&!mc.isPaused(),
                        "Interrupted gallery walk");
                if(walk.step(mc,server(()->walk.observeServer(actor())))) {
                    PrisonGalleryWalk.release(mc);
                    progress();
                    walk=null;
                    advance();
                }
                return;
            }
            if(mc.player==null||mc.level==null||mc.screen!=null||mc.getOverlay()!=null||mc.getSingleplayerServer()==null) {
                mc.options.keyUp.setDown(false);return;
            }
            if(phase==1) {
                if(phaseTicks<20)return;
                for(String id:List.of("skyweave_compat","skyweave_prison"))
                    check(net.neoforged.fml.ModList.get().getModContainerById(id).orElseThrow().getModInfo().getVersion().toString()
                        .equals(marker.get(id).getAsString()),"actual-version-"+id);
                if(net.neoforged.fml.ModList.get().isLoaded("axiom"))
                    Files.writeString(root.resolve("axiom-bindings-world-"+(reader?"reader":"writer")+".json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(ClientAxiomInputProbe.bindings(mc)),StandardOpenOption.CREATE_NEW);
                server(()->{
                    var level=Objects.requireNonNull(mc.getSingleplayerServer().getLevel(PrisonContent.DIMENSION));
                    require(level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator,"Actual spatial consumer required");
                    generator=(SpatialPrisonGenerator)level.getChunkSource().getGenerator();offset=generator.profile.verticalOffset();
                    if(marker.has("sourceWorldProfile"))require(PrisonServer.profile(level).equals(marker.get("sourceWorldProfile").getAsString()),
                            "Existing review world has a different saved generator profile");
                    report.addProperty("profile",PrisonServer.profile(level));
                    report.addProperty("layoutRevision",generator.layoutRevision);
                    if(courts) {
                        check(level.getSeed()==42,"court-seed");
                        prepareCourt();
                        return null;
                    }
                    require(generator.layoutRevision<3,"Layout 3 requires the islands court fixture");
                    plan=generator.plan(0,0);
                    report.addProperty("quarterTurns",plan.quarterTurns());
                    report.addProperty("hallWidth",plan.hall().clearWidth());report.addProperty("hallHeight",plan.hall().clearHeight());
                    report.addProperty("hallDepth",plan.hall().clearDepth());return null;
                });
                enter();return;
            }
            if(phase==6) {
                if(!mc.level.dimension().equals(PrisonContent.DIMENSION)
                        ||!server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION)))return;
                if(courts&&(!arrival.equals(mc.player.blockPosition())||!server(()->arrival.equals(actor().blockPosition()))))return;
                if(statusTour||contactWalk) {
                    var trace=entryTrace.snapshot();
                    if(trace.isEmpty())return;
                    var end=trace.get(trace.size()-1).getAsJsonObject();
                    if(end.get("pending").getAsBoolean())return;
                    check(trace.size()>=2&&trace.get(0).getAsJsonObject().get("ticksLeft").getAsInt()==100
                            &&end.get("feet").getAsString().equals(arrival.toShortString())
                            &&end.get("dimension").getAsString().equals(PrisonContent.DIMENSION.location().toString()),
                            "entry-finished-before-camera-poses");
                    progress();
                }
                check(true,"native-authorized-client-and-server-arrival");
                if(contactWalk)timing.start();
                pose();next(2);return;
            }
            if(!mc.level.dimension().equals(PrisonContent.DIMENSION)||!mc.isWindowActive()) {mc.options.keyUp.setDown(false);return;}
            if(phase==7) {
                if(!reload.isDone())return;
                reload.join();
                check(NightCeiling.reloads()>priorReloads,"client-shader-reload-fired");
                report.addProperty("reloadComplete",true);
                progress();
                advance();return;
            }
            if(phase==2) {
                if(phaseTicks<40||capturePending)return;
                if(contactWalk) {
                    if(view==0) {
                        contact=new PrisonContactWalk(mc.player.getUUID(),report);
                        next(9);
                        progress();
                    } else if(exitChatTrial) {
                        require(mc.screen==null && mc.getOverlay()==null && mc.isWindowActive(),"Existing chat or overlay");
                        historyState=statusSnapshot();
                        historyScreen=new net.minecraft.client.gui.screens.ChatScreen("");
                        next(18);
                        mc.setScreen(historyScreen);
                        progress();
                    } else if(hallTrial) {
                        hall=server(()->new PrisonHallWalk(actor(),socket,offset,report,restroomTrial));
                        next(17);
                        progress();
                    } else if(pingTrial) {
                        ping=server(()->new PrisonPingWalk(actor(),report));
                        next(15);
                        progress();
                    } else if(rationTrial) {
                        rations=server(()->new PrisonRationWalk(actor(),report));
                        next(14);
                        progress();
                    } else if(Boolean.getBoolean("skyweave_compat.probe.prisonChalk")) {
                        chalk=server(()->new PrisonChalkWalk(actor(),report,chalkReopen));
                        next(10);
                        progress();
                    } else advance();
                    return;
                }
                if(courts&&((reloadBetween&&names[view].equals(marker.has("mirrorTour")?"facing-mirrors":"west-sky"))
                        ||(reloadAfterTour&&names[view].equals("sanitation")))) {
                    priorReloads=NightCeiling.reloads();
                    report.addProperty("beforeReloadViews",views.size());
                    report.addProperty("reloadComplete",false);
                    next(7);
                    progress();
                    reload=mc.reloadResourcePacks();return;
                }
                if(pairedWalk&&galleryTargets.containsKey(names[view])) {
                    boolean middle=names[view].equals("junction-stairs");
                    walk=new PrisonGalleryWalk(route.get(view).feet(),galleryTargets.get(names[view]),
                            mc.player.getUUID(),middle?report:gallerySides,middle?"galleryWalk":names[view]);
                    next(8);
                    progress();
                    return;
                }
                if(view==0&&!galleryLanes) {start=server(()->actor().position());mc.options.keyUp.setDown(true);next(3);return;}
                advance();return;
            }
            if(phase==3) {
                if(phaseTicks<12)return;
                mc.options.keyUp.setDown(false);
                var now=server(()->actor().position());double distance=Math.hypot(now.x-start.x,now.z-start.z);
                check(distance>.5&&distance<5,"native-client-input-moves-connected-player");
                check(Math.abs(now.y-start.y)<.15,"native-client-input-keeps-tunnel-floor");
                report.addProperty("nativeInputDistance",distance);advance();
            }
        } catch(Throwable failure) {fail(failure);}
    }
    private void enter() throws Exception {
                if(statusTour||contactWalk) {
                    var corridor=reader?local(0,1,9):null;
                    var startAt=server(()->actor().blockPosition());
                    report.addProperty("beforeEntry",startAt.toShortString());
                    check(reader ? mc.level.dimension().equals(PrisonContent.DIMENSION)
                                    &&server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION))
                                    &&startAt.equals(corridor)&&mc.player.blockPosition().equals(corridor)
                                : mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)
                                    &&server(()->actor().serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD)),
                            reader?"saved-corridor-before-entry":"overworld-before-entry");
                }
                check(server(()->{
                    try {
                        var player=actor();
                        int result=player.server.getCommands().getDispatcher().execute(command,player.createCommandSourceStack());
                        if((statusTour||contactWalk)&&result==1)entryTrace.start(player);
                        return result;
                    }
                    catch(com.mojang.brigadier.exceptions.CommandSyntaxException failure) {throw new IllegalStateException(failure);}
                })==1,"original-prison-entry-request");
                next(6);
                if(statusTour||contactWalk)progress();
    }
    // Only the first owned socket is the entry selected by the native command.
    private void prepareCourt() {
        check(generator.layoutRevision==3&&generator.furnished()&&generator.islands()!=null
                &&generator.profile.construction().orElseThrow().version()==(marker.has("constructionVersion")
                        ? marker.get("constructionVersion").getAsInt() : 2),"furnished-island-consumer");
        report.addProperty("constructionVersion",generator.profile.construction().orElseThrow().version());
        if(marker.has("abyssTour") && marker.get("abyssTour").getAsBoolean()) {
            socket=Objects.requireNonNull(generator.socketAt(PrisonContactWalk.EXIT));
            require(socket.height()==449 && socket.turns()==0 && socket.shoulder()==156,"Expected the seed 42 upper hall");
            var wrapper=com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper_neoforge.getWrapper(
                    mc.getSingleplayerServer().getLevel(PrisonContent.DIMENSION));
            check(com.seibel.distanthorizons.coreapi.DependencyInjection.WorldGeneratorInjector.INSTANCE.get(wrapper)
                    instanceof design.inherent.skyweavecompat.prison.PrisonDistance,"integrated-prison-distance-owner");
            arrival=new BlockPos(socket.approachX(),socket.exitY(),socket.main().blockZ());
            command="prison enter court 213 97 726";
            sky=new BlockPos(213,495,693);
            require(generator.stateAt(213,495,693).is(PrisonContent.SKY.get()),"Missing upper ceiling");
            route=List.of(new View("approach",local(0,1,9),0,0,false),
                    new View("upper-deck",new BlockPos(213,441,693),0,18,false),
                    new View("rail-sky",new BlockPos(213,441,693),0,-86,true),
                    new View("grating",new BlockPos(213,435,693),0,-79,false));
            if(marker.has("mirrorTour") && marker.get("mirrorTour").getAsBoolean()) {
                route=new ArrayList<>(route);
                for(String name:List.of("facing-mirrors","single-mirror","screen-mirror","solid-mirror"))
                    route.add(new View(name,new BlockPos(213,441,693),0,0,false));
            }
            finishCourtRoute();
            return;
        }
        if(contactWalk) {
            var at=PrisonContactWalk.EXIT;
            socket=Objects.requireNonNull(generator.socketAt(at));
            arrival=new BlockPos(socket.approachX(),socket.exitY(),socket.main().blockZ());
            var main=socket.main();
            check(generator.profile.construction().orElseThrow().version()>=7&&arrival.equals(PrisonContactWalk.START)
                    &&main.x()==1709&&main.y()==478&&main.z()==5813&&main.maxY()==898
                    &&main.key().cellX()==0&&main.key().cellZ()==2&&main.key().seed()==1795058285171725702L,
                    "remote-chamber-from-spawn");
            report.add("contactMain",new Gson().toJsonTree(main));
            command="prison enter court 213 97 726";
            report.addProperty("entryCommand",command);
            report.addProperty("node",at.toShortString());
            names=new String[]{"before-discovery","after-discovery"};
            route=List.of(new View(names[0],arrival,90,18,false),new View(names[1],arrival,90,18,false));
            return;
        }
        if (marker.has("housingTour") && marker.get("housingTour").getAsBoolean())
            require(generator.profile.construction().orElseThrow().version()>=5,"Housing tour requires construction 5 or later");
        for(int ring=0;ring<=2&&socket==null;ring++) {
            for(int x=-ring;x<=ring&&socket==null;x++)for(int z=-ring;z<=ring;z++) {
                if(Math.max(Math.abs(x),Math.abs(z))!=ring)continue;
                var candidates=generator.district(x,z).sockets();
                if(candidates.isEmpty())continue;
                socket=candidates.getFirst();
                command="prison enter "+x+" "+z;
                var target=generator.entry(x,z);
                arrival=new BlockPos(target.x(),target.y(),target.z());
                break;
            }
        }
        require(socket!=null,"No owned island in bounded review area");
        int r=socket.radius(), center=20+r;
        sky=local(0,socket.height()-2,center);
        require(generator.stateAt(sky.getX(),sky.getY(),sky.getZ()).is(PrisonContent.SKY.get()),"Court sky missing");
        report.addProperty("entryCommand",command);
        report.addProperty("quarterTurns",socket.turns());
        report.addProperty("courtRadius",r);
        report.addProperty("courtHeight",socket.height());
        report.addProperty("skyCenter",sky.toShortString());
        report.addProperty("node",local(0,1+socket.rise(),0).toShortString());
        if(galleryLanes) {
            require(generator.profile.construction().orElseThrow().version()>=7,"Three lanes require construction 7 or later");
            route=new ArrayList<>();
            pairedViews();
            finishCourtRoute();
            return;
        }
        route=List.of(
                new View("approach",local(0,1,9),0,0,false),
                new View("exit",local(0,1+socket.rise(),socket.rise()==0 ? 4 : -2),socket.rise()==0 ? 180 : 0,12,false),
                new View("court",local(0,1,center-12),0,-28,false),
                new View("west-sky",local(-5,1,center-9),0,-84,true),
                new View("east-sky",local(5,1,center-9),0,-84,true),
                new View("upper-sky",local(0,13,center+5),180,-83,true),
                new View("crossing",local(0,7,center-4),90,0,false),
                new View("housing",local(-r-13,7,center),90,0,false),
                new View("mess",local(-r-14,37,center-10),90,0,false),
                new View("kitchen",local(-r-14,37,center+11),50,10,false),
                new View("sanitation",local(r+15,7,center-28),180,20,false));
        if(generator.profile.construction().orElseThrow().version()>=4) {
            route=new ArrayList<>(route);
            int mess=route.indexOf(route.stream().filter(v->v.name().equals("mess")).findFirst().orElseThrow());
            route.addAll(mess+1,List.of(
                    new View("mess-hatch",local(-r-25,37,center-2),0,5,false),
                    new View("mess-flight",local(-r-38,43,center),180,-22,false),
                    new View("mess-overlook",local(-r-25,49,center-17),-12,13,false)));
        }
        if(generator.profile.construction().orElseThrow().version()>=5) {
            int housing=route.indexOf(route.stream().filter(v->v.name().equals("housing")).findFirst().orElseThrow());
            route.add(housing+1,new View("opposite-housing",local(r+12,7,center),-90,0,false));
            if (marker.has("housingTour") && marker.get("housingTour").getAsBoolean()) {
                var survey=generator.housing(socket);
                report.addProperty("housingRing",survey.ring());
                report.addProperty("housingProviderCells",survey.cells());
                require(survey.wings().size()==2,"Missing housing wing in accepted island plans");
                var tour=new ArrayList<View>();
                for (var wing:survey.wings()) {
                    int front=-90*wing.side();
                    if (wing.family().equals("gallery")) {
                        tour.add(interior(wing,"stacked-hall",2,0,0,front,-18));
                        tour.add(interior(wing,"upper-cells",23,12,0,0,14));
                    } else {
                        tour.add(interior(wing,"observation-booth",14,0,0,front,-8));
                        tour.add(interior(wing,"inspection-walk",20,6,-6,0,12));
                    }
                }
                route.addAll(housing+2,tour);
            }
        }
        if(socket.rise()>0) {
            route.add(new View("return-stairs",local(4,1,0),180,-22,false));
            route.add(new View("return-turn",local(-4,13,-16),0,-22,false));
            route.add(new View("return-descent",local(-4,socket.rise()+1,0),180,31,false));
        }
        if (marker.has("pairedTour") && marker.get("pairedTour").getAsBoolean()) {
            require(generator.profile.construction().orElseThrow().version()>=7,"Paired tour requires construction 7");
            route=new ArrayList<>(route);
            pairedViews();
        }
        if(marker.has("depthControl")&&marker.get("depthControl").getAsBoolean()) {
            route=new ArrayList<>(route);
            route.add(6,new View("under-crossing",local(r-6,1,center-4),0,-84,true));
        }
        if(reloadAfterTour) {
            var east=route.stream().filter(v->v.name().equals("east-sky")).findFirst().orElseThrow();
            route=new ArrayList<>(route);
            route.add(new View("east-sky-reloaded",east.feet(),east.yaw(),east.pitch(),true));
        }
        finishCourtRoute();
    }

    private void finishCourtRoute() {
        if(statusTour) {
            require(arrival.equals(local(0,1+socket.rise(),0).east(2)), "Unexpected entry tile");
            // Save away from arrival. On reopen, seeing the doorway must require entry again.
            route.add(new View("status-exit",arrival,90-90*socket.turns(),18,false));
            route.add(new View("status-corridor",local(0,1,9),180,0,false));
        }
        names=route.stream().map(View::name).toArray(String[]::new);
    }

    private void pairedViews() {
        int regions=0;
        for (int ring=0;ring<=3;ring++) for (int x=-ring;x<=ring;x++) for (int z=-ring;z<=ring;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=ring) continue;
            report.addProperty("pairedRegions",++regions);
            var candidates=generator.district(x,z).crossings();
            if (candidates.isEmpty()) continue;
            var crossing=candidates.getFirst();
            int side=crossing.lowerSide();
            var ground=new BlockPos(crossing.x(),49,crossing.z());
            report.addProperty("pairedGround",ground.toShortString());
            report.addProperty("pairedAlongX",crossing.alongX());
            report.addProperty("pairedLowerSide",side);
            var low=ground.offset(crossing.alongX() ? 0 : -11*side,6,crossing.alongX() ? 11*side : 0);
            var high=ground.offset(crossing.alongX() ? 0 : 11*side,12,crossing.alongX() ? -11*side : 0);
            int facing=(crossing.alongX() ? 0 : 90)+(side<0 ? 180 : 0)-90*socket.turns();
            route.add(new View("well-from-below",ground,facing,-86,false));
            route.add(new View("junction-stairs",low,facing+180,-25,false));
            galleryTargets.put("junction-stairs",high);
            if(galleryLanes) {
                // Lateral offsets follow the border axis, independently of
                // which end of the flight is lower. Match pairedSurvey.
                for(int lane:new int[]{-1,1}) {
                    var name=lane<0?"junction-negative":"junction-positive";
                    int dx=crossing.alongX()?lane:0,dz=crossing.alongX()?0:lane;
                    route.add(new View(name,low.offset(dx,0,dz),facing+180,-25,false));
                    galleryTargets.put(name,high.offset(dx,0,dz));
                }
            }
            route.add(new View("well-from-above",ground.above(12),facing,86,false));
            route.add(new View("junction-deck",high,facing,15,false));
            return;
        }
        throw new IllegalStateException("No paired crossing in 49 regions");
    }

    private View interior(HousingSurvey.Wing wing,String name,int depth,int rise,int across,int yaw,int pitch) {
        var point=wing.point(depth,rise,across);
        var feet=new BlockPos(point.x(),offset+point.y(),point.z());
        int relativeTurns=wing.socket().turns()-socket.turns();
        return new View(name,feet,yaw+90*relativeTurns,pitch,false);
    }

    private BlockPos local(int x,int y,int z) {
        for(int i=0;i<socket.turns();i++) {int next=-z;z=x;x=next;}
        return new BlockPos(socket.main().blockX()+x,offset+16+y,socket.main().blockZ()+z);
    }

    // Exercise the synchronized values in this disposable integrated world only.
    private static void mirrorPolicy(String name) {
        try {
            var config=Class.forName("design.inherent.reflection.Reflection");
            var depth=Class.forName("design.inherent.reflection.MirrorOptions").getDeclaredField("DEPTH");
            var mode=config.getDeclaredField("MODE");
            depth.setAccessible(true);
            mode.setAccessible(true);
            var setter=Class.forName("net.neoforged.neoforge.common.ModConfigSpec$ConfigValue")
                    .getMethod("set",Object.class);
            var flag=switch(name) {
                case "screen-mirror" -> "SCREEN";
                case "solid-mirror" -> "SOLID";
                default -> "REFLECTED";
            };
            Object choice=config.getMethod("visibility").getReturnType().getField(flag).get(null);
            if(name.equals("facing-mirrors")) {
                require(config.getMethod("visibility").invoke(null)==choice
                        && depth.get(null).getClass().getMethod("get").invoke(depth.get(null)).equals(8),"Expected default mirror policy");
            } else {
                setter.invoke(depth.get(null),1);
                setter.invoke(mode.get(null),choice);
            }
        } catch(ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    private void placePanels(BlockPos feet,Map<BlockPos,BlockState> expected) {
        var p=actor();
        // Same chunk, well below the room. A chunk-wide scan cap used to hide both panels.
        if(marker.has("lowerMirrors")) {
            var lower=PrisonContent.MIRROR.get().defaultBlockState();
            for(int x=0;x<8;x++) for(int y=0;y<8;y++)
                p.serverLevel().setBlockAndUpdate(feet.offset(x,y-48,0),lower);
        }
        // Disposable probe only. Opposed panels and a bright, asymmetric marker
        // behind the camera distinguish the first reflection from a flat shader.
        for(int sign:new int[]{-1,1}) for(int x=-2;x<=2;x++) for(int y=0;y<4;y++) {
            var at=feet.offset(x,y,3*sign);
            var state=PrisonContent.MIRROR.get().defaultBlockState().setValue(
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                    sign>0?net.minecraft.core.Direction.NORTH:net.minecraft.core.Direction.SOUTH);
            p.serverLevel().setBlockAndUpdate(at,state);
            expected.put(at,state);
        }
        var mark=feet.offset(-1,3,2);
        var orange=net.minecraft.world.level.block.Blocks.SHROOMLIGHT.defaultBlockState();
        p.serverLevel().setBlockAndUpdate(mark,orange);
        expected.put(mark,orange);
        for(int y=0;y<4;y++) {
            var at=feet.offset(1,y,-2);
            var lamp=net.minecraft.world.level.block.Blocks.SEA_LANTERN.defaultBlockState();
            p.serverLevel().setBlockAndUpdate(at,lamp);
            expected.put(at,lamp);
        }
    }

    private void pose() throws Exception {
        server(()->{
            if(courts) {
                var scene=route.get(view);
                var feet=scene.feet();
                var p=actor();
                require(p.serverLevel().dimension().equals(PrisonContent.DIMENSION),"Court arrival required");
                var expected=new HashMap<BlockPos,BlockState>();
                for(int dx:new int[]{-2,0,2})for(int dz:new int[]{-2,0,2})for(int dy:new int[]{-1,1,4}) {
                    var at=feet.offset(dx,dy,dz);
                    expected.put(at,generator.stateAt(at.getX(),at.getY(),at.getZ()));
                }
                if(scene.name().contains("mirror") && marker.has("mirrorTour")) {
                    mirrorPolicy(scene.name());
                    placePanels(feet,expected);
                }
                if(scene.sky()) {
                    var above=feet.atY(sky.getY());
                    for(var at:List.of(sky,sky.above(),above,above.above()))
                        expected.put(at,generator.stateAt(at.getX(),at.getY(),at.getZ()));
                    if(scene.name().equals("under-crossing")) {
                        var block=feet.above(5);
                        expected.put(block,generator.stateAt(block.getX(),block.getY(),block.getZ()));
                    }
                }
                if(contactWalk)expected.put(PrisonContactWalk.EXIT,PrisonContent.EXIT.get().defaultBlockState());
                else if(scene.name().equals("exit")||scene.name().equals("status-exit"))
                    expected.put(local(0,1+socket.rise(),0),PrisonContent.EXIT.get().defaultBlockState());
                int r=socket.radius(), center=20+r;
                var fittings=switch(scene.name()) {
                    case "kitchen" -> List.of(local(-r-16,37,center+17),local(-r-21,37,center+17));
                    case "mess" -> List.of(local(-r-17,37,center-6));
                    case "sanitation" -> List.of(local(r+15,7,center-31));
                    default -> List.<BlockPos>of();
                };
                for(var at:fittings) {
                    var state=generator.stateAt(at.getX(),at.getY(),at.getZ());
                    require(!state.isAir(),"Expected fitting at "+at);
                    expected.put(at,state);
                }
                if(scene.name().equals("mess")) {
                    for(var at:List.of(local(-r-44,39,center-15),local(-r-30,54,center-10),
                            local(-r-28,36,center-10),local(-r-30,39,center-22))) {
                        var state=generator.stateAt(at.getX(),at.getY(),at.getZ());
                        require(!state.isAir(),"Missing dining hall enclosure at "+at);
                        expected.put(at,state);
                    }
                }
                expectedBody=Map.copyOf(expected);
                if(scene.name().equals("grating")) {
                    var deck=feet.above(5);
                    require(expected.get(feet.above()).isAir() && generator.stateAt(deck.getX(),deck.getY(),deck.getZ())
                            ==generator.state(PrisonSpatialPlan.Material.DECK),"Expected open space below the upper grate");
                    expected.put(deck,generator.state(PrisonSpatialPlan.Material.DECK));
                    expected.put(sky,PrisonContent.SKY.get().defaultBlockState());
                    expectedBody=Map.copyOf(expected);
                    p.setGameMode(GameType.SPECTATOR);
                    p.teleportTo(p.serverLevel(),feet.getX()+.5,feet.getY(),feet.getZ()+.5,Set.of(),scene.yaw(),scene.pitch());
                    p.setDeltaMovement(Vec3.ZERO);
                    return null;
                }
                require(!expected.get(feet.below()).isAir()&&expected.get(feet.above()).isAir()
                        &&generator.stateAt(feet.getX(),feet.getY(),feet.getZ()).isAir(),"Obstructed "+scene.name());
                if(contactWalk) {
                    require(p.blockPosition().equals(arrival)&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL,
                            "Expected unadjusted survival position");
                    return null;
                }
                p.setGameMode(GameType.SURVIVAL);p.noPhysics=false;
                p.teleportTo(p.serverLevel(),feet.getX()+.5,feet.getY(),feet.getZ()+.5,Set.of(),
                        scene.yaw()+90*socket.turns(),scene.pitch());
                p.setDeltaMovement(Vec3.ZERO);p.setOnGround(true);
                return null;
            }
            PrisonSpatialPlan.Point point;float yaw,pitch;
            if(view==0) {int x=32,z=64;for(int n=0;n<plan.quarterTurns();n++){int next=255-z;z=x;x=next;}
                point=new PrisonSpatialPlan.Point(x,17,z);yaw=0;pitch=0;}
            else {point=plan.anchors().get(switch(view){case 1->"dense_middle";case 2->"hall_ground";case 3->"hall_bridge";default->"hall_high";});
                point=new PrisonSpatialPlan.Point(point.x(),point.y()+1,point.z());yaw=view==1?180:view==2?0:view==3?-90:90;pitch=view==1?5:-15;}
            var p=actor();var level=p.server.getLevel(PrisonContent.DIMENSION);
            require(p.serverLevel()==level,"Arranged views require original authorized arrival first");
            p.setGameMode(GameType.SURVIVAL);p.noPhysics=false;
            p.teleportTo(level,point.x()+.5,offset+point.y(),point.z()+.5,Set.of(),yaw+90*plan.quarterTurns(),pitch);
            p.setDeltaMovement(Vec3.ZERO);p.setOnGround(true);return null;
        });
        if(contactWalk&&view==0) {
            mc.player.setYRot(90);
            mc.player.setXRot(18);
        }
        frames=0;capturePending=true;
    }
    private void shaderState(JsonObject value,String scene) throws ReflectiveOperationException {
        if(!marker.has("expectedShader"))return;
        var expected=marker.get("expectedShader").getAsString();
        boolean enabled=!expected.equals("off");
        require(net.neoforged.fml.ModList.get().isLoaded("iris"),"Shader observation requires Iris");
        var iris=Class.forName("net.irisshaders.iris.Iris");
        var api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
        var errors=(Optional<?>)iris.getMethod("getStoredError").invoke(null);
        boolean active=(boolean)api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
        var selected=(String)iris.getMethod("getCurrentPackName").invoke(null);
        var config=iris.getMethod("getIrisConfig").invoke(null);
        boolean configured=(boolean)config.getClass().getMethod("areShadersEnabled").invoke(config);
        value.addProperty("irisActive",active);
        value.addProperty("irisEnabled",configured);
        value.addProperty("irisSelected",selected);
        value.addProperty("irisError",errors.toString());
        check(errors.isEmpty()&&configured==enabled&&active==enabled&&(!enabled||expected.equals(selected)),
                "actual-iris-state-"+scene);
    }

    // Diagnostic only. Read the actual reflected color and depth before entities
    // and after composition. Never include these frames in performance claims.
    private final Map<String,Integer> mirrorSamples=new HashMap<>();
    private void sampleMirror(RenderLevelStageEvent event) throws Exception {
        if(!capturePending || mc.level==null || view>=names.length || !names[view].contains("mirror"))return;
        boolean main=event.getCamera()==mc.gameRenderer.getMainCamera();
        String stage=event.getStage().toString();
        if(main || !(stage.endsWith("after_sky") || stage.endsWith("after_entities")
                ||stage.endsWith("after_particles")))return;
        int w=mc.getWindow().getWidth(),h=mc.getWindow().getHeight();
        if(w>384 || w<24 || h!=w/3)return;
        String tag=names[view]+"-"+window+"-"+stage.replace(':','_')+"-"+w;
        int i=mirrorSamples.merge(tag,1,Integer::sum);
        if(i>36 || (i>6 && i%3!=0))return;
        Path path=captureRoot().resolve("mirror-samples");
        Files.createDirectories(path);
        int prev=glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            var target=mc.getMainRenderTarget();
            boolean depth=stage.endsWith("after_sky");
            glBindTexture(GL_TEXTURE_2D,depth?target.getDepthTextureId():target.getColorTextureId());
            if(glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_WIDTH)!=w ||
                    glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_HEIGHT)!=h)return;
            var buffer=org.lwjgl.BufferUtils.createByteBuffer(w*h*4);
            glGetTexImage(GL_TEXTURE_2D,0,depth?GL_DEPTH_COMPONENT:GL_RGBA,depth?GL_FLOAT:GL_UNSIGNED_BYTE,buffer);
            byte[] raw=new byte[buffer.remaining()];buffer.get(raw);
            Files.write(path.resolve(tag+"-"+i+".raw"),raw);
        } finally {glBindTexture(GL_TEXTURE_2D,prev);}
    }

    private void projection(RenderLevelStageEvent event) {
        if(!finished && marker.has("mirrorSamples")) {
            try {sampleMirror(event);} catch(Exception failure){fail(failure);return;}
        }
        if(finished||!capturePending||!courts||frames<11||!route.get(view).sky()
                ||event.getCamera()!=mc.gameRenderer.getMainCamera()
                ||Math.abs(event.getProjectionMatrix().m33())>.0001f)return;
        try {
            if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)
                earlier=PrisonSkyPass.target(mc.getMainRenderTarget());
            if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL&&mc.isWindowActive()
                    &&mc.screen==null&&mc.getOverlay()==null&&mc.player!=null&&mc.level==mc.player.level()
                    &&mc.level.dimension().equals(PrisonContent.DIMENSION)) {
                access();
                sample=new PrisonSkySample(event,earlier,sky);
            }
        } catch(Exception failure) { fail(failure); }
    }

    // Disposable opposed-panel scene only. Sweep the same sub-block path in each
    // window and retain raw frame intervals, including frames with no refresh.
    private int window=-1;
    private java.lang.reflect.Field panelCount,oldestCapture,gpuCost;
    private Object mirrorBudget;
    private int retainedTexture;
    private boolean observedRefusal, observedRecovery;
    private long started,previousFrame,lastCapture;
    private java.lang.reflect.Field captureAt,captureCost,renderCount;
    private JsonArray samples;
    // Diagnostic only. Synchronous readback changes timing, so never use these frames for benchmarks.
    private void captureStrip(int index) throws Exception {
        var target=mc.getMainRenderTarget();
        int width=target.viewWidth;
        int previous=glGetInteger(org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER_BINDING);
        var bytes=org.lwjgl.system.MemoryUtil.memAlloc(width*16*4);
        try {
            org.lwjgl.opengl.GL30C.glBindFramebuffer(org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER,target.frameBufferId);
            glReadPixels(0,target.viewHeight/2-8,width,16,GL_RGBA,GL_UNSIGNED_BYTE,bytes);
            Path folder=captureRoot().resolve("motion-strips");
            if(index==0) Files.createDirectories(folder);
            byte[] data=new byte[bytes.remaining()];
            bytes.get(data);
            Files.write(folder.resolve(window+"-"+index+".rgba"),data);
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(bytes);
            org.lwjgl.opengl.GL30C.glBindFramebuffer(org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER,previous);
        }
    }

    private boolean movingMirrors() throws Exception {
        var limits=marker.getAsJsonArray("motion");
        if(window>=limits.size())return false;
        long now=System.nanoTime();
        long handle=mc.getWindow().getWindow();
        require(!mc.isPaused() && mc.isWindowActive()
                && org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(handle,org.lwjgl.glfw.GLFW.GLFW_VISIBLE)==1
                && org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(handle,org.lwjgl.glfw.GLFW.GLFW_ICONIFIED)==0,
                "Motion sweep lost active visible window");
        if(window<0) {
            var type=Class.forName("dynamic_fps.impl.config.DynamicFPSConfig");
            boolean enabled=(Boolean)type.getMethod("enabled").invoke(type.getField("INSTANCE").get(null));
            boolean disabled=(Boolean)Class.forName("dynamic_fps.impl.DynamicFPSMod").getMethod("isDisabled").invoke(null);
            check(!enabled && disabled,"active-visible-motion-dynamic-fps-disabled");
            report.addProperty("frameLimit",mc.options.framerateLimit().get());
            report.addProperty("vsync",mc.options.enableVsync().get());
            report.addProperty("renderer",org.lwjgl.opengl.GL11C.glGetString(org.lwjgl.opengl.GL11C.GL_RENDERER));
        }
        if(window<0 || now-started>=6_000_000_000L) {
            var config=Class.forName("design.inherent.reflection.Reflection");
            var depth=Class.forName("design.inherent.reflection.MirrorOptions").getDeclaredField("DEPTH");
            var mode=config.getDeclaredField("MODE");
            depth.setAccessible(true);mode.setAccessible(true);
            var setter=Class.forName("net.neoforged.neoforge.common.ModConfigSpec$ConfigValue")
                    .getMethod("set",Object.class);
            var pass=Class.forName("design.inherent.reflection.client.MirrorPass");
            captureAt=pass.getDeclaredField("next");captureAt.setAccessible(true);
            var budget=Class.forName("design.inherent.reflection.client.RenderBudget").getMethod("shared").invoke(null);
            captureCost=budget.getClass().getDeclaredField("spent");captureCost.setAccessible(true);
            try { renderCount=pass.getDeclaredField("completedViews");renderCount.setAccessible(true); }
            catch(NoSuchFieldException old) { renderCount=null; }
            if(window<0)report.add("motion",new JsonArray());
            if(window>=0 && panelCount!=null) {
                var row=report.getAsJsonArray("motion").get(window).getAsJsonObject();
                int roots=row.get("panels").getAsInt();
                int extra=row.get("extra").getAsInt();
                int drawn=extra<0?0:roots;
                require(!samples.isEmpty(),"Missing panel samples");
                int complete=0;
                for(var sample:samples)
                    if(sample.getAsJsonArray().get(4).getAsInt()==drawn) complete++;
                if(extra==0 && marker.has("refuseCapture"))
                    check(observedRefusal && observedRecovery,"refused-capture-held-and-replaced");
                row.addProperty("completeFrames",complete);
                require(complete==samples.size(),"Panel dropout at "+roots+" panels and "+extra+" extras");
                // Capture after the measured interval, before changing the fixture.
                if(extra==7 && !PrisonFrameCapture.capture(mc,captureRoot().resolve("panels-"+roots+"/frame.jpg"),
                        image->{})) return true;
            }
            MirrorPixels.samples=null;
            if(++window==limits.size()) {
                if(panelCount!=null) {
                    mirrorPolicy("solid-mirror");
                    server(()->{
                        placePanels(new BlockPos(213,441,693),new HashMap<>());
                        return null;
                    });
                    check(true,"all-panel-motion-windows");
                }
                mc.player.setPos(213.5,441,693.5);mc.player.setYRot(0);
                frames=0;
                return true;
            }
            int extra=limits.get(window).getAsInt();
            if(marker.has("panelSweep")) {
                panelCount=pass.getDeclaredField("drawnPanels");
                panelCount.setAccessible(true);
                oldestCapture=pass.getDeclaredField("oldestCapture");
                oldestCapture.setAccessible(true);
                mirrorBudget=budget;
                gpuCost=budget.getClass().getDeclaredField("gpu");
                gpuCost.setAccessible(true);
                int count=marker.getAsJsonArray("panelSweep").get(window).getAsInt();
                require(count==1 || count==2 || count==4,"Invalid panel count");
                server(()->{
                    var level=actor().serverLevel();
                    var glass=PrisonContent.MIRROR.get().defaultBlockState().setValue(
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                            net.minecraft.core.Direction.NORTH);
                    for(int x=-2;x<=2;x++) for(int y=0;y<4;y++) {
                        boolean gap=(count>=2 && x==0) || (count==4 && y==2);
                        level.setBlockAndUpdate(new BlockPos(213+x,441+y,696),
                                gap?net.minecraft.world.level.block.Blocks.STONE.defaultBlockState():glass);
                    }
                    return null;
                });
            }
            setter.invoke(depth.get(null),Math.max(1,extra+1));
            setter.invoke(mode.get(null),config.getMethod("visibility").getReturnType()
                    .getField(extra<0?"SOLID":"REFLECTED").get(null));
            var row=new JsonObject();
            if(panelCount!=null) row.addProperty("panels",marker.getAsJsonArray("panelSweep").get(window).getAsInt());
            row.addProperty("extra",extra);samples=new JsonArray();row.add("frames",samples);
            if(marker.has("holdAt") && window>=marker.get("holdAt").getAsInt()-1) {
                var rate=Class.forName("design.inherent.reflection.MirrorOptions").getDeclaredField("RATE");
                rate.setAccessible(true);
                setter.invoke(rate.get(null),15);
                row.addProperty("requestedRate",15);
                MirrorPixels.samples=new JsonArray();
                row.add("childPixels",MirrorPixels.samples);
                row.addProperty("hold",window>=marker.get("holdAt").getAsInt());
            }
            report.getAsJsonArray("motion").add(row);
            started=previousFrame=System.nanoTime();
            lastCapture=captureAt.getLong(null);
            return true;
        }
        double angle=marker.has("holdAt") && window>=marker.get("holdAt").getAsInt()
                ? 0 : (now-started)*Math.PI/1_250_000_000.0;
        mc.player.setPos(213.5+.34*Math.sin(angle),441,693.5+.20*Math.cos(angle));
        mc.player.setYRot((float)(12*Math.sin(angle)));
        long stamp=captureAt.getLong(null);
        if(now-started>=1_000_000_000L) {
            var sample=new JsonArray();
            if(marker.has("refuseCapture") && limits.get(window).getAsInt()==0 && !observedRecovery) {
                var texture=Class.forName("design.inherent.reflection.client.MirrorPass").getDeclaredField("texture");
                texture.setAccessible(true);
                int id=texture.getInt(null);
                if(!MirrorCaptureFault.refused) {
                    require(id>0,"Expected a displayed texture before capture refusal");
                    retainedTexture=id;
                    MirrorCaptureFault.armed=true;
                } else if(!observedRefusal) {
                    require(id==retainedTexture,"Lost the displayed texture after a refused capture");
                    observedRefusal=true;
                } else if(id>0 && id!=retainedTexture) observedRecovery=true;
            }
            sample.add((now-previousFrame)/1e6);
            sample.add(stamp!=lastCapture && stamp!=0?captureCost.getDouble(
                    Class.forName("design.inherent.reflection.client.RenderBudget").getMethod("shared").invoke(null))/1e6:0);
            sample.add(renderCount==null?-1:renderCount.getInt(null));
            sample.add(mc.gameRenderer.getMainCamera().getPosition().x);
            if(panelCount!=null) {
                sample.add(panelCount.getInt(null));
                sample.add(oldestCapture.getLong(null)/1e6);
                sample.add(gpuCost.getDouble(mirrorBudget)/1e6);
            }
            if(marker.has("motionStrips") && samples.size()<180) captureStrip(samples.size());
            samples.add(sample);
        }
        previousFrame=now;lastCapture=stamp;
        return true;
    }

    private void capture() {
        if(!finished&&phase==18) {
            try {
                if(phaseTicks>=2 && !report.has("openExitChat")) {
                    access();
                    require(mc.screen==historyScreen && mc.isWindowActive() && mc.getOverlay()==null,"Interrupted open chat");
                    var replies=views.get(1).getAsJsonObject().getAsJsonArray("exitReplies");
                    report.add("openExitChat",PrisonExitRows.observe(mc,replies,true));
                }
            } catch(Exception failure) { fail(failure); }
            return;
        }
        if(!finished&&(phase==16||phase==17)) {
            try {
                access();
                var row=hall.capture(mc,captureRoot());
                if(row!=null) {
                    shaderState(row,"hall-"+row.get("name").getAsString());
                    if(restroomTrial && phase==16)progress();
                }
            } catch(Exception failure) {fail(failure);}
            return;
        }
        if(!finished&&phase==15) {
            try {
                access();
                var row=ping.capture(mc,captureRoot());
                if(row!=null)shaderState(row,"ping-"+row.get("name").getAsString());
            } catch(Exception failure) {fail(failure);}
            return;
        }
        if(!finished&&phase==14) {
            try {
                access();
                var row=rations.capture(mc,captureRoot());
                if(row!=null)shaderState(row,"ration-"+row.get("action").getAsString());
            } catch(Exception failure) {fail(failure);}
            return;
        }
        if(!finished&&(phase==10||phase==13)) {
            try {
                access();
                var restored=phase==13?chalkSave.getAsJsonObject("restored"):null;
                chalk.capture(mc,captureRoot(),restored);
                if(restored!=null&&restored.has("frameSha256")&&!restored.has("irisActive"))
                    shaderState(restored,"chalk-reopen");
            } catch(Exception failure) {fail(failure);}
            return;
        }
        if(finished||!capturePending)return;
        try {
            access();if(mc.player==null||mc.level==null||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return;
            if(!mc.level.dimension().equals(PrisonContent.DIMENSION))return;
            // Let ordinary entry chat expire without mutating chat or HUD settings.
            if(courts&&(view==0||names[view].equals("status-corridor"))&&phaseTicks<205)return;
            if(statusTour&&names[view].equals("status-exit")&&phaseTicks<20)return;
            var chunk=mc.player.chunkPosition();
            for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++)
                if(mc.level.getChunkSource().getChunk(chunk.x+dx,chunk.z+dz,
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null) {frames=0;return;}
            if(courts) {
                var scene=route.get(view);
                if(!mc.player.blockPosition().equals(scene.feet())) {frames=0;return;}
                // A survey can return from a remote wing before Sodium has
                // rebuilt the dining hall. Queue idle alone can show open sky.
                if(scene.name().contains("mirror") && phaseTicks<60) { frames=0; return; }
                if(scene.name().equals("solid-mirror") && marker.has("motion") && movingMirrors())return;
                if(scene.name().equals("mess")) {
                    int r=socket.radius();
                    for(int depth:new int[]{14,22,30,38,44}) {
                        var floor=local(-r-depth,36,20+r-10);
                        if(phaseTicks<40 || !mc.levelRenderer.isSectionCompiled(floor)
                                || !mc.levelRenderer.isSectionCompiled(floor.above(18))) {
                            frames=0;return;
                        }
                    }
                }
                if(scene.sky()&&(!mc.levelRenderer.isSectionCompiled(sky)
                        ||!mc.levelRenderer.getFrustum().isVisible(new net.minecraft.world.phys.AABB(sky)))) {
                    frames=0;return;
                }
            } else if(view==4) {
                if(!wallWitnesses.isEmpty()) {
                    var observed=new JsonArray();boolean complete=true;
                    for(var at:wallWitnesses) {
                        var state=new JsonObject();state.addProperty("x",at.getX());state.addProperty("y",at.getY());state.addProperty("z",at.getZ());
                        boolean received=mc.level.getChunkSource().getChunk(at.getX()>>4,at.getZ()>>4,
                            net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)!=null;
                        boolean compiled=received&&mc.levelRenderer.isSectionCompiled(at);
                        state.addProperty("received",received);state.addProperty("compiled",compiled);
                        state.addProperty("inNativeFrustum",mc.levelRenderer.getFrustum().isVisible(new net.minecraft.world.phys.AABB(at)));
                        if(received) {
                            var actual=mc.level.getBlockState(at);
                            var expected=generator.state(plan.structure().materialAt(at.getX(),at.getY()-offset,at.getZ()));
                            require(!expected.isAir()&&actual==expected,"Selected physical wall witness differs at "+at);
                            state.addProperty("block",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(actual.getBlock()).toString());
                        }
                        complete&=received&&compiled;observed.add(state);
                    }
                    report.add("wallWitnesses",observed);
                    if(!complete) {frames=0;return;}
                }
                int width=plan.quarterTurns()%2==0?plan.hall().clearWidth():plan.hall().clearDepth();
                int depth=plan.quarterTurns()%2==0?plan.hall().clearDepth():plan.hall().clearWidth();
                int left=160-width/2,south=128-depth/2+depth;
                for(int[] sample:new int[][]{{left+8,105,south},{left-1,105,south-8},{left+8,96,south},{left+3,105,south}}) {
                    int x=sample[0],z=sample[2];
                    for(int n=0;n<plan.quarterTurns();n++){int next=255-z;z=x;x=next;}
                    var at=new net.minecraft.core.BlockPos(x,offset+sample[1],z);
                    if(mc.level.getChunkSource().getChunk(at.getX()>>4,at.getZ()>>4,
                            net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null
                            ||!mc.levelRenderer.isSectionCompiled(at)) {frames=0;return;}
                    require(mc.level.getBlockState(at)==generator.state(plan.structure().materialAt(x,sample[1],z)),
                        "Native far-wall body differs from plan at "+at);
                }
            }
            if(!mc.levelRenderer.hasRenderedAllSections()) {frames=0;return;}
            if(++frames<12)return;
            var center=mc.player.blockPosition();int samples=0;
            if(courts) {
                for(var sample:expectedBody.entrySet()) {
                    var actual=mc.level.getBlockState(sample.getKey());
                    require(actual==sample.getValue(),"Body differs at "+sample.getKey()+" expected "+sample.getValue()+" saw "+actual);
                    samples++;
                }
            } else for(int dx:new int[]{-2,0,2})for(int dz:new int[]{-2,0,2})for(int dy:new int[]{-1,1,4}) {
                var at=center.offset(dx,dy,dz);
                var expected=generator.state(plan.structure().materialAt(at.getX(),at.getY()-offset,at.getZ()));
                require(mc.level.getBlockState(at)==expected,"Native client body differs from plan at "+at);samples++;
            }
            if(contactWalk||statusTour&&names[view].startsWith("status-")) {
                boolean near=contactWalk||names[view].equals("status-exit");
                if(near)require(mc.level.getBlockState(arrival.west(2)).is(PrisonContent.EXIT.get()),
                        "Client exit missing at status view");
                if(statusView==null) {
                    statusView=new PrisonStatusView(mc,statusSnapshot(),near,report);
                    progress();
                    return;
                }
                if(!statusView.ready(mc))return;
            }
            boolean overhead=courts&&route.get(view).sky();
            var value=new JsonObject();
            value.addProperty("name",names[view]);
            value.addProperty("poseTicks",phaseTicks);
            if(names[view].equals("facing-mirrors")) {
                var pass=Class.forName("design.inherent.reflection.client.MirrorPass");
                var texture=pass.getDeclaredField("texture");
                texture.setAccessible(true);
                var targets=Class.forName("design.inherent.reflection.client.VeilMirror").getDeclaredField("targets");
                targets.setAccessible(true);
                int allocated=(int)java.util.Arrays.stream((Object[])targets.get(null)).filter(Objects::nonNull).count();
                report.addProperty("mirrorTargets",allocated);
                report.addProperty("mirrorTexture",texture.getInt(null));
                check(texture.getInt(null)>0 && allocated>=2,"opposed-mirror-targets");
            }
            if(overhead&&sample==null)return;
            if(!PrisonFrameCapture.capture(mc,captureRoot().resolve(names[view]+"/frame.jpg"),image->{
                if(overhead) {
                    report.add("pendingSky",value);
                    sample.observe(image,sky,socket.radius(),value);
                    var feet=route.get(view).feet();
                    var target=feet.atY(sky.getY());
                    boolean covered=names[view].equals("under-crossing");
                    sample.trace(mc,covered ? feet.above(5) : target,target,value);
                    value.addProperty("occlusionControl",covered);
                    value.addProperty("zenithSubmitted",NightCeiling.submitted(target));
                    PrisonSkySample.backing(mc,target,value,marker.has("ceilingSprite")
                            ? marker.get("ceilingSprite").getAsString() : "minecraft:environment/end_sky");
                    if(names[view].equals("west-sky"))west=sample;
                    if(names[view].startsWith("east-sky"))sample.compare(Objects.requireNonNull(west),value);
                    report.remove("pendingSky");
                }
            }))return;
            if(statusView!=null) {
                statusView.finish(mc,statusSnapshot(),value,captureRoot().resolve(names[view]+"/frame.jpg"));
                if(contactWalk)PrisonStatusView.refusal(mc,value,view==1);
                if(exitChatTrial)value.add("closedExitChat",PrisonExitRows.observe(mc,value.getAsJsonArray("exitReplies"),false));
                check(true,"native-chat-"+names[view]);
                statusView=null;
                report.remove("pendingStatus");
            }
            value.addProperty("x",mc.player.getX());
            value.addProperty("feetY",mc.player.getY());value.addProperty("z",mc.player.getZ());
            value.addProperty("yaw",mc.player.getYRot());value.addProperty("pitch",mc.player.getXRot());
            value.addProperty("loadedChunks",mc.level.getChunkSource().getLoadedChunksCount());
            if(galleryLanes||hallTrial)value.addProperty("clientTick",mc.player.tickCount);
            if(galleryLanes) {
                if(!value.has("status")) {
                    var frame=captureRoot().resolve(names[view]+"/frame.jpg");
                    value.addProperty("frameSha256",HexFormat.of().formatHex(
                            java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(frame))));
                }
            }
            if(contactWalk||galleryLanes) {
                value.addProperty("renderDistance",mc.options.renderDistance().get());
                value.addProperty("simulationDistance",mc.options.simulationDistance().get());
                value.addProperty("fov",mc.options.fov().get());
                value.addProperty("guiScale",mc.options.guiScale().get());
            }
            value.addProperty("completeChunkRadius",4);value.addProperty("nativeRenderQueueIdleFrames",frames);
            value.addProperty("nativeClientBodySamples",samples);
            value.addProperty("farWallCompiledSamples",!courts&&view==4?4:0);
            if(courts) {
                value.addProperty("skyWitness",route.get(view).sky());
                value.addProperty("directionalShader",NightCeiling.available());
                value.addProperty("submittedFaces",NightCeiling.submittedFaces());
                value.addProperty("queuedChunks",NightCeiling.queuedChunks());
                value.addProperty("indexedChunks",NightCeiling.indexedChunks());
                if(sky!=null)value.addProperty("skyCenterSubmitted",NightCeiling.submitted(sky));
                value.addProperty("shaderRegistrations",NightCeiling.reloads());
            }
            value.addProperty("sectionStatistics",mc.levelRenderer.getSectionStatistics());views.add(value);
            if(courts)shaderState(value,names[view]);
            if(marker.has("vanillaMoon") && sky!=null && NightCeiling.submitted(sky) && !report.has("moonRGB")) {
                var field=NightCeiling.class.getDeclaredField("shader");
                field.setAccessible(true);
                int program=((net.minecraft.client.renderer.ShaderInstance)field.get(null)).getId();
                JsonArray colors=new JsonArray();
                for(int k=0;k<64;k++) {
                    float[] color=new float[3];
                    int loc=org.lwjgl.opengl.GL20C.glGetUniformLocation(program,"SkyMoon["+k+"]");
                    require(loc>=0,"Missing moon texel");
                    org.lwjgl.opengl.GL20C.glGetUniformfv(program,loc,color);
                    for(float c:color) colors.add(Math.round(255*c));
                }
                report.add("moonRGB",colors);
                check(colors.get(0).getAsInt()==217 && colors.get(18).getAsInt()==80,"moon-crater-uniforms");
            }
            if(courts&&route.get(view).sky()) {
                if(marker.has("expectedSkySources"))
                    check(PrisonSkyPass.sources(mc,value).equals(marker.get("expectedSkySources")),
                            "winning-sky-resources-"+names[view]);
                check(value.get("backingMatches").getAsBoolean(),"stitched-ceiling-underside-"+names[view]);
                for(var pos:List.of(sky,sky.above()))
                    check(mc.level.getBlockState(pos).isCollisionShapeFullBlock(mc.level,pos),
                            "solid-overhead-"+pos.toShortString());
                check(mc.level.getBlockState(sky).getLightEmission(mc.level,sky)==0,"no-propagated-ceiling-light");
                boolean fallback=Boolean.getBoolean("skyweave_prison.staticCeiling");
                if(fallback)check(NightCeiling.released(),"static-ceiling-no-index");
                else {
                    // Keep the entire tour, including the occluded negative
                    // control, even when an earlier completed image is flat.
                    String failure=PrisonSkySample.failure(value);
                    value.addProperty("opticalControl",failure==null?"pass":failure);
                    if(failure!=null)opticalFailures.add(names[view]+" "+failure);
                    report.add("opticalFailures",opticalFailures);
                }
                check(fallback!=value.get("zenithSubmitted").getAsBoolean(),"zenith-mode-"+names[view]);
                check(fallback ? !NightCeiling.available()&&NightCeiling.submittedFaces()==0
                        : NightCeiling.available()&&NightCeiling.submitted(sky),"expected-sky-mode-"+names[view]);
            }
            Files.writeString(captureRoot().resolve(names[view]+"/view.json"),value.toString(),StandardOpenOption.CREATE_NEW);
            check(true,"completed-native-frame-"+names[view]);capturePending=false;
            progress();
        } catch(Throwable failure) {fail(failure);}
    }
    private PrisonStatusView.Snapshot statusSnapshot() throws Exception {
        var feet=route.get(view).feet();
        if(contactWalk) {
            var status=server(()->PrisonStatusView.observe(actor(),feet,PrisonContactWalk.EXIT,view==1));
            require(!status.visited(),"Contact walk requires an unvisited target");
            return status;
        }
        return server(()->PrisonStatusView.observe(actor(),feet,arrival.west(2)));
    }

    private void chalkCheckpoint(boolean restoring) throws Exception {
        var row=server(()->chalk.checkpoint(actor(),restoring));
        row.add("client",chalk.bothFaces(mc));
        row.addProperty("at",ticks);
        chalkSave.add(restoring?"restored":"saved",row);
        var prior=views.get(1).getAsJsonObject().getAsJsonObject("status");
        require(row.get("profile").equals(report.get("profile"))&&row.get("actor").equals(prior.get("actor"))
                &&row.get("world").equals(prior.get("world"))&&row.get("provider").equals(prior.get("provider")),
                "Changed Chalk world, personal discovery or provider");
    }

    private void advance() throws Exception {
        if(++view<names.length) {pose();next(2);return;}
        disconnect(5);
    }
    private void disconnect(int following) {
        if(chalkReopen)closing=new WeakReference<>(Objects.requireNonNull(mc.getSingleplayerServer()));
        // Disconnect can render synchronously. Retire the capture phase before
        // that render can call a walk which has already released its observer.
        require(!capturePending,"Disconnect during a pending spatial view");
        timing.finish(report);
        next(following);
        mc.level.disconnect();
        mc.disconnect(new TitleScreen());
        mc.setScreen(new TitleScreen());
    }
    private ServerPlayer actor() {return Objects.requireNonNull(mc.getSingleplayerServer()).getPlayerList().getPlayer(mc.player.getUUID());}
    private <T>T server(Supplier<T> work) throws Exception {return Objects.requireNonNull(mc.getSingleplayerServer()).submit(work).get(15,TimeUnit.SECONDS);}
    private void next(int value) {phase=value;phaseTicks=0;}
    private void check(boolean value,String message) {require(value,message);checks.add(message);}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private Path output() {return root.resolve(reader?"prison-spatial-client-reader.json":"prison-spatial-client.json");}
    private Path captureRoot() {return root.resolve(reader?"captures/reader":"captures/writer");}
    private void progress() throws Exception {
        diagnostic();
        var path=root.resolve(reader?"prison-spatial-client-reader-progress.json":"prison-spatial-client-progress.json");
        require(!Files.isSymbolicLink(path),"Progress path must be local");
        if (!restroomTrial) {
            Files.writeString(path,report.toString());
            return;
        }
        // An interrupted walk must leave the previous complete checkpoint
        // readable. Stream directly so the growing sample list is never
        // copied to a second complete JSON string at each camera stop.
        var pending=Files.createTempFile(root,"prison-restroom-", ".pending");
        try (var output=Files.newBufferedWriter(pending,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS)) {
            CHECKPOINT.toJson(report,output);
        }
        Files.move(pending,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }

    private void diagnostic() {
        if(statusTour||contactWalk)report.add("entryTrace",entryTrace.snapshot());
        var runtime=Runtime.getRuntime();
        report.addProperty("heapUsedBytes",runtime.totalMemory()-runtime.freeMemory());
        report.addProperty("heapMaxBytes",runtime.maxMemory());
        report.addProperty("ticks",ticks);
        report.addProperty("phase",phase);report.addProperty("phaseTicks",phaseTicks);
        report.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getName());
        report.addProperty("screenTitle",mc.screen==null?"none":mc.screen.getTitle().getString());
        report.addProperty("overlay",mc.getOverlay()==null?"none":mc.getOverlay().getClass().getName());
        report.addProperty("windowActive",mc.isWindowActive());report.addProperty("capturePending",capturePending);
        if(courts&&sky!=null) {
            report.addProperty("skyShaderAvailable",NightCeiling.available());
            report.addProperty("skySubmitted",NightCeiling.submitted(sky));
        }
        report.addProperty("captureFrames",frames);report.addProperty("view",view);
        report.addProperty("clientDimension",mc.level==null?"none":mc.level.dimension().location().toString());
        if(mc.player!=null)report.addProperty("clientPosition",mc.player.position().toString());
    }
    private void fail(Throwable failure) {if(finished)return;failure.printStackTrace();diagnostic();report.addProperty("error",failure.toString());finish();}
    private void finish() {
        if(ping!=null)ping.close();
        if(rations!=null)rations.release(mc);
        if(walk!=null||contact!=null)PrisonGalleryWalk.release(mc);
        finished=true;mc.options.keyUp.setDown(false);diagnostic();report.add("checks",checks);report.add("views",views);
        try {Files.writeString(output(),new GsonBuilder().setPrettyPrinting().create().toJson(report),StandardOpenOption.CREATE_NEW);}
        catch(Exception error) {throw new IllegalStateException("Could not retain spatial client result",error);}finally {mc.stop();}
    }
}
