/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.PrisonServer;
import design.inherent.skyweaveprison.world.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

/** Fresh, separately owned structural scene. Arranged views are not a navigated route claim. */
final class ClientPrisonSpatialProbe {
    private static final String WORLD="prison-spatial-walk";
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root=mc.gameDirectory.toPath().toAbsolutePath().normalize();
    private final JsonObject marker,report=new JsonObject();
    private final JsonArray checks=new JsonArray(),views=new JsonArray();
    private final List<net.minecraft.core.BlockPos> wallWitnesses;
    private final boolean reader;
    private final String[] names={"compressed-tunnel","cell-block","hall-ground","hall-bridge","hall-high"};
    private int phase,ticks,phaseTicks,view,frames;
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
            require(marker.get("owner").getAsString().equals("prison-spatial-client")
                    &&marker.get("world").getAsString().equals(WORLD),"Wrong spatial client fixture");
            require(Files.exists(root.resolve("saves/"+WORLD))==reader&&!Files.exists(output()),
                    "Fresh writer or existing owned reader with fresh output required");
            report.addProperty("pid",ProcessHandle.current().pid());report.addProperty("passed",false);
            report.addProperty("reader",reader);
            report.addProperty("scope","Arranged native client views and short native input; no owner acceptance, continuous tour, or full modpack result");
            NeoForge.EVENT_BUS.addListener(this::tick);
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
    private void tick(ClientTickEvent.Post ignored) {
        if(finished)return;
        try {
            access();require(++ticks<4800&&++phaseTicks<1800,"Spatial client timeout at phase "+phase);
            if(ticks%100==0) {
                diagnostic();Files.writeString(root.resolve("prison-spatial-client-progress.json"),report.toString());
            }
            if(phase==0) {
                if(mc.getOverlay()!=null||!(mc.screen instanceof TitleScreen))return;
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
                mc.createWorldOpenFlows().createFreshLevel(WORLD,new LevelSettings(WORLD,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    rules,WorldDataConfiguration.DEFAULT),new WorldOptions(42,false,false),
                    registries->registries.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.withDefaultNamespace("flat")).createWorldDimensions(),new TitleScreen());
                next(1);return;
            }
            if(phase==5) {
                if(mc.getSingleplayerServer()!=null||mc.level!=null||!(mc.screen instanceof TitleScreen))return;
                check(true,"native-world-and-integrated-server-retired");report.addProperty("passed",true);finish();return;
            }
            if(reader&&phase==1&&mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen
                    &&mc.screen.getTitle().getString().equals(net.minecraft.network.chat.Component.translatable("selectWorld.backupQuestion.experimental").getString())) {
                require(!report.has("nativeExperimentalReopenConfirmed"),"Repeated experimental confirmation refused");
                require(mc.screen.children().stream().noneMatch(child->child instanceof net.minecraft.client.gui.components.Checkbox box&&box.selected()),
                        "Cache erasure is not selected");
                String label=net.minecraft.network.chat.Component.translatable("selectWorld.backupJoinSkipButton").getString();
                var button=mc.screen.children().stream().filter(child->child instanceof net.minecraft.client.gui.components.Button b&&b.active&&b.getMessage().getString().equals(label))
                        .map(child->(net.minecraft.client.gui.components.Button)child).findFirst().orElseThrow();
                report.addProperty("nativeExperimentalReopenConfirmed",true);button.onPress();return;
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
                    generator=(SpatialPrisonGenerator)level.getChunkSource().getGenerator();plan=generator.plan(0,0);offset=generator.profile.verticalOffset();
                    if(marker.has("sourceWorldProfile"))require(PrisonServer.profile(level).equals(marker.get("sourceWorldProfile").getAsString()),
                            "Existing review world has a different saved generator profile");
                    report.addProperty("profile",PrisonServer.profile(level));report.addProperty("quarterTurns",plan.quarterTurns());
                    report.addProperty("layoutRevision",generator.layoutRevision);
                    report.addProperty("hallWidth",plan.hall().clearWidth());report.addProperty("hallHeight",plan.hall().clearHeight());
                    report.addProperty("hallDepth",plan.hall().clearDepth());return null;
                });
                enter();return;
            }
            if(phase==6) {
                if(!mc.level.dimension().equals(PrisonContent.DIMENSION)
                        ||!server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION)))return;
                check(true,"native-authorized-client-and-server-arrival");pose();next(2);return;
            }
            if(!mc.level.dimension().equals(PrisonContent.DIMENSION)||!mc.isWindowActive()) {mc.options.keyUp.setDown(false);return;}
            if(phase==2) {
                if(phaseTicks<40||capturePending)return;
                if(view==0) {start=server(()->actor().position());mc.options.keyUp.setDown(true);next(3);return;}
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
                check(server(()->{
                    try {return actor().server.getCommands().getDispatcher().execute("prison enter",actor().createCommandSourceStack());}
                    catch(com.mojang.brigadier.exceptions.CommandSyntaxException failure) {throw new IllegalStateException(failure);}
                })==1,"original-prison-entry-request");
                next(6);
    }
    private void pose() throws Exception {
        server(()->{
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
        frames=0;capturePending=true;
    }
    private void capture() {
        if(finished||!capturePending)return;
        try {
            access();if(mc.player==null||mc.level==null||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return;
            if(!mc.level.dimension().equals(PrisonContent.DIMENSION))return;
            var chunk=mc.player.chunkPosition();
            for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++)
                if(mc.level.getChunkSource().getChunk(chunk.x+dx,chunk.z+dz,
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null) {frames=0;return;}
            if(view==4) {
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
            for(int dx:new int[]{-2,0,2})for(int dz:new int[]{-2,0,2})for(int dy:new int[]{-1,1,4}) {
                var at=center.offset(dx,dy,dz);
                var expected=generator.state(plan.structure().materialAt(at.getX(),at.getY()-offset,at.getZ()));
                require(mc.level.getBlockState(at)==expected,"Native client body differs from plan at "+at);samples++;
            }
            if(!PrisonFrameCapture.capture(mc,captureRoot().resolve(names[view]+"/frame.jpg")))return;
            var value=new JsonObject();value.addProperty("name",names[view]);value.addProperty("x",mc.player.getX());
            value.addProperty("feetY",mc.player.getY());value.addProperty("z",mc.player.getZ());
            value.addProperty("yaw",mc.player.getYRot());value.addProperty("pitch",mc.player.getXRot());
            value.addProperty("loadedChunks",mc.level.getChunkSource().getLoadedChunksCount());
            value.addProperty("completeChunkRadius",4);value.addProperty("nativeRenderQueueIdleFrames",frames);
            value.addProperty("nativeClientBodySamples",samples);
            value.addProperty("farWallCompiledSamples",view==4?4:0);
            value.addProperty("sectionStatistics",mc.levelRenderer.getSectionStatistics());views.add(value);
            check(true,"completed-native-frame-"+names[view]);capturePending=false;
        } catch(Throwable failure) {fail(failure);}
    }
    private void advance() throws Exception {
        if(++view<names.length) {pose();next(2);return;}
        mc.level.disconnect();mc.disconnect(new TitleScreen());mc.setScreen(new TitleScreen());next(5);
    }
    private ServerPlayer actor() {return Objects.requireNonNull(mc.getSingleplayerServer()).getPlayerList().getPlayer(mc.player.getUUID());}
    private <T>T server(Supplier<T> work) throws Exception {return Objects.requireNonNull(mc.getSingleplayerServer()).submit(work).get(15,TimeUnit.SECONDS);}
    private void next(int value) {phase=value;phaseTicks=0;}
    private void check(boolean value,String message) {require(value,message);checks.add(message);}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private Path output() {return root.resolve(reader?"prison-spatial-client-reader.json":"prison-spatial-client.json");}
    private Path captureRoot() {return root.resolve(reader?"captures/reader":"captures/writer");}
    private void diagnostic() {
        report.addProperty("phase",phase);report.addProperty("phaseTicks",phaseTicks);
        report.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getName());
        report.addProperty("screenTitle",mc.screen==null?"none":mc.screen.getTitle().getString());
        report.addProperty("overlay",mc.getOverlay()==null?"none":mc.getOverlay().getClass().getName());
        report.addProperty("windowActive",mc.isWindowActive());report.addProperty("capturePending",capturePending);
        report.addProperty("captureFrames",frames);report.addProperty("view",view);
        report.addProperty("clientDimension",mc.level==null?"none":mc.level.dimension().location().toString());
        if(mc.player!=null)report.addProperty("clientPosition",mc.player.position().toString());
    }
    private void fail(Throwable failure) {if(finished)return;failure.printStackTrace();diagnostic();report.addProperty("error",failure.toString());finish();}
    private void finish() {
        finished=true;mc.options.keyUp.setDown(false);diagnostic();report.add("checks",checks);report.add("views",views);
        try {Files.writeString(output(),new GsonBuilder().setPrettyPrinting().create().toJson(report),StandardOpenOption.CREATE_NEW);}
        catch(Exception error) {throw new IllegalStateException("Could not retain spatial client result",error);}finally {mc.stop();}
    }
}
