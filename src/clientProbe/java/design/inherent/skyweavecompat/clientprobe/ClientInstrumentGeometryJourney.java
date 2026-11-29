/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import top.theillusivec4.curios.api.CuriosApi;

/** Actual registered HUD and original query consumers; fixture world/equipment only. */
final class ClientInstrumentGeometryJourney {
    private static final List<String> CASES=List.of("main-solid","off-slab","helmet-water","curio-head","main-void","no-instrument","hidden-gui","inventory-gui","debug-gui","main-return");
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final JsonArray hud,queries,draws=new JsonArray(),cases=new JsonArray(),serverStages=new JsonArray();
    private JsonObject currentDraw,state;
    private CompletableFuture<JsonObject> pending;
    private CompletableFuture<Void> hover;
    private net.minecraft.client.gui.screens.Screen inventoryOwner;
    private int index,warmup=-1,ticks,frames,startFrame;
    private boolean captureRequested,capturePending,captureDone;
    private boolean initialHide,initialDebug,baselineSelected;

    ClientInstrumentGeometryJourney(Path root,JsonObject report,JsonArray hud,JsonArray queries) {
        this.root=root;this.report=report;this.hud=hud;this.queries=queries;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post event)->frames++);
        report.add("instrumentNativeDraws",draws);report.add("instrumentGeometryCases",cases);report.add("instrumentGeometryServerStages",serverStages);
        report.addProperty("instrumentScope","Actual original registered HUD tick/draw, copied native text arguments and original clip forwarding in owned static columns. Main/off/helmet/CuriosHead eligibility, solid/slab/fluid/void and visibility gates; no Sable moving body, new dimensions, reconnect, physical equipment input or universal performance claim.");
    }

    void draw(boolean after,boolean active) {
        if(mc.player==null || mc.level==null)return;
        if(!after) {
            currentDraw=new JsonObject();currentDraw.addProperty("actorTick",mc.player.tickCount);currentDraw.addProperty("x",mc.player.getX());currentDraw.addProperty("active",active);
            currentDraw.addProperty("hideGui",mc.options.hideGui);currentDraw.addProperty("debug",mc.gui.getDebugOverlay().showDebugScreen());currentDraw.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getSimpleName());currentDraw.add("lines",new JsonArray());
        } else if(currentDraw!=null) {
            report.add("instrumentLastNativeDraw",currentDraw.deepCopy());
            if(warmup>=0){check(draws.size()<2400,"Native measured HUD draw bound exceeded");draws.add(currentDraw);}
            currentDraw=null;
        }
    }
    void line(Component text) {
        if(currentDraw==null)return;
        var row=new JsonObject();row.addProperty("text",text.getString());
        if(text.getContents() instanceof TranslatableContents t) {
            row.addProperty("key",t.getKey());var args=new JsonArray();for(var arg:t.getArgs())args.add(arg.toString());row.add("arguments",args);
        }
        currentDraw.getAsJsonArray("lines").add(row);
    }

    boolean tick() throws Exception {
        check(mc.isSameThread() && !mc.isPaused(),"Instrument geometry lost its live owner");check(++ticks<1000,"Instrument geometry deadline in "+CASES.get(Math.min(index,CASES.size()-1)));
        if(!baselineSelected){initialHide=mc.options.hideGui;initialDebug=mc.gui.getDebugOverlay().showDebugScreen();check(!initialHide && !initialDebug,"Geometry fixture requires its visible/non-debug baseline");baselineSelected=true;}
        if(ticks%20==0 && mc.player!=null){
            var progress=new JsonObject();progress.addProperty("case",CASES.get(Math.min(index,CASES.size()-1)));progress.addProperty("ticks",ticks);progress.addProperty("warmup",warmup);
            progress.addProperty("x",mc.player.getX());progress.addProperty("y",mc.player.getY());progress.addProperty("noGravity",mc.player.isNoGravity());progress.addProperty("creativeFlying",mc.player.getAbilities().flying);
            progress.addProperty("onGround",mc.player.onGround());progress.addProperty("mayfly",mc.player.getAbilities().mayfly);progress.addProperty("hoverPublished",hover!=null);
            progress.addProperty("instrumentActive",com.diggydwarff.parachutist.InstrumentEquipment.active(mc.player));progress.addProperty("queryRows",queries.size());progress.addProperty("measuredDrawRows",draws.size());
            if(state!=null)progress.add("serverSetup",state.deepCopy());if(!hud.isEmpty())progress.add("lastHud",hud.get(hud.size()-1).deepCopy());
            Files.writeString(root.resolve("instrument-geometry-progress.json"),progress.toString());
        }
        if(capturePending)return false;
        if(index==CASES.size()) {
            restore();report.addProperty("instrumentGeometryPassed",true);
            var result=new JsonObject();result.add("stages",serverStages);result.addProperty("passed",serverStages.size()==CASES.size());result.addProperty("scope","Owned server world/equipment arrangement and original native slot admission only; client HUD/query results are separate");
            Files.writeString(root.resolve("instrument-geometry-server.json"),result.toString());return true;
        }
        String name=CASES.get(index);double x=index*32+.5;
        if(pending==null && state==null) {pending=setup(index);return false;}
        if(state==null) {if(!pending.isDone())return false;state=pending.join();pending=null;serverStages.add(state.deepCopy());}
        if(hover==null) {
            if(!mc.player.getAbilities().mayfly || mc.player.onGround())return false;
            // Separate fixture admission from initial login/grounded movement. No HUD state is changed.
            mc.player.getAbilities().flying=true;mc.player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);mc.player.onUpdateAbilities();
            hover=new CompletableFuture<>();var actor=mc.player.getUUID();
            mc.getSingleplayerServer().execute(()->{try {
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(actor);check(p!=null,"Hover actor disappeared");
                p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);p.connection.teleport(x,130,.5,0,0);hover.complete(null);
            }catch(Throwable failure){hover.completeExceptionally(failure);}});return false;
        }
        if(!hover.isDone())return false;hover.join();
        if(Math.abs(mc.player.getX()-x)>1e-6 || Math.abs(mc.player.getY()-130)>1e-6 || !mc.level.hasChunkAt(mc.player.blockPosition()) || !sourceReady(name))return false;
        if(warmup<0) {
            restore();if(name.equals("hidden-gui"))mc.options.hideGui=true;
            if(name.equals("inventory-gui")){mc.setScreen(new InventoryScreen(mc.player));inventoryOwner=mc.screen;check(inventoryOwner instanceof InventoryScreen || inventoryOwner instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen,"Native inventory owner missing");}
            if(name.equals("debug-gui"))mc.gui.getDebugOverlay().toggleOverlay();
            warmup=mc.player.tickCount;startFrame=frames;return false;
        }
        if(mc.player.tickCount<warmup+22)return false;
        double ground=name.equals("off-slab")?100.5:name.equals("curio-head")?91:101;
        if(name.equals("helmet-water")) {var pos=new BlockPos(index*32,110,0);var fluid=mc.level.getFluidState(pos);check(!fluid.isEmpty(),"Native fluid input missing");ground=110+fluid.getShape(mc.level,pos).max(Direction.Axis.Y);}
        boolean active=!name.equals("no-instrument"),known=active&&!name.equals("main-void");
        var settled=new ArrayList<JsonObject>();for(var v:hud) {var row=v.getAsJsonObject();if(row.get("after").getAsBoolean() && row.get("actorTick").getAsInt()>=warmup+6 && Math.abs(row.get("x").getAsDouble()-x)<1e-6)settled.add(row);}
        check(settled.size()>=12,"Insufficient settled native HUD ticks");
        for(var row:settled) {
            check(row.get("active").getAsBoolean()==active && row.get("instrumentActive").getAsBoolean()==active,"Native HUD equipment eligibility differs");
            double actual=Double.parseDouble(row.get("groundY").getAsString());
            check(known?Math.abs(actual-ground)<1e-6:Double.isNaN(actual),"Native sampled geometry differs in "+name+": "+actual+" expected "+ground);
            check(row.get("y").getAsDouble()==130 && Math.abs(row.get("descent").getAsDouble())<1e-8,"World Y or stationary descent changed");
        }
        var q=new ArrayList<JsonObject>();for(var v:queries) {var row=v.getAsJsonObject();if(row.get("actorTick").getAsInt()>=warmup+6 && Math.abs(row.get("x").getAsDouble()-x)<1e-6)q.add(row);}
        check(active?q.size()>=2:q.isEmpty(),"Native query eligibility/count differs");
        for(int i=0;i<q.size();i++) {
            var row=q.get(i);check(row.get("blockMode").getAsString().equals("COLLIDER") && row.get("fluidMode").getAsString().equals("ANY"),"Native ray mode differs");
            check(row.get("toY").getAsDouble()==mc.level.getMinBuildHeight() && Math.abs(row.get("fromY").getAsDouble()-130.01)<1e-8,"Native ray frame/endpoints differ");
            check(row.get("loadedChunksBefore").getAsInt()==row.get("loadedChunksAfter").getAsInt(),"Native query changed delivered client chunk count");
            check(known?row.get("hitType").getAsString().equals("BLOCK") && Math.abs(row.get("hitY").getAsDouble()-ground)<1e-6:row.get("hitType").getAsString().equals("MISS"),"Original ray result differs");
            if(i>0)check(row.get("actorTick").getAsInt()-q.get(i-1).get("actorTick").getAsInt()==5,"Native stable sample cadence differs");
        }
        boolean visible=active && !Set.of("hidden-gui","inventory-gui","debug-gui").contains(name);
        var d=new ArrayList<JsonObject>();for(var v:draws) {var row=v.getAsJsonObject();if(row.get("actorTick").getAsInt()>=warmup+8 && Math.abs(row.get("x").getAsDouble()-x)<1e-6)d.add(row);}
        check(frames-startFrame>=20 && (!visible || d.size()>=12),"Insufficient actual render progress/native HUD frames");
        String height=known?String.format(Locale.ROOT,"%.1f m",130-ground):"—";
        for(var row:d) {
            var lines=row.getAsJsonArray("lines");check(lines.size()==(visible?3:0),"Native HUD visibility/line count differs in "+name);
            if(visible) {argument(lines,0,"hud.parachutist.height",height);argument(lines,1,"hud.parachutist.descent","0.0 m/s");argument(lines,2,"hud.parachutist.world_y","130.0");}
        }
        if(Set.of("main-solid","helmet-water","main-void","inventory-gui").contains(name) && !captureRequested) {
            captureRequested=true;capturePending=true;
            Screenshot.grab(root.toFile(),"instrument-"+name+".png",mc.getMainRenderTarget(),message->mc.execute(()->{captureDone=Files.isRegularFile(root.resolve("screenshots/instrument-"+name+".png"));capturePending=false;}));return false;
        }
        if(captureRequested)check(captureDone,"Instrument geometry capture failed");
        var result=new JsonObject();result.addProperty("case",name);result.addProperty("source",state.get("source").getAsString());result.addProperty("active",active);result.addProperty("knownClearance",known);result.addProperty("expectedGroundY",Double.toString(ground));result.addProperty("heightText",height);result.addProperty("nativeTicks",settled.size());result.addProperty("nativeQueries",q.size());result.addProperty("nativeDraws",d.size());result.addProperty("actualFrameProgress",frames-startFrame);result.addProperty("visible",visible);
        long max=0;for(var row:q)max=Math.max(max,row.get("elapsedNanos").getAsLong());result.addProperty("maxObservedClipNanos",max);cases.add(result);
        restore();index++;state=null;hover=null;warmup=-1;captureRequested=captureDone=false;return false;
    }
    private boolean sourceReady(String name) {
        var item=ResourceLocation.parse(name.equals("helmet-water")||name.equals("curio-head")?"parachutist:parachutist_goggles":"parachutist:handheld_altimeter");
        ItemStack stack=name.equals("helmet-water")?mc.player.getItemBySlot(EquipmentSlot.HEAD):name.equals("curio-head")?com.diggydwarff.parachutist.CuriosCompat.goggles(mc.player):name.equals("off-slab")?mc.player.getOffhandItem():mc.player.getMainHandItem();
        return name.equals("no-instrument")?!com.diggydwarff.parachutist.InstrumentEquipment.active(mc.player):BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(item);
    }
    private CompletableFuture<JsonObject> setup(int n) {
        var future=new CompletableFuture<JsonObject>();var server=mc.getSingleplayerServer();check(server!=null,"Owned geometry server required");var actor=mc.player.getUUID();
        server.execute(()->{try {
            var p=server.getPlayerList().getPlayer(actor);check(server.getPlayerCount()==1 && p!=null && p.getGameProfile().getName().equals("E0WingProbe"),"Wrong geometry actor");
            p.setGameMode(GameType.CREATIVE);p.getAbilities().flying=true;p.onUpdateAbilities();p.setNoGravity(true);p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            p.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);p.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
            var head=CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("head").orElseThrow().getStacks();head.setStackInSlot(0,ItemStack.EMPTY);
            String name=CASES.get(n),source="main";var held=BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:handheld_altimeter")).getDefaultInstance();var goggles=BuiltInRegistries.ITEM.get(ResourceLocation.parse("parachutist:parachutist_goggles")).getDefaultInstance();
            if(name.equals("off-slab")){p.setItemSlot(EquipmentSlot.OFFHAND,held);source="off";}
            else if(name.equals("helmet-water")){p.setItemSlot(EquipmentSlot.HEAD,goggles);source="helmet";}
            else if(name.equals("curio-head")){check(head.isItemValid(0,goggles),"Native Head admission refused goggles");head.setStackInSlot(0,goggles);source="Curios Head";}
            else if(name.equals("no-instrument"))source="none";else p.setItemSlot(EquipmentSlot.MAINHAND,held);
            var level=p.serverLevel();int x=n*32;
            for(int y=level.getMinBuildHeight();y<=130;y++)level.setBlock(new BlockPos(x,y,0),Blocks.AIR.defaultBlockState(),2);
            if(!name.equals("main-void"))level.setBlock(new BlockPos(x,name.equals("curio-head")?90:100,0),(name.equals("off-slab")?Blocks.STONE_SLAB:Blocks.STONE).defaultBlockState(),3);
            if(name.equals("main-solid"))level.setBlock(new BlockPos(x,115,0),Blocks.COBWEB.defaultBlockState(),2);
            if(name.equals("helmet-water"))level.setBlock(new BlockPos(x,110,0),Blocks.WATER.defaultBlockState(),3);
            p.connection.teleport(x+.5,130,.5,0,0);
            var row=new JsonObject();row.addProperty("case",name);row.addProperty("source",source);row.addProperty("serverTick",server.getTickCount());row.addProperty("x",x+.5);row.addProperty("y",130);row.addProperty("headSlotSize",head.getSlots());row.addProperty("minY",level.getMinBuildHeight());row.addProperty("maxY",level.getMaxBuildHeight());future.complete(row);
        }catch(Throwable failure){future.completeExceptionally(failure);}});return future;
    }
    private void restore() {mc.options.hideGui=initialHide;if(mc.gui.getDebugOverlay().showDebugScreen()!=initialDebug)mc.gui.getDebugOverlay().toggleOverlay();if(inventoryOwner!=null){check(mc.screen==inventoryOwner,"Fixture inventory owner replaced unexpectedly");mc.player.closeContainer();inventoryOwner=null;}}
    private static void argument(JsonArray lines,int i,String key,String expected) {var row=lines.get(i).getAsJsonObject();check(row.get("key").getAsString().equals(key) && row.getAsJsonArray("arguments").get(0).getAsString().equals(expected),"Native displayed instrument value differs: "+row);}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
