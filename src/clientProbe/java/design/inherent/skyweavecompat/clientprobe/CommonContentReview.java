/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Common native authority and selected resource consumers; no provider field or clock mutation. */
final class CommonContentReview {
    final JsonObject report = new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final BlockPos cake, water;
    private final JsonArray stages = new JsonArray();
    private CompletableFuture<Void> pending;
    private int phase, ticks;
    private long since;
    private boolean ready, done;
    private Vec3 priorPosition;
    private float priorYaw, priorPitch, health;
    private CameraType priorCamera;
    private GameType priorMode;
    private CompoundTag priorFood;
    private int priorCakeStat;

    CommonContentReview(Minecraft mc, int floor, LanternPhysicsReview.Access access, Path output) {
        this.mc=mc; this.access=access; this.output=output;
        cake=new BlockPos(12,floor+1,8); water=new BlockPos(17,floor+1,8);
        report.add("stages",stages);
        report.addProperty("scope","Real ServerPlayer Survival native gameMode.useItemOn/destroyBlock APIs, original NeoForge/Amendments handlers and native client publication. Declared unpaid cake/pool/pad plus 1cake/1plank inputs; direct server API is not wire, OS click, break-duration, full final-mesh, remote or all food compatibility acceptance. Current registry cake eligibility and sign models, selected 3D lily CPU native-model consumer and native stored-state restoration are observed.");
    }
    boolean tick() throws Exception {
        if(done)return true;
        access.check(); require(++ticks<2400,"Content review tick bound; preserve fixture");report.addProperty("phase",phase);
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(phase==0){
            require(mc.screen==null&&!mc.options.keyUse.isDown()&&!mc.options.keyAttack.isDown(),"Content review refuses existing screen/input");
            priorPosition=mc.player.position();priorYaw=mc.player.getYRot();priorPitch=mc.player.getXRot();priorCamera=mc.options.getCameraType();priorMode=mc.gameMode.getPlayerMode();
            resources();
            pending=server(()->{
                var p=actor();empty();quiet();require(p.getActiveEffects().isEmpty(),"Content review refuses existing effects");health=p.getHealth();priorFood=new CompoundTag();p.getFoodData().addAdditionalSaveData(priorFood);priorCakeStat=stat();
                var candidates=new JsonArray();var bases=new TreeSet<String>();
                for(var block:BuiltInRegistries.BLOCK){
                    if(block instanceof CakeBlock){var row=new JsonObject();String id=BuiltInRegistries.BLOCK.getKey(block).toString();row.addProperty("id",id);row.addProperty("class",block.getClass().getName());candidates.add(row);if(!id.startsWith("amendments:"))bases.add(id);}
                }
                report.add("nativeCakeBlocks",candidates);
                var registry=Class.forName("net.mehvahdjukaar.amendments.common.CakeRegistry").getField("INSTANCE").get(null);var admitted=new JsonArray();
                for(Object type:(Collection<?>)registry.getClass().getMethod("getValues").invoke(registry)){var block=(Block)type.getClass().getField("cake").get(type);admitted.add(BuiltInRegistries.BLOCK.getKey(block).toString());}
                report.add("nativeAdmittedCakeBases",admitted);
                require(bases.equals(Set.of("minecraft:cake"))&&admitted.size()==1&&admitted.get(0).getAsString().equals("minecraft:cake"),"Unexpected custom cake eligibility; inspect before conversion testing");
                require(option("CommonConfigs","DOUBLE_CAKES")&&option("CommonConfigs","DIRECTIONAL_CAKE")&&option("CommonConfigs","LILY_PADS_ON"),"Selected native content options differ");
                var tag=TagKey.create(Registries.BLOCK,ResourceLocation.parse("amendments:bubble_column_passable"));var actualTag=new JsonObject();
                for(String metal:List.of("andesite","brass","copper")){String id="create:"+metal+"_scaffolding";boolean member=BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState().is(tag);actualTag.addProperty(id,member);require(member,"Built ResourcePatches tag not admitted "+id);}report.add("builtResourceTagMembership",actualTag);
                var w=p.serverLevel();require(w.getBlockState(cake.below()).is(Blocks.STONE),"Cake floor differs");
                for(int y=0;y<3;y++)require(w.getBlockState(cake.above(y)).isAir()&&w.getBlockEntity(cake.above(y))==null,"Cake fixture occupied");
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){require(w.getBlockState(water.offset(x,-1,z)).is(Blocks.STONE),"Lily floor differs");for(int y=0;y<3;y++)require(w.getBlockState(water.offset(x,y,z)).isAir()&&w.getBlockEntity(water.offset(x,y,z))==null,"Lily fixture occupied");}
                p.setGameMode(GameType.SURVIVAL);p.connection.teleport(12.5,cake.getY(),5.5,0,20);
                w.setBlock(cake,Blocks.CAKE.defaultBlockState(),3);
                p.getFoodData().setFoodLevel(20);var before=w.getBlockState(cake);int stat=stat();var result=use(cake);
                require(w.getBlockState(cake).equals(before)&&stat()==stat&&p.getFoodData().getFoodLevel()==20,"Full-hunger cake refusal changed outcome");record("native_full_hunger_refusal",result.toString());
                p.getInventory().setItem(0,new ItemStack(Items.CAKE));p.getInventory().selected=0;p.inventoryMenu.broadcastChanges();
                result=use(cake);var stacked=w.getBlockState(cake);require(stacked.getBlock().getClass().getName().equals("net.mehvahdjukaar.amendments.common.block.DoubleCakeBlock")&&stacked.getValue(CakeBlock.BITES)==0&&p.getMainHandItem().isEmpty(),"Native stacking/cost differs");record("native_two_cakes_one_block",result.toString());
                p.getFoodData().setFoodLevel(12);int beforeStat=stat();result=use(cake);
                require(w.getBlockState(cake).getBlock()==stacked.getBlock()&&w.getBlockState(cake).getValue(CakeBlock.BITES)==1&&p.getFoodData().getFoodLevel()==14&&stat()==beforeStat+1&&p.getActiveEffects().isEmpty(),"Native cake slice food/stat/effect differs");
                record("native_one_slice",result.toString());
                var encoded=NbtUtils.writeBlockState(w.getBlockState(cake));var decoded=NbtUtils.readBlockState(w.holderLookup(Registries.BLOCK),encoded);require(decoded.equals(w.getBlockState(cake)),"Cake native state serialization differs");report.addProperty("cakeSavedState",encoded.toString());
                p.getFoodData().setFoodLevel(20);before=w.getBlockState(cake);stat=stat();result=use(cake);require(w.getBlockState(cake).equals(before)&&stat()==stat,"Bitten cake full-hunger refusal differs");record("native_bitten_full_hunger_refusal",result.toString());
                require(p.getInventory().isEmpty()&&p.containerMenu.getCarried().isEmpty(),"Unknown cake custody");w.setBlock(cake,Blocks.AIR.defaultBlockState(),3);p.getFoodData().readAdditionalSaveData(priorFood);
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)w.setBlock(water.offset(x,0,z),x==0&&z==0?Blocks.WATER.defaultBlockState():Blocks.GLASS.defaultBlockState(),3);
                w.setBlock(water.above(),Blocks.LILY_PAD.defaultBlockState(),3);p.getInventory().setItem(0,new ItemStack(Items.OAK_PLANKS));p.inventoryMenu.broadcastChanges();p.connection.teleport(17.5,water.getY(),5.5,0,20);
                result=use(water.above());require(p.getMainHandItem().isEmpty()&&w.getBlockState(water.above()).is(Blocks.OAK_PLANKS),"Native lily block placement/cost differs");record("native_lily_place_one_plank",result.toString());since=w.getGameTime();
            });mc.options.setCameraType(CameraType.FIRST_PERSON);phase=1;return false;
        }
        if(phase==1){
            if(!ready){pending=server(()->{if(actor().serverLevel().getGameTime()-since<20)return;var w=actor().serverLevel();var be=w.getBlockEntity(water);require(be!=null&&held(be).is(Blocks.LILY_PAD)&&w.getBlockState(water.above()).is(Blocks.OAK_PLANKS),"Native stored lily differs");var saved=be.saveWithFullMetadata(w.registryAccess());var copy=BlockEntity.loadStatic(water,w.getBlockState(water),saved,w.registryAccess());require(copy!=null&&held(copy).equals(held(be)),"Native lily BE save/load differs");report.addProperty("storedLilyFullBe",saved.toString());ready=true;});return false;}
            var be=mc.level.getBlockEntity(water);if(be==null||!held(be).is(Blocks.LILY_PAD)||!mc.level.getBlockState(water.above()).is(Blocks.OAK_PLANKS))return false;
            lilyModel(be);capture("stored-lily");
            pending=server(()->{require(actor().gameMode.destroyBlock(water.above()),"Native Survival block destroy refused");actor().connection.teleport(17.5,water.getY()+1.05,8.5,180,30);since=actor().serverLevel().getGameTime();});ready=false;phase=2;return false;
        }
        if(phase==2){
            if(!ready){pending=server(()->{
                var w=actor().serverLevel();if(w.getGameTime()-since<30)return;
                require(w.getBlockState(water).is(Blocks.WATER)&&w.getBlockEntity(water)==null&&w.getBlockState(water.above()).is(Blocks.LILY_PAD),"Native pad/water restoration differs");
                int count=count(Items.OAK_PLANKS);if(count==0&&w.getGameTime()-since<100)return;
                require(count==1&&actor().getInventory().getItem(0).is(Items.OAK_PLANKS)&&actor().getInventory().getItem(0).getCount()==1,"Native plank pickup/custody differs");
                for(int i=1;i<actor().getInventory().getContainerSize();i++)require(actor().getInventory().getItem(i).isEmpty(),"Unexpected item after native pickup");quiet();require(stat()==priorCakeStat+1,"Unexpected cake-stat changes");record("native_lily_restored_and_plank_recovered","original Survival destroy, scheduled restoration and natural collision pickup");ready=true;
            });return false;}
            require(mc.level.getBlockState(water.above()).is(Blocks.LILY_PAD)&&mc.level.getBlockState(water).is(Blocks.WATER),"Client pad restoration differs");capture("restored-lily");
            pending=server(()->{
                var w=actor().serverLevel();quiet();require(count(Items.OAK_PLANKS)==1&&actor().containerMenu.getCarried().isEmpty(),"Custody changed before fixture retirement");
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(x!=0||z!=0)require(w.getBlockState(water.offset(x,0,z)).is(Blocks.GLASS)&&w.getBlockEntity(water.offset(x,0,z))==null,"Lily enclosure changed");
                actor().getInventory().setItem(0,ItemStack.EMPTY);actor().inventoryMenu.broadcastChanges();
                w.setBlock(water.above(),Blocks.AIR.defaultBlockState(),2);w.setBlock(water,Blocks.AIR.defaultBlockState(),3);
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(x!=0||z!=0)w.setBlock(water.offset(x,0,z),Blocks.AIR.defaultBlockState(),3);
                actor().setGameMode(priorMode);actor().getFoodData().readAdditionalSaveData(priorFood);actor().connection.teleport(priorPosition.x,priorPosition.y,priorPosition.z,priorYaw,priorPitch);
            });mc.options.setCameraType(priorCamera);phase=3;return false;
        }
        if(phase==3){
            if(!mc.player.getInventory().isEmpty()||mc.gameMode.getPlayerMode()!=priorMode||mc.player.position().distanceToSqr(priorPosition)>.1)return false;
            pending=server(()->{empty();quiet();var w=actor().serverLevel();require(w.getBlockState(cake).isAir()&&w.getBlockEntity(cake)==null&&actor().getHealth()==health,"Content actor/cake reset differs");for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int y=0;y<3;y++)require(w.getBlockState(water.offset(x,y,z)).isAir()&&w.getBlockEntity(water.offset(x,y,z))==null,"Lily fixture remains");report.addProperty("reset","Cake AIR, entire27-cell lily volume AIR/BE0, original mode/position/camera/food inputs, health/effects intact, inventory/cursor/drops0. Original EAT_CAKE_SLICE +1 retained; no stat rewrite or particle clear.");});phase=4;return false;
        }
        if(phase==4){report.addProperty("status","pass_native_content_apis_cost_refusal_stored_state_resources_and_reset");done=true;return true;}
        throw new IllegalStateException("Unknown content phase");
    }
    private void resources() throws Exception {
        var out=new JsonObject();for(String path:List.of("models/block/lily_pad.json","blockstates/cake.json")){var id=ResourceLocation.withDefaultNamespace(path);var resource=mc.getResourceManager().getResourceOrThrow(id);try(var stream=resource.open()){byte[] bytes=stream.readAllBytes();require(bytes.length<128*1024,"Resource intake size bound");var row=new JsonObject();row.addProperty("sourcePack",resource.sourcePackId());row.addProperty("sha256",digest(bytes));out.add(path,row);if(path.contains("lily_pad"))require(resource.sourcePackId().contains("skyweave-visual-patches"),"Unexpected lily model owner");}}
        report.add("selectedResources",out);var signs=new JsonArray();var cls=Class.forName("net.mehvahdjukaar.amendments.configs.ClientConfigs");var predicate=cls.getMethod("isPixelConsistentSign",BlockState.class);int count=0;
        for(var block:BuiltInRegistries.BLOCK)if(block instanceof SignBlock){require(++count<256,"Sign census bound");var state=block.defaultBlockState();boolean eligible=(Boolean)predicate.invoke(null,state);var model=mc.getBlockRenderer().getBlockModel(state);var row=new JsonObject();row.addProperty("id",BuiltInRegistries.BLOCK.getKey(block).toString());row.addProperty("nativePixelEligible",eligible);row.addProperty("renderShape",state.getRenderShape().toString());row.addProperty("missingModel",model==mc.getModelManager().getMissingModel());row.addProperty("quads",quads(state,null).size());signs.add(row);if(eligible)require(state.getRenderShape()==RenderShape.MODEL&&model!=mc.getModelManager().getMissingModel()&&row.get("quads").getAsInt()>0,"Eligible sign model unavailable "+row.get("id"));}
        require(count>0,"No native sign census");report.add("nativeSignModels",signs);
    }
    private void lilyModel(BlockEntity be) throws Exception {
        var state=mc.level.getBlockState(water);var source=quads(Blocks.LILY_PAD.defaultBlockState(),null);var transformed=quads(state,be);require(source.size()>2&&source.size()==transformed.size(),"Stored lily lost selected3D quads");var property=state.getProperties().stream().filter(p->p.getName().equals("extended")).findFirst().orElseThrow();boolean extended=state.getValue((net.minecraft.world.level.block.state.properties.BooleanProperty)property);double offset=((Number)((Supplier<?>)Class.forName("net.mehvahdjukaar.amendments.configs.ClientConfigs").getField("LILY_OFFSET").get(null)).get()).doubleValue();double dy=1+(extended?0:offset),maxError=0;
        for(int q=0;q<source.size();q++){var a=source.get(q);var b=transformed.get(q);require(a.getSprite()==b.getSprite()&&a.getTintIndex()==b.getTintIndex()&&a.getDirection()==b.getDirection(),"Stored lily sprite/tint/face differs");var av=a.getVertices();var bv=b.getVertices();require(av.length==bv.length,"Stored lily vertex format differs");int stride=av.length/4;for(int i=0;i<av.length;i++){int axis=i%stride;if(axis<3){double err=Math.abs(Float.intBitsToFloat(bv[i])-Float.intBitsToFloat(av[i])-(axis==1?dy:0));maxError=Math.max(maxError,err);require(err<2e-6,"Stored lily geometry differs");}else require(av[i]==bv[i],"Stored lily UV/color/normal differs");}}
        int expected=mc.getBlockColors().getColor(Blocks.LILY_PAD.defaultBlockState(),mc.level,water,0);int actual=mc.getBlockColors().getColor(state,mc.level,water,0);require(actual==expected,"Stored lily biome tint differs");var row=new JsonObject();row.addProperty("quads",source.size());row.addProperty("nativeYOffset",dy);row.addProperty("maxVertexError",maxError);row.addProperty("tint",actual);row.addProperty("boundary","Explicit native baked-model CPU consumer with actual published BE/modeldata; not final Sodium/GPU mesh proof");report.add("storedLilyModel",row);
    }
    private List<BakedQuad> quads(BlockState state,BlockEntity be){var model=mc.getBlockRenderer().getBlockModel(state);var result=new ArrayList<BakedQuad>();var directions=new ArrayList<Direction>(Arrays.asList(Direction.values()));directions.add(null);for(var d:directions){var random=RandomSource.create(0);result.addAll(be==null?model.getQuads(state,d,random):model.getQuads(state,d,random,model.getModelData(mc.level,water,state,be.getModelData()),RenderType.cutout()));}return result;}
    private InteractionResult use(BlockPos pos){var p=actor();return p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));}
    private BlockState held(BlockEntity be)throws Exception{return(BlockState)be.getClass().getMethod("getHeldBlock").invoke(be);}
    private boolean option(String kind,String field)throws Exception{return Boolean.TRUE.equals(((Supplier<?>)Class.forName("net.mehvahdjukaar.amendments.configs."+kind).getField(field).get(null)).get());}
    private int stat(){return actor().getStats().getValue(Stats.CUSTOM.get(Stats.EAT_CAKE_SLICE));}
    private int count(Item item){int n=0;for(int i=0;i<actor().getInventory().getContainerSize();i++){var s=actor().getInventory().getItem(i);if(s.is(item))n+=s.getCount();}return n;}
    private void record(String stage,String result){var p=actor();var r=new JsonObject();r.addProperty("stage",stage);r.addProperty("nativeResult",result);r.addProperty("cakeState",p.serverLevel().getBlockState(cake).toString());r.addProperty("waterState",p.serverLevel().getBlockState(water).toString());r.addProperty("aboveWater",p.serverLevel().getBlockState(water.above()).toString());r.addProperty("inventory",p.getInventory().save(new ListTag()).toString());r.addProperty("food",p.getFoodData().getFoodLevel());r.addProperty("cakeStat",stat());stages.add(r);}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Content actor unavailable");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Content review requires empty custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(10,cake.getY()-1,5,20,cake.getY()+5,12)).isEmpty(),"Content review refuses nearby drops");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception error){throw new IllegalStateException(error);}},mc.getSingleplayerServer());}
    private static String digest(byte[] bytes)throws Exception{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
    private void capture(String name)throws Exception {try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Content frame bound");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Content frame size bound");Files.write(output.resolve("content-"+name+".jpg"),bytes.toByteArray(),StandardOpenOption.CREATE_NEW);}}
    private static void require(boolean yes,String why){if(!yes)throw new IllegalStateException(why);}
}
