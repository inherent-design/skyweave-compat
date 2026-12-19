package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import design.inherent.skyweaveprison.*;
import design.inherent.skyweaveprison.state.*;
import design.inherent.skyweaveprison.world.SpatialPrisonGenerator;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.item.*;

/** M1 adapter for the existing acknowledged packet runner; owns one world in the shared runtime. */
final class PrisonFoundationJourney {
    static final Set<String> CASES = Set.of("prison_foundation_entry", "prison_foundation_reader", "prison_nodes_writer", "prison_nodes_reader", "prison_authoring", "prison_region", "prison_protection", "prison_travellers", "prison_grave_recovery");
    private static final String WORLD = "prison-foundation";
    private final Minecraft mc;
    private final JsonObject request;
    private final Path root, output, ownership;
    private final ConstructionChiselJourney.AccessCheck access;
    private final boolean create, recover;
    private int settlingTicks;
    private boolean landingSetup, recoveryQueued;
    private int recoveryTicks;
    private JsonObject landingSetupRecord;
    private BlockPos origin;
    private String selected;
    private PrisonNodeJourney nodes;
    private PrisonMaintenanceJourney maintenance;
    private PrisonTravellerJourney travellers;
    private PrisonGraveJourney grave;
    private int phase, ticks, frames;
    private boolean captured;
    private net.minecraft.nbt.ListTag inventory;
    private final JsonObject measured = new JsonObject();

