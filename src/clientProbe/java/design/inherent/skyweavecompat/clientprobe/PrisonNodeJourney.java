package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.authlib.GameProfile;
import design.inherent.skyweavecompat.terrain.*;
import design.inherent.skyweaveprison.*;
import design.inherent.skyweaveprison.state.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import org.sathrek.sky_archipelago.worldgen.generator.core.SkyIslandChunkGenerator;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandFamily;

/** Original author commands and client useItemOn on actual current island terrain. */
final class PrisonNodeJourney {
    private record Target(String id,String cluster,String island,boolean satellite,int x,int z,int radius){}
    private final Minecraft mc;
    private final ConstructionChiselJourney.AccessCheck access;
    private final Path output, graph;
    private final BlockPos origin;
    private final boolean reader;
    private final GameType originalMode;
    private final JsonObject checks=new JsonObject(),observed=new JsonObject();
    private List<Target> targets;
    private int phase,ticks,index,frames;
    private boolean captured;
    private BlockPos expected,captureAt;
    private long visitStartedAt;
    private static final List<String> IDS=List.of("skyweave_test:a","skyweave_test:b","skyweave_test:c","skyweave_test:satellite");
    PrisonNodeJourney(Minecraft mc,ConstructionChiselJourney.AccessCheck access,Path output,boolean reader,JsonObject plan)throws Exception{
        this.mc=mc;this.access=access;this.output=output;this.reader=reader;
        graph=mc.gameDirectory.toPath().resolve("saves/prison-foundation/.prison-m1-graph.json");
        origin=server(()->actor().blockPosition());originalMode=server(()->actor().gameMode.getGameModeForPlayer());
        if(reader){
            if(!Files.isRegularFile(graph)||Files.size(graph)>32768)throw new IllegalStateException("M1 graph writer record missing");
            var saved=JsonParser.parseString(Files.readString(graph)).getAsJsonObject();
            checks.addProperty("savedMappingsAndPersonalStateExact",saved.get("ledger").equals(ledgerSnapshot()));
            checks.addProperty("threeDistinctMainClusters",server(()->PrisonData.get(actor().server).ledger().nodes().values().stream().filter(n->n.destination()!=null&&!n.destination().satellite()).map(n->n.destination().cluster()).distinct().count()==3));
            checks.addProperty("satelliteMappingRetained",server(()->PrisonData.get(actor().server).ledger().node(IDS.get(3)).destination().satellite()));
            phase=7;index=0;server(()->{actor().setGameMode(GameType.SURVIVAL);return null;});command("prison enter");
        }else{
            if(Files.exists(graph))throw new IllegalStateException("M1 graph already completed; use reader");
            boolean routeResume=plan.has("resumePrisonGraph203");
            boolean fullResume=routeResume||plan.has("resumePrisonGraph202");
            boolean resume=fullResume||plan.has("resumePrisonGraph201");
            if(resume){var source=mc.gameDirectory.toPath().resolve("packet-sessions/"+(routeResume?"0203":fullResume?"0202":"0201")+"/native-result.json");
                if(Files.size(source)>32768||!java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source))).equals(plan.get(routeResume?"resumePrisonGraph203":fullResume?"resumePrisonGraph202":"resumePrisonGraph201").getAsString()))throw new IllegalStateException("Original partial graph evidence changed");
                var prior=JsonParser.parseString(Files.readString(source)).getAsJsonObject();if(!prior.get("error").getAsString().contains(routeResume?"Native center crop exceeded its bound":fullResume?"Actual destination presence was not recorded":"No safe physical landing in bounded selected island target"))throw new IllegalStateException("Unexpected graph recovery scope");
                server(()->{var l=PrisonData.get(actor().server).ledger();if(l.nodes().values().stream().filter(n->n.destination()!=null).count()!=(fullResume?4:1)||!l.node(IDS.get(0)).destination().landing().equals(new NodeLedger.Position(-1120,470,542)))throw new IllegalStateException("Partial graph no longer matches retained201 mapping A");return null;});
            }else if(server(()->PrisonData.get(actor().server).ledger().nodes().values().stream().anyMatch(n->n.destination()!=null)))throw new IllegalStateException("M1 writer has partial mappings; inspect before recovery");
            targets=server(()->{
                var level=actor().serverLevel();var generator=(SkyIslandChunkGenerator)level.getChunkSource().getGenerator();
                var field=((GeologicalGenerator)(Object)generator).skyweave$field(level.getChunkSource().randomState());var settings=generator.resolvedSkyIslandSettings();var clusters=(ClusterField)(Object)field;
                var previews=field.collectIslandPreviewsInRadius(origin.getX(),origin.getZ(),8192,settings).stream().filter(p->!p.archetype().waterBased()&&p.terrainPlan()!=null)
                        .sorted(Comparator.comparingDouble(p->Math.hypot(p.x()-(double)origin.getX(),p.z()-(double)origin.getZ()))).limit(256).toList();
                var mains=previews.stream().filter(p->p.family()==IslandFamily.ANCHOR_PLATEAU).toList();
                for(var first:mains){
                    var owner=clusters.skyweave$owner(first.terrainPlan().descriptor(),settings);
                    var satellite=previews.stream().filter(p->p.family()==IslandFamily.SATELLITE&&clusters.skyweave$owner(p.terrainPlan().descriptor(),settings).equals(owner)).findFirst();
                    if(satellite.isEmpty())continue;
                    var chosen=new ArrayList<>(mains.stream().filter(p->!clusters.skyweave$owner(p.terrainPlan().descriptor(),settings).equals(owner)).limit(2).toList());
                    if(chosen.size()!=2)continue;chosen.add(0,first);var result=new ArrayList<Target>();
                    for(int i=0;i<3;i++){var p=chosen.get(i);var cell=clusters.skyweave$owner(p.terrainPlan().descriptor(),settings);String cluster="skyweave_test:cluster_"+cell.x()+"_"+cell.z();result.add(new Target(IDS.get(i),cluster,cluster,false,p.x(),p.z(),p.radius()));}
                    var p=satellite.get();result.add(new Target(IDS.get(3),result.get(0).cluster,"skyweave_test:satellite_"+p.x()+"_"+p.z(),true,p.x(),p.z(),p.radius()));return List.copyOf(result);
                }
                throw new IllegalStateException("Bounded metadata search found no three-main-plus-satellite graph");
            });
            if(resume){if(!server(()->PrisonData.get(actor().server).ledger().node(IDS.get(0)).destination().cluster().equals(targets.get(0).cluster)))throw new IllegalStateException("Metadata-selected primary A changed");index=fullResume?4:1;observed.addProperty("partialMappingsReused",fullResume?"Exact202 four mappings retained without replacement":"Exact201 landing A retained without replacement");}
        }
    }
    JsonObject tick(JsonObject row)throws Exception{
        access.check();ticks++;row.add("checks",checks);row.addProperty("nodePhase",phase);row.addProperty("nodeIndex",index);row.add("nodeObserved",observed.deepCopy());
        if(phase==0){
            if(index<targets.size()){
                var target=targets.get(index);var landing=server(()->{
                    var level=actor().serverLevel();var fake=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,new GameProfile(UUID.fromString("4a30bf2c-6712-4ffb-97ba-e53ba7eb22fd"),"PrisonAuthor"));
                    BlockPos found=null;var requested=new HashSet<Long>();var diagnostics=new JsonArray();
                    var generator=(SkyIslandChunkGenerator)level.getChunkSource().getGenerator();var settings=generator.resolvedSkyIslandSettings();
                    var field=((GeologicalGenerator)(Object)generator).skyweave$field(level.getChunkSource().randomState());
                    var offsets=new LinkedHashSet<Integer>();offsets.add(0);for(int r:new int[]{16,Math.max(24,target.radius/3),Math.max(32,target.radius/2)}){offsets.add(-r);offsets.add(r);}
                    search:for(int dx:offsets)for(int dz:offsets){
                        int x=target.x+dx,z=target.z+dz;var column=field.sampleColumnProfile(x,z,settings);if(!column.exists())continue;
                        var dominant=field.sampleDominantIslandDescriptor(x,z,settings);if(dominant==null)continue;
                        var cell=((ClusterField)(Object)field).skyweave$owner(dominant,settings);
                        if(!target.cluster.equals("skyweave_test:cluster_"+cell.x()+"_"+cell.z()))continue;
                        var ocean=field.sampleWaterArchetypeColumnProfile(x,z,settings);var river=field.sampleHydrologyColumn(x,z,settings);
                        if(ocean.water()&&ocean.fluidSurfaceY()>column.topY()||river.wet()&&river.fluidSurfaceY()>column.topY())continue;
                        long chunkKey=ChunkPos.asLong(x>>4,z>>4);if(!requested.contains(chunkKey)&&requested.size()>=32)break search;requested.add(chunkKey);
                        var chunk=level.getChunk(x>>4,z>>4);var feet=new BlockPos(x,chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15)+1,z);
                        if(PrisonServer.safe(level,fake,feet)){found=feet;break search;}
                        diagnostics.add(feet.toShortString()+" support="+level.getBlockState(feet.below())+" body="+level.getBlockState(feet)+" fixed="+PrisonHooks.fixedTerrain.test(level,feet));
                    }
                    if(found==null)throw new IllegalStateException("No safe physical island landing after bounded dry-column search "+target+" inspected="+diagnostics);
                    fake.setPos(found.getX()+.5,found.getY(),found.getZ()+.5);
                    if(!fake.blockPosition().equals(found))throw new IllegalStateException("Fake author fixture position was not applied");
                    commandOn(fake,"prison node "+(target.satellite?"bind-satellite ":"bind ")+target.id+" "+target.cluster+(target.satellite?" "+target.island:""));
                    return found;
                });
                var record=new JsonObject();record.addProperty("target",target.toString());record.addProperty("landing",landing.toShortString());record.addProperty("author","explicit server FakePlayer only; not a TCP/human second-player claim");observed.add("mapping"+index,record);index++;return null;
            }
            checks.addProperty("threeDistinctMainClusters",server(()->PrisonData.get(actor().server).ledger().nodes().values().stream().filter(n->!n.destination().satellite()).map(n->n.destination().cluster()).distinct().count()==3));
            checks.addProperty("authorStillHasNoVisitGrant",server(()->PrisonData.get(actor().server).ledger().visits().getOrDefault(UUID.fromString("4a30bf2c-6712-4ffb-97ba-e53ba7eb22fd"),Set.of()).isEmpty()));
            checks.addProperty("unvisitedControlsRemainUnvisited",server(()->{var l=PrisonData.get(actor().server).ledger();return List.of(IDS.get(2),IDS.get(3)).stream().noneMatch(id->l.visited(actor().getUUID(),l.node(id).destination().key()));}));
            // Only A and B are actually visited by the connected actor. C and its satellite remain controls.
            index=0;phase=1;ticks=0;moveToTarget(index);return null;
        }
        if(phase==1){
            var diagnostic=visitDiagnostic();observed.add("visit"+index,diagnostic);row.add("nodeObserved",observed.deepCopy());
            if(diagnostic.get("elapsedServerTicks").getAsLong()<40)return null;
            if(!server(()->PrisonData.get(actor().server).ledger().visited(actor().getUUID(),PrisonData.get(actor().server).ledger().node(IDS.get(index)).destination().key())))throw new IllegalStateException("Actual destination presence was not recorded: "+diagnostic);
            if(index++==0){moveToTarget(1);ticks=0;return null;}
            for(var id:IDS)command(actorNameCommand("prison node state "+id+" "," true true true"));
            checks.addProperty("onlyTwoPersonalDestinationsEligible",server(()->{var l=PrisonData.get(actor().server).ledger();return l.eligible(actor().getUUID(),IDS.get(0))&&l.eligible(actor().getUUID(),IDS.get(1))&&!l.eligible(actor().getUUID(),IDS.get(2))&&!l.eligible(actor().getUUID(),IDS.get(3));}));
            checks.addProperty("otherPlayerProgressSeparate",server(()->{var l=PrisonData.get(actor().server).ledger();return IDS.stream().noneMatch(id->l.eligible(UUID.fromString("4a30bf2c-6712-4ffb-97ba-e53ba7eb22fd"),id));}));
            server(()->{actor().setGameMode(GameType.SURVIVAL);return null;});index=2;command("prison enter");phase=2;ticks=0;return null;
        }
        if(phase==2){if(!bothPrison())return null;positionAtNode(index);phase=3;ticks=0;return null;}
        if(phase==3){if(ticks<10)return null;clickNode(index);phase=4;ticks=0;return null;}
        if(phase==4){
            if(ticks<30)return null;
            checks.addProperty("ineligiblePhysicalNodeRefused",bothPrison());if(!bothPrison())throw new IllegalStateException("Ineligible node transported actor");
            index=0;positionAtNode(index);phase=5;ticks=0;return null;
        }
        if(phase==5){
            if(!bothPrison())return null;
            if(ticks==1)positionAtNode(index);
            if(ticks<15)return null;
            if(!captured)return null;
            clickNode(index);phase=6;ticks=0;return null;
        }
        if(phase==6){
            if(!bothOverworld())return null;
            boolean physical=server(()->{var n=PrisonData.get(actor().server).ledger().node(IDS.get(index));return actor().blockPosition().equals(block(n.destination().landing()))&&PrisonServer.safe(actor().serverLevel(),actor(),actor().blockPosition());});
            checks.addProperty("physicalEligibleReturn"+index,physical);
            if(!physical)throw new IllegalStateException("Physical eligible node reached wrong or unsafe landing");
            if(!reader&&index++==0){command("prison enter");phase=2; // return next eligible B, rather than repeating the ineligible control
                phase=7;ticks=0;captured=false;frames=0;return null;}
            var ledger=ledgerSnapshot();if(!reader){var saved=new JsonObject();saved.add("ledger",ledger);Files.writeString(graph,new GsonBuilder().setPrettyPrinting().create().toJson(saved),StandardOpenOption.CREATE_NEW);checks.addProperty("graphWriterRecordRetained",true);}
            row.add("finalLedger",ledger);phase=9;return checks;
        }
        if(phase==7){if(!bothPrison())return null;positionAtNode(index);phase=5;ticks=0;return null;}
        throw new IllegalStateException("Unknown node phase "+phase);
    }
    void renderFrame()throws Exception{
        if(phase!=5||captured||mc.screen!=null||!mc.isWindowActive()||mc.getOverlay()!=null||captureAt==null)return;
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(captureAt));
        if(++frames<8)return;
        if(ConstructionSurfaceProbe.capture(mc,output.resolve("prison-node-"+(reader?"reader":"writer")+"-"+index).resolve("frame.jpg")))captured=true;
    }
    void reset(){var p=actor();if(!p.isAlive()||!p.serverLevel().dimension().equals(Level.OVERWORLD)||!p.getInventory().isEmpty())throw new IllegalStateException("Node journey custody not clean");p.teleportTo(origin.getX()+.5,origin.getY(),origin.getZ()+.5);p.setGameMode(originalMode);}
    private void moveToTarget(int at)throws Exception{server(()->{var d=PrisonData.get(actor().server).ledger().node(IDS.get(at)).destination();var p=block(d.landing());actor().teleportTo(p.getX()+.5,p.getY(),p.getZ()+.5);visitStartedAt=actor().serverLevel().getGameTime();return null;});}
    private JsonObject visitDiagnostic()throws Exception{return server(()->{var p=actor();var l=PrisonData.get(p.server).ledger();var d=l.node(IDS.get(index)).destination();var j=new JsonObject();j.addProperty("elapsedServerTicks",p.serverLevel().getGameTime()-visitStartedAt);j.addProperty("position",p.position().toString());j.addProperty("landing",d.landing().toString());j.addProperty("withinEight",p.distanceToSqr(Vec3.atCenterOf(block(d.landing())))<64);j.addProperty("sameDimension",p.serverLevel().dimension().location().toString().equals(d.dimension()));j.addProperty("sameProvider",PrisonServer.provider(p.serverLevel()).equals(d.provider()));j.addProperty("sameProfile",PrisonServer.profile(p.serverLevel()).equals(d.profile()));j.addProperty("safe",PrisonServer.safe(p.serverLevel(),p,block(d.landing())));j.addProperty("listed",p.server.getPlayerList().getPlayers().contains(p));j.addProperty("visited",l.visited(p.getUUID(),d.key()));return j;});}
    private void positionAtNode(int at)throws Exception{captureAt=server(()->{var p=block(PrisonData.get(actor().server).ledger().node(IDS.get(at)).position());actor().teleportTo(p.getX()+.5,p.getY(),p.getZ()+2.5);return p;});}
    private void clickNode(int at)throws Exception{var p=server(()->block(PrisonData.get(actor().server).ledger().node(IDS.get(at)).position()));mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(p),Direction.SOUTH,p,false));}
    private boolean bothPrison()throws Exception{return mc.level.dimension().equals(PrisonContent.DIMENSION)&&server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION));}
    private boolean bothOverworld()throws Exception{return mc.level.dimension().equals(Level.OVERWORLD)&&server(()->actor().serverLevel().dimension().equals(Level.OVERWORLD));}
    private JsonObject ledgerSnapshot()throws Exception{return server(()->{var l=PrisonData.get(actor().server).ledger();var j=new JsonObject();j.addProperty("world",l.world().toString());var a=new JsonArray();for(var id:IDS){var n=l.node(id);var e=new JsonObject();e.addProperty("node",n.toString());e.addProperty("personal",l.state(actor().getUUID(),id).toString());e.addProperty("visited",l.visited(actor().getUUID(),n.destination().key()));a.add(e);}j.add("nodes",a);return j;});}
    private String actorNameCommand(String prefix,String suffix){return prefix+mc.player.getGameProfile().getName()+suffix;}
    private void command(String command)throws Exception{server(()->{commandOn(actor(),command);return null;});}
    private static void commandOn(ServerPlayer p,String command){var result=new java.util.concurrent.atomic.AtomicInteger(-1);p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2).withCallback((success,value)->result.set(success?value:0)),command);if(result.get()!=1)throw new IllegalStateException("Native author action refused: "+command+" actorPosition="+p.position());}
    private ServerPlayer actor(){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    private <T>T server(Supplier<T> call)throws Exception{return mc.getSingleplayerServer().submit(call::get).get(30,TimeUnit.SECONDS);}
    private static BlockPos block(NodeLedger.Position p){return new BlockPos(p.x(),p.y(),p.z());}
}
