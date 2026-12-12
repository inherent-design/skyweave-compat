/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.pockyl.handson_fishing.rod.RodData;
import com.pockyl.handson_fishing.rod.RodTackle;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** One user-requested course in the existing task world. Stops setup and leaves the game to the user. */
final class ClientReviewPark {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root=mc.gameDirectory.toPath();
    private final JsonObject input,report=new JsonObject();
    private final Map<BlockPos,BlockState> layout=new LinkedHashMap<>();
    private final List<Station> stations=new ArrayList<>();
    private final List<String> omitted=new ArrayList<>();
    private CompletableFuture<Void> pending;
    private boolean opened,done;
    private int ready;
    private DoughPullPreview dough;
    private AerialPoseIntake aerial;
    private record Station(int number,String title,int x,int z,String[] directions,List<ItemStack> items) {}

    ClientReviewPark(){
        try{
            input=read("human-review-park-input.json");var host=read("building-authoring-fixture.json");var world=read("animation-packet-world.json");
            require(Boolean.getBoolean("skyweave_compat.probe.humanReviewPark")&&input.get("owner").getAsString().equals("skyweave-animation-review")&&host.get("interactive").getAsBoolean()&&!host.get("packet").getAsBoolean(),"Marked interactive human review required");
            require(world.get("world").getAsString().equals("animation-packet-flat")&&world.get("floor").getAsInt()==-61&&Files.isRegularFile(root.resolve("saves/animation-packet-flat/level.dat"),LinkOption.NOFOLLOW_LINKS),"Only existing owned flat world is admitted");
            NeoForge.EVENT_BUS.addListener(this::tick);
        }catch(Exception e){throw new IllegalStateException("Human review park admission refused",e);}
    }
    private void tick(ClientTickEvent.Post event){
        if(done)return;
        try{
            authorized();
            if(input.has("sourceCensusOnly")&&input.get("sourceCensusOnly").getAsBoolean()){
                require(mc.level==null&&mc.getSingleplayerServer()==null,"Title-only census refuses an already open world");
                if(!(mc.screen instanceof TitleScreen)||mc.getOverlay()!=null||++ready<40)return;
                report.add("worldAvSourceCensus",WorldAvSourceCensus.capture(mc));
                report.addProperty("status","WORLD_AV_SOURCE_CENSUS_READY");report.addProperty("runId",input.get("runId").getAsString());
                report.addProperty("worldMounted",false);report.addProperty("scope","Native parsed settings and actual resource precedence only; no world/player/effect mutation or animation acceptance.");
                write();done=true;mc.stop();return;
            }
            if(!opened&&mc.screen instanceof TitleScreen&&mc.getOverlay()==null){opened=true;mc.createWorldOpenFlows().openWorld("animation-packet-flat",()->mc.setScreen(new TitleScreen()));return;}
            if(mc.level==null||mc.player==null||mc.getSingleplayerServer()==null||mc.screen!=null||mc.getOverlay()!=null)return;
            if(input.has("aerialPoseIntake")&&input.get("aerialPoseIntake").getAsBoolean()){
                if(++ready<40)return;
                if(aerial==null)aerial=new AerialPoseIntake(mc,input.get("runId").getAsString());
                if(!aerial.tick())return;
                report.add("aerialPoseIntake",aerial.report);report.addProperty("runId",input.get("runId").getAsString());
                report.addProperty("status",aerial.report.has("error")?"AERIAL_POSE_INTAKE_REFUSED":"AERIAL_POSE_INTAKE_READY");write();done=true;mc.stop();return;
            }
            if(pending==null){
                if(++ready<40)return;
                var bindings=new JsonObject();for(var key:mc.options.keyMappings){var row=new JsonObject();row.addProperty("input",key.saveString());row.addProperty("modifier",key.getKeyModifier().name());row.addProperty("label",key.getTranslatedKeyMessage().getString());bindings.add(key.getName(),row);}report.add("actualBindings",bindings);
                pending=CompletableFuture.runAsync(()->{try{authorized();if(reusing())reuse();else build();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());return;
            }
            if(!pending.isDone())return;pending.join();
            if(!reusing()&&mc.player.position().distanceToSqr(new net.minecraft.world.phys.Vec3(68.5,-60,24.5))>.01)return;
            if(!reusing()){mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;mc.options.pauseOnLostFocus=false;}
            dough=new DoughPullPreview(mc,()->true);
            report.addProperty("status","HUMAN_REVIEW_PARK_READY");report.addProperty("runId",input.get("runId").getAsString());report.addProperty("world","animation-packet-flat");
            report.addProperty("automation","Setup stopped permanently; original gameplay and user input now own all actions. Course and item supplies intentionally retained. No automatic shutdown or qualification claims.");
            report.addProperty("dough","Private unaccepted v4 trial selected for this human review only; not installed in the product candidate.");
            write();done=true;
            mc.player.displayClientMessage(Component.literal("Review park ready. Follow yellow arrows: tools → flight → grapple → optics → dough → horn → umbrella → fishing. Empty-hand click signs for lifts and mode switches."),false);
        }catch(Throwable e){done=true;if(aerial!=null)aerial.abort();report.addProperty("status","SETUP_REFUSED_GAME_LEFT_OPEN");report.addProperty("error",e.toString());try{write();}catch(Exception ignored){} }
    }
    private boolean reusing(){return input.has("reuseBuiltPark")&&input.get("reuseBuiltPark").getAsBoolean();}
    private void reuse()throws Exception{
        var prior=read("human-review-park-built.json");
        require(prior.get("status").getAsString().equals("HUMAN_REVIEW_PARK_READY")&&prior.get("runId").equals(input.get("builtRunId"))&&prior.get("world").getAsString().equals("animation-packet-flat"),"Prior built course marker differs");
        var server=mc.getSingleplayerServer();var p=server.getPlayerList().getPlayer(mc.player.getUUID());
        require(p!=null&&server.getPlayerCount()==1&&p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a"),"Only owned single actor admitted");
        var rows=prior.getAsJsonArray("stations");require(rows.size()==8,"Expected eight existing stations");
        for(var row:rows){var xyz=row.getAsJsonObject().get("chest").getAsString().split(",");var pos=new BlockPos(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));require(p.serverLevel().getBlockEntity(pos) instanceof ChestBlockEntity&&p.serverLevel().getBlockEntity(pos.offset(2,0,0)) instanceof SignBlockEntity&&p.serverLevel().getBlockEntity(pos.offset(3,0,0)) instanceof SignBlockEntity,"Existing station missing: "+pos);}
        report.add("stations",rows.deepCopy());report.addProperty("reusedExistingCourse",true);report.addProperty("playerAndCourseMutations",0);
    }
    private void build()throws Exception{
        var server=mc.getSingleplayerServer();var p=server.getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&server.getPlayerCount()==1&&p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a"),"Only owned single actor admitted");
        require(p.getInventory().isEmpty()&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Refuse existing player custody");
        var w=p.serverLevel(); // Existing entities remain untouched; only preflighted terrain cells are edited.
        // Every fixture cell is preflighted before any placement. The rest of the world is untouched.
        for(int x=64;x<=122;x++)for(int z=14;z<=72;z++)if(x<=66||x>=120||z<=16||z>=70)put(x,-61,z,Blocks.SMOOTH_STONE);
        for(int x=68;x<=116;x++)for(int dz=-1;dz<=1;dz++){put(x,-61,24+dz,Blocks.YELLOW_CONCRETE);put(x,-61,60+dz,Blocks.YELLOW_CONCRETE);}
        for(int z=24;z<=60;z++)for(int dx=-1;dx<=1;dx++){put(68+dx,-61,z,Blocks.YELLOW_CONCRETE);put(116+dx,-61,z,Blocks.YELLOW_CONCRETE);}
        for(int x=72;x<=112;x+=8){put(x,-60,24,Blocks.YELLOW_CARPET);put(x-1,-60,23,Blocks.YELLOW_CARPET);put(x-1,-60,25,Blocks.YELLOW_CARPET);}
        for(int x=112;x>=72;x-=8){put(x,-60,60,Blocks.YELLOW_CARPET);put(x+1,-60,59,Blocks.YELLOW_CARPET);put(x+1,-60,61,Blocks.YELLOW_CARPET);}
        add(1,"CREATE / SABLE",72,20,new String[]{"Tools first: FP/F5","Use, aim up/down","Try loose wood only","Report wrong fired pose"},items("create:wrench","create:extendo_grip","create:potato_cannon","simulated:creative_physics_staff","simulated:laser_pointer","minecraft:potato"));
        add(2,"CANOPY / GLIDE",88,20,new String[]{"Equip native slots","Use current controls","Compare fall / open","Click LIFT sign"},items("parachutist:parachute","parachutist:wingsuit","grapplemod:long_fall_boots","minecraft:cooked_beef"));
        add(3,"GRAPPLE MOTION",104,20,new String[]{"Hook wall / beam","Swing then release","FP and F5 body","Function already OK"},items("grapplemod:grappling_hook","grapplemod:long_fall_boots"));
        add(4,"OPTICS",112,36,new String[]{"Use while grounded","Then falling / canopy","Check hands and HUD","Do not retest function"},items("minecraft:spyglass","parachutist:handheld_altimeter","parachutist:parachutist_goggles","create:goggles"));
        add(5,"DOUGH TRIAL",112,56,new String[]{"PRIVATE trial v4","Hold ~1.5s, release","FP and F5; swap hand","Review fit / motion"},items("kaleidoscope_cookery:raw_dough"));
        var horn=Items.GOAT_HORN.getDefaultInstance();horn.set(DataComponents.INSTRUMENT,w.registryAccess().registryOrThrow(Registries.INSTRUMENT).getHolderOrThrow(ResourceKey.create(Registries.INSTRUMENT,ResourceLocation.withDefaultNamespace("ponder_goat_horn"))));
        add(6,"HORN",100,56,new String[]{"Hold Use; then stop","FP then front F5","Swap main / offhand","Grip and release"},List.of(horn));
        add(7,"UMBRELLA",88,56,new String[]{"Hold Use on ground","Then drop over pool","Release during fall","Grip + body pose"},items("artifacts:umbrella"));
        var rod=item("handson_fishing:rod");RodData.setReel(rod,item("handson_fishing:wooden_reel"));var tackle=RodTackle.slots(rod);tackle.setStackInSlot(RodTackle.HOOK,item("handson_fishing:iron_hook"));tackle.setStackInSlot(RodTackle.LINE,new ItemStack(Items.STRING));tackle.setStackInSlot(RodTackle.BOBBER,item("handson_fishing:cork_float"));require(RodData.missing(rod)==null,"Review rod is not natively complete");
        add(8,"FISHING GRIP",72,56,new String[]{"Cast into north pool","Charge / release / reel","FP then F5 grip","Line not under review"},List.of(rod));
        // A loose tool sample, rope anchors, a lift and generous water landings.
        for(int x=74;x<=76;x++)for(int z=18;z<=20;z++)put(x,-58,z,Blocks.OAK_PLANKS);
        layout.put(new BlockPos(73,-60,18),BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:shaft")).defaultBlockState());
        for(int y=-60;y<=-37;y++)put(90,y,28,Blocks.STONE_BRICKS);
        for(int x=85;x<=91;x++)for(int z=25;z<=31;z++)put(x,-37,z,Blocks.SMOOTH_STONE);
        for(int x=85;x<=91;x++)put(x,-36,25,Blocks.OAK_FENCE);
        for(int z=25;z<=30;z++){put(85,-36,z,Blocks.OAK_FENCE);put(91,-36,z,Blocks.OAK_FENCE);}
        for(int x=82;x<=98;x++)for(int z=33;z<=47;z++){put(x,-63,z,Blocks.STONE);put(x,-62,z,Blocks.WATER);put(x,-61,z,Blocks.WATER);put(x,-60,z,Blocks.AIR);}
        for(int y=-60;y<=-45;y++)for(int z=27;z<=43;z++)put(110,y,z,(y+z)%2==0?Blocks.WHITE_CONCRETE:Blocks.BLUE_CONCRETE);
        for(int x=99;x<=109;x++)put(x,-46,34,Blocks.OAK_LOG);
        for(int x=69;x<=79;x++)for(int z=42;z<=50;z++){put(x,-63,z,Blocks.STONE);put(x,-62,z,Blocks.WATER);put(x,-61,z,Blocks.WATER);put(x,-60,z,Blocks.AIR);}
        for(var s:stations){layout.put(new BlockPos(s.x,-60,s.z),Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.SOUTH));layout.put(new BlockPos(s.x+2,-60,s.z),Blocks.OAK_SIGN.defaultBlockState());layout.put(new BlockPos(s.x+3,-60,s.z),Blocks.OAK_SIGN.defaultBlockState());}
        for(var pos:List.of(new BlockPos(68,-60,20),new BlockPos(70,-60,20),new BlockPos(88,-60,24),new BlockPos(88,-36,29),new BlockPos(88,-60,58),new BlockPos(66,-60,58)))layout.put(pos,Blocks.OAK_SIGN.defaultBlockState());
        for(var e:layout.entrySet()){var old=w.getBlockState(e.getKey());require(w.getBlockEntity(e.getKey())==null&&(old.isAir()||old.is(Blocks.GRASS_BLOCK)||old.is(Blocks.DIRT)||old.is(Blocks.STONE)||old.is(Blocks.BEDROCK)),"Refuse occupied course cell "+e.getKey()+" "+old);}
        authorized();for(var e:layout.entrySet())w.setBlock(e.getKey(),e.getValue(),3);
        var stationRows=new JsonArray();for(var s:stations){var chest=(ChestBlockEntity)w.getBlockEntity(new BlockPos(s.x,-60,s.z));require(chest!=null&&chest.isEmpty(),"New course chest missing/occupied");for(int i=0;i<s.items.size();i++){var stack=s.items.get(i).copy();if(stack.is(Items.POTATO)||stack.is(Items.COOKED_BEEF)||BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("kaleidoscope_cookery:raw_dough"))stack.setCount(32);chest.setItem(i,stack);}chest.setChanged();
            sign(w,new BlockPos(s.x+2,-60,s.z),new String[]{s.number+". "+s.title,s.directions[0],s.directions[1],s.directions[2]},null);sign(w,new BlockPos(s.x+3,-60,s.z),new String[]{s.directions[3],"Report station + view","OK / wrong / skip","Follow yellow path"},null);
            var r=new JsonObject();r.addProperty("station",s.number);r.addProperty("title",s.title);r.addProperty("chest",s.x+",-60,"+s.z);var ids=new JsonArray();for(var stack:s.items)ids.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());r.add("items",ids);stationRows.add(r);
        }
        sign(w,new BlockPos(68,-60,20),new String[]{"#6 REVIEW PARK","1-4 tools / aerial","5-8 focused hand fit","Original gameplay"},null);
        sign(w,new BlockPos(70,-60,20),new String[]{"CLICK: SURVIVAL","Native action states","No automatic tests","F5 changes view"},"gamemode survival @s");
        sign(w,new BlockPos(88,-60,24),new String[]{"CLICK: LIFT +24m","Equip canopy first","Step SOUTH to pool","Use bound deploy key"},"tp @s 88.5 -36 28.5 0 15");
        sign(w,new BlockPos(88,-36,29),new String[]{"SOUTH: water below","Open / close / fall","Watch F5 body pose","Click: ground return"},"tp @s 88.5 -60 24.5 0 0");
        sign(w,new BlockPos(88,-60,58),new String[]{"CLICK: UMBRELLA","Lift over deep pool","Hold / release Use","Return via water edge"},"tp @s 88.5 -36 40.5 0 15");
        sign(w,new BlockPos(66,-60,58),new String[]{"CLICK: CREATIVE","For physics staff","Loose wood sample only","Switch back at start"},"gamemode creative @s");
        report.add("stations",stationRows);report.add("omittedOptionalItems",new Gson().toJsonTree(omitted));report.addProperty("declaredFixtureBlocks",layout.size());report.addProperty("region","x64..122,z14..72; native floor and declared pool depths only");
        p.setGameMode(GameType.SURVIVAL);p.connection.teleport(68.5,-60,24.5,-90,10);server.saveEverything(false,true,false);
    }
    private void add(int n,String title,int x,int z,String[] text,List<ItemStack> items){stations.add(new Station(n,title,x,z,text,items));for(int dx=-3;dx<=3;dx++)for(int dz=-2;dz<=2;dz++)put(x+dx,-61,z+dz,n<=4?Blocks.LIGHT_BLUE_CONCRETE:Blocks.ORANGE_CONCRETE);}
    private List<ItemStack> items(String... ids){var out=new ArrayList<ItemStack>();for(var id:ids){var key=ResourceLocation.parse(id);if(!BuiltInRegistries.ITEM.containsKey(key)||BuiltInRegistries.ITEM.get(key)==Items.AIR){omitted.add(id);continue;}out.add(item(id));}return out;}
    private ItemStack item(String id){var key=ResourceLocation.parse(id);require(BuiltInRegistries.ITEM.containsKey(key)&&BuiltInRegistries.ITEM.get(key)!=Items.AIR,"Missing required course item: "+id);return BuiltInRegistries.ITEM.get(key).getDefaultInstance();}
    private void put(int x,int y,int z,Block block){layout.put(new BlockPos(x,y,z),block.defaultBlockState());}
    private void sign(net.minecraft.server.level.ServerLevel w,BlockPos pos,String[] lines,String command){var tile=w.getBlockEntity(pos);require(tile instanceof SignBlockEntity,"Course sign missing: "+pos);var sign=(SignBlockEntity)tile;var text=new SignText();for(int i=0;i<4;i++){var line=Component.literal(lines[i]);if(command!=null)line.withStyle(style->style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,command)));text=text.setMessage(i,line);}sign.setText(text,true);sign.setText(text,false);sign.setWaxed(true);sign.setChanged();w.sendBlockUpdated(pos,w.getBlockState(pos),w.getBlockState(pos),3);}
    private JsonObject read(String name)throws Exception{var p=root.resolve(name);require(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&Files.size(p)<256*1024,"Missing/oversized review marker "+name);return JsonParser.parseString(Files.readString(p)).getAsJsonObject();}
    private void authorized()throws Exception{var lease=read("animation-review-lease.json");require(input.get("runId").equals(lease.get("runId"))&&lease.get("expiresEpochMillis").getAsLong()>System.currentTimeMillis(),"Human setup lease expired/changed");}
    private void write()throws Exception{Files.writeString(root.resolve("human-review-park-result.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report)+"\n");}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