    PrisonFoundationJourney(Minecraft mc, JsonObject request, Path root, Path output, ConstructionChiselJourney.AccessCheck access) throws Exception {
        this.mc=mc;this.request=request;this.root=root;this.output=output;this.access=access;
        var plan=request.getAsJsonObject("plan");create=plan.has("createPrisonWorld")&&plan.get("createPrisonWorld").getAsBoolean();recover=plan.has("recoverPrisonCreation197");
        for(var raw:plan.getAsJsonArray("cases"))if(!CASES.contains(raw.getAsJsonObject().get("id").getAsString()))throw new IllegalArgumentException("Only M1 prison cases belong to this world");
        ownership=root.resolve("prison-foundation-world.json");
        if(Files.isSymbolicLink(ownership)||!Files.isRegularFile(ownership,LinkOption.NOFOLLOW_LINKS)||Files.size(ownership)>4096)throw new IllegalStateException("Missing bounded M1 ownership declaration");
        var owner=JsonParser.parseString(Files.readString(ownership)).getAsJsonObject();
        if(!owner.get("owner").getAsString().equals("skyweave-prison-m1")||!owner.get("world").getAsString().equals(WORLD)||owner.get("seed").getAsLong()!=1527L)throw new IllegalStateException("M1 ownership differs");
        boolean exists=Files.exists(root.resolve("saves/"+WORLD));
        if(create==exists)throw new IllegalStateException("Create needs an absent world; reopen needs an existing owned world");
        if(recover){
            var prior=root.resolve("packet-sessions/0197/native-result.json");
            if(Files.size(prior)>65536||!java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(prior))).equals(plan.get("recoverPrisonCreation197").getAsString()))throw new IllegalStateException("Original creation negative changed");
            var negative=JsonParser.parseString(Files.readString(prior)).getAsJsonObject();
            if(!negative.get("error").getAsString().contains("Native fresh spawn is not a safe M1 landing")||negative.getAsJsonArray("cases").get(0).getAsJsonObject().get("actionStarted").getAsBoolean())throw new IllegalStateException("Unexpected first creation disposition");
        }
        if(!create&&!recover&&!Files.isRegularFile(root.resolve("saves/"+WORLD+"/.prison-m1-world.json")))throw new IllegalStateException("Existing world has no completed ownership admission; inspect before recovery");
    }
    void openWorld() throws Exception {
        access.check();
        if(!create){mc.createWorldOpenFlows().openWorld(WORLD,()->{throw new IllegalStateException("Owned M1 world did not reopen");});return;}
        var rules=new GameRules();rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,null);
        rules.getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0,null);
        mc.createWorldOpenFlows().createFreshLevel(WORLD,new LevelSettings(WORLD,GameType.CREATIVE,false,
                net.minecraft.world.Difficulty.PEACEFUL,true,rules,WorldDataConfiguration.DEFAULT),new WorldOptions(1527L,false,false),
                registries->registries.registryOrThrow(Registries.WORLD_PRESET).get(ResourceLocation.parse("skyweave_compat:islands_v1")).createWorldDimensions(),new TitleScreen());
    }
    boolean initialize() throws Exception {
        access.check();
        boolean inPrison=server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION));
        if(inPrison){
            var plan=request.getAsJsonObject("plan");
            boolean regionRecovery=plan.has("recoverPrisonActor206");
            if(!regionRecovery&&!plan.has("recoverPrisonActor203"))throw new IllegalStateException("Owned actor is in prison; explicit terminal-evidence recovery required");
            if(!recoveryQueued){
                var source=root.resolve("packet-sessions/"+(regionRecovery?"0206":"0203")+"/native-result.json");
                if(Files.size(source)>32768||!java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source))).equals(plan.get(regionRecovery?"recoverPrisonActor206":"recoverPrisonActor203").getAsString()))throw new IllegalStateException("Actor recovery evidence changed");
                var old=JsonParser.parseString(Files.readString(source)).getAsJsonObject();
                if(!old.get("error").getAsString().contains(regionRecovery?"Native region is not fully loaded":"Native center crop exceeded its bound")||!server(()->actor().isAlive()&&actor().getInventory().isEmpty()))throw new IllegalStateException("Unexpected actor custody for203 recovery");
                command("prison test-return -1120 470 542");recoveryQueued=true;
            }
            if(++recoveryTicks>240)throw new IllegalStateException("Explicit native actor recovery did not complete");
            return false;
        }
        if(recoveryQueued&&!mc.level.dimension().equals(Level.OVERWORLD))return false;
        if(!landingSetup){
            landingSetupRecord=server(()->{
                var p=actor();var level=p.serverLevel();var original=p.blockPosition();var value=new JsonObject();
                value.addProperty("nativeInitialPosition",original.toShortString());value.addProperty("nativeInitialSupport",level.getBlockState(original.below()).toString());
                BlockPos found=null;
                search:for(int radius=0;radius<=16;radius+=4)for(int dx=-radius;dx<=radius;dx+=4)for(int dz=-radius;dz<=radius;dz+=4){
                    if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                    int x=original.getX()+dx,z=original.getZ()+dz;var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);if(chunk==null)continue;
                    var feet=new BlockPos(x,chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15)+1,z);
                    if(PrisonServer.safe(level,p,feet)){found=feet;break search;}
                }
                if(found==null)throw new IllegalStateException("No solid safe fixture landing within16 blocks of native spawn; no new chunks requested");
                value.addProperty("selectedSolidLanding",found.toShortString());value.addProperty("kind","operator fixture placement on actual generated island, not spawn qualification");
                p.teleportTo(found.getX()+.5,found.getY(),found.getZ()+.5);return value;
            });landingSetup=true;
        }
        boolean landed=server(()->PrisonServer.safe(actor().serverLevel(),actor(),actor().blockPosition()));
        if(!landed){
            if(++settlingTicks>240)throw new IllegalStateException("Native M1 spawn did not settle onto safe terrain: "+server(()->actor().position()+" below="+actor().serverLevel().getBlockState(actor().blockPosition().below())+" motion="+actor().getDeltaMovement()));
            return false;
        }
        server(()->{
            var p=actor();if(!p.isAlive()||p.serverLevel().getSeed()!=1527L||!p.serverLevel().dimension().equals(Level.OVERWORLD))throw new IllegalStateException("Unexpected owned M1 actor/world");
            if(!(p.serverLevel().getChunkSource().getGenerator() instanceof design.inherent.skyweavecompat.terrain.GeologicalGenerator))throw new IllegalStateException("M1 requires actual current island terrain");

            if(create||recover){p.getInventory().clearContent();p.inventoryMenu.setCarried(ItemStack.EMPTY);p.inventoryMenu.sendAllDataToRemote();}
            else if(!p.getInventory().isEmpty()||!p.containerMenu.getCarried().isEmpty())throw new IllegalStateException("Reopen has unexpected inventory custody");
            origin=p.blockPosition();return null;
        });
        var marker=root.resolve("saves/"+WORLD+"/.prison-m1-world.json");
        if(create||recover){var value=JsonParser.parseString(Files.readString(ownership)).getAsJsonObject();
            if(recover)value.addProperty("recoveredCreation197",request.getAsJsonObject("plan").get("recoverPrisonCreation197").getAsString());
            value.addProperty("creationSession",request.get("sessionId").getAsString());value.addProperty("actor",mc.player.getUUID().toString());
            value.addProperty("ledgerWorld",server(()->PrisonData.get(actor().server).ledger().world().toString()));
            Files.writeString(marker,value.toString(),StandardOpenOption.CREATE_NEW);
        }else{var saved=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
            if(!saved.get("actor").getAsString().equals(mc.player.getUUID().toString())||!saved.get("ledgerWorld").getAsString().equals(server(()->PrisonData.get(actor().server).ledger().world().toString())))throw new IllegalStateException("Saved M1 actor or ledger identity changed");}
        return true;
    }
    JsonObject snapshot() throws Exception {
        var value=server(()->{var p=actor();var j=new JsonObject();j.addProperty("dimension",p.serverLevel().dimension().location().toString());
            j.addProperty("inventoryItems",items(p));j.addProperty("alive",p.isAlive());return j;});
        int count=0;for(var stack:mc.player.getInventory().items)count+=stack.getCount();for(var stack:mc.player.getInventory().armor)count+=stack.getCount();for(var stack:mc.player.getInventory().offhand)count+=stack.getCount();
        value.addProperty("clientInventoryItems",count);value.addProperty("clientAlive",mc.player.isAlive());value.addProperty("screenNone",mc.screen==null);
        value.addProperty("clientServerDimensionMatch",value.get("dimension").getAsString().equals(mc.level.dimension().location().toString()));return value;
    }
    void start(String id) throws Exception {
        access.check();selected=id;phase=0;ticks=0;frames=0;captured=false;
        if(id.equals("prison_grave_recovery")){grave=new PrisonGraveJourney(mc,access,output);return;}
        if(id.equals("prison_travellers")){travellers=new PrisonTravellerJourney(mc,access);return;}
        if(java.util.Set.of("prison_authoring","prison_region","prison_protection").contains(id)){maintenance=new PrisonMaintenanceJourney(mc,access,output,id);return;}
        if(id.startsWith("prison_nodes_")){nodes=new PrisonNodeJourney(mc,access,output,id.endsWith("reader"),request.getAsJsonObject("plan"));return;}
        if(!CASES.contains(id))throw new IllegalArgumentException("Unknown prison case");
        server(()->{
            var p=actor();origin=p.blockPosition();
            if(!PrisonServer.safe(p.serverLevel(),p,origin)||!p.getInventory().isEmpty())throw new IllegalStateException("Unexpected M1 baseline custody/landing");
            p.getInventory().setItem(0,new ItemStack(Items.IRON_SWORD));p.getInventory().setItem(38,new ItemStack(Items.IRON_CHESTPLATE));
            inventory=p.getInventory().save(new net.minecraft.nbt.ListTag());p.inventoryMenu.sendAllDataToRemote();return null;
        });
        command("prison enter");
    }
    JsonObject tick(JsonObject row) throws Exception {
        if(grave!=null)return grave.tick(row);
        if(travellers!=null)return travellers.tick(row);
        if(maintenance!=null)return maintenance.tick(row);
        if(nodes!=null)return nodes.tick(row);
        access.check();ticks++;row.addProperty("prisonPhase",phase);row.addProperty("prisonTicks",ticks);row.add("landingSetup",landingSetupRecord);
        if(phase==0){
            if(!bothPrison())return null;
            var observations=server(()->{
                var p=actor();var level=p.serverLevel();var value=new JsonObject();
                value.addProperty("actualPrisonGenerator",level.getChunkSource().getGenerator() instanceof SpatialPrisonGenerator);
                value.addProperty("actualSafeLanding",PrisonServer.safe(level,p,p.blockPosition()));
                value.addProperty("allSelectedProviderGuards",PrisonHooks.protectedProviders.containsAll(Set.of("carryon","create","sable")));
                value.addProperty("gearSurvivedEntry",inventory.equals(p.getInventory().save(new net.minecraft.nbt.ListTag())));
                return value;
            });measured.add("entry",observations);
            if(selected.equals("prison_foundation_entry")){
                for(String id:List.of("a","b","c","satellite")){
                    int dx=List.of("a","b","c","satellite").indexOf(id)*2;
                    command("prison node place skyweave_test:"+id+" "+(70+dx)+" 81 70");
                }
                measured.addProperty("fourPhysicalNodesRegistered",server(()->PrisonData.get(actor().server).ledger().nodes().size()==4));
            }else{
                measured.addProperty("fourNodesReopened",server(()->PrisonData.get(actor().server).ledger().nodes().size()==4));
            }
            phase=1;ticks=0;return null;
        }
        if(phase==1){
            if(!captured)return null;
            command("prison test-return "+origin.getX()+" "+origin.getY()+" "+origin.getZ());phase=2;ticks=0;return null;
        }
        if(phase==2){
            if(!bothOverworld())return null;
            var returned=server(()->{
                var p=actor();var j=new JsonObject();j.addProperty("samePhysicalOrigin",p.blockPosition().equals(origin));
                j.addProperty("gearSurvivedReturn",inventory.equals(p.getInventory().save(new net.minecraft.nbt.ListTag())));
                j.addProperty("safePhysicalReturn",PrisonServer.safe(p.serverLevel(),p,p.blockPosition()));return j;
            });measured.add("return",returned);row.add("prisonObserved",measured.deepCopy());
            var checks=new JsonObject();measured.entrySet().forEach(e->{if(e.getValue().isJsonObject())e.getValue().getAsJsonObject().entrySet().forEach(v->checks.add(v.getKey(),v.getValue()));else checks.add(e.getKey(),e.getValue());});
            checks.addProperty("originalCourtyardCaptured",captured);return checks;
        }
        throw new IllegalStateException("Unknown prison phase");
    }
    void renderFrame() throws Exception {
        if(grave!=null){grave.renderFrame();return;}
        if(maintenance!=null){maintenance.renderFrame();return;}
        if(nodes!=null){nodes.renderFrame();return;}
        if(phase!=1||captured||mc.screen!=null||mc.getOverlay()!=null||!mc.isWindowActive())return;
        if(++frames<8)return;
        mc.player.setYRot(150);mc.player.setXRot(10);
        var path=output.resolve("prison-"+selected+".jpg");
        if(ConstructionSurfaceProbe.capture(mc,path))captured=true;
    }
    void reset(){
        if(grave!=null){grave.reset();grave=null;return;}
        if(travellers!=null){travellers.reset();travellers=null;return;}
        if(maintenance!=null){maintenance.reset();maintenance=null;return;}
        if(nodes!=null){nodes.reset();nodes=null;return;}
        var p=actor();if(!p.isAlive()||!p.serverLevel().dimension().equals(Level.OVERWORLD)||!p.blockPosition().equals(origin))throw new IllegalStateException("M1 actor did not return; no synthetic reset");
        p.getInventory().clearContent();p.inventoryMenu.setCarried(ItemStack.EMPTY);p.inventoryMenu.sendAllDataToRemote();
    }
    void stopInput(){if(maintenance!=null)maintenance.stopInput();}
    private boolean bothPrison() throws Exception {return mc.level.dimension().equals(PrisonContent.DIMENSION)&&server(()->actor().serverLevel().dimension().equals(PrisonContent.DIMENSION));}
    private boolean bothOverworld() throws Exception{return mc.level.dimension().equals(Level.OVERWORLD)&&server(()->actor().serverLevel().dimension().equals(Level.OVERWORLD));}
    private void command(String command)throws Exception{server(()->{var p=actor();var result=new java.util.concurrent.atomic.AtomicInteger(-1);p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2).withCallback((success,value)->result.set(success?value:0)),command);if(result.get()!=1)throw new IllegalStateException("Native operator action refused: "+command+" result="+result.get());return null;});}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());if(p==null)throw new IllegalStateException("M1 actor unavailable");return p;}
    private static int items(ServerPlayer p){int n=0;for(int i=0;i<p.getInventory().getContainerSize();i++)n+=p.getInventory().getItem(i).getCount();return n;}
    private <T>T server(Supplier<T> action)throws Exception{return mc.getSingleplayerServer().submit(action::get).get(15,TimeUnit.SECONDS);}
}
