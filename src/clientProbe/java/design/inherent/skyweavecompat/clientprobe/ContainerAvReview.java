/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.ref.WeakReference;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Native container interactions and read-only model submission/channel witnesses. */
public final class ContainerAvReview {
    private static volatile ContainerAvReview active;
    private static final ThreadLocal<BlockEntity> DRAW = new ThreadLocal<>();
    private static final List<Block> BLOCKS=List.of(Blocks.CHEST,Blocks.TRAPPED_CHEST,Blocks.SHULKER_BOX,Blocks.CHEST);
    private record SoundRef(WeakReference<SoundInstance> sound,JsonObject row) {}
    final JsonObject report;
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final BlockPos pos;
    private final JsonArray cases=new JsonArray(),failures=new JsonArray();
    private final List<SoundRef> sounds=new ArrayList<>();
    private final Set<String> drawKeys=new HashSet<>();
    private CompletableFuture<Void> pending;
    private JsonObject row;
    private BlockState before,floorState,fixture;
    private Vec3 position;
    private float yaw,pitch,health;
    private int xp,food,index,phase,age,ticks,drawCount,customCount,playerMenuSlot;
    private GameType mode;
    private ItemStack payload;
    private volatile boolean serverCondition;
    private boolean done;
    private final boolean modelOnly=Boolean.getBoolean("skyweave_compat.probe.containerModelOnly187");

    ContainerAvReview(Minecraft mc,int floor,LanternPhysicsReview.Access access,Path output,JsonObject report)throws Exception{
        this.mc=mc;this.access=access;this.output=output;this.report=report;pos=new BlockPos(32,floor+1,4);
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.containerAv")&&mc.getSingleplayerServer()!=null,"Explicit integrated container review required");
        for(var e:Map.of("fwa","1.3.10","entity_model_features","3.3.16","neoforge","21.1.265").entrySet())require(net.neoforged.fml.ModList.get().getModContainerById(e.getKey()).map(m->m.getModInfo().getVersion().toString().equals(e.getValue())).orElse(false),"Container provider differs: "+e.getKey());
        var settings=Class.forName("fr.madu59.fwa.config.SettingsManager");
        for(String name:List.of("MOD_TOGGLE","CHEST_EASING","SHULKERBOX_STATE")){var option=settings.getField(name).get(null);report.addProperty(name,String.valueOf(option.getClass().getMethod("getValue").invoke(option)));}
        require(report.get("MOD_TOGGLE").getAsString().equals("true")&&report.get("CHEST_EASING").getAsString().equals("DEFAULT")&&report.get("SHULKERBOX_STATE").getAsString().equals("false"),"Expected native Fresh delegation is not effective");
        var winners=new JsonObject();report.add("resources",winners);
        for(String path:List.of("emf/cem/chest.jem","emf/cem/trapped_chest.jem","optifine/cem/shulker_box.jem")){
            boolean chest=path.startsWith("emf/");String expectedPack=chest?"file/skyweave-visual-patches-0.1.0.zip":"file/FA+Objects-v2.1.2.zip";
            String expectedSHA=chest?"5dde65efaa9088eb24cab2448638d222056926f59160ecd097ec74df1facfaf8":"574e04c68cef61fb6550e39ae6516b816c942af1ffc66a2a07a33dbbae5ed9b5";
            var resource=mc.getResourceManager().getResource(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft",path)).orElseThrow();var winner=new JsonObject();winners.add(path,winner);winner.addProperty("sourcePackId",resource.sourcePackId());
            try(var input=resource.open()){String sha=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(input.readAllBytes()));winner.addProperty("sha256",sha);require(resource.sourcePackId().equals(expectedPack)&&sha.equals(expectedSHA),"Container resource differs: "+path+" "+winner);}
        }
        report.add("cases",cases);report.add("coverageFailures",failures);
        report.addProperty("modelOnly187",modelOnly);
        report.addProperty("scope","Original native use ray, menu quick moves and close; complete named single-stack custody, actual scoped ModelPart compile entrances and native sound-channel lifetime. No OS input, final encoded GPU/pixel, all container variants, Lootr recipient, double chest, moving/remote/shader/replay/cost acceptance. Declared unpaid fixtures, no acquisition claim.");active=this;
    }
    boolean tick()throws Exception{
        if(done)return true;access.check();require(++ticks<3600,"Container review lifetime bound");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(phase==0){
            require(mc.screen==null&&!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Container review refuses active screen/input");
            position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();
            pending=server(()->{empty();quiet();var p=actor();var w=p.serverLevel();before=w.getBlockState(pos);floorState=w.getBlockState(pos.below());require(before.isAir()&&w.getBlockEntity(pos)==null&&w.getBlockState(pos.above()).isAir()&&floorState.isSolidRender(w,pos.below()),"Container cell/support not admitted");health=p.getHealth();xp=p.totalExperience;food=p.getFoodData().getFoodLevel();require(p.getInventory().selected==0,"Container selected baseline differs");p.setGameMode(GameType.SURVIVAL);p.connection.teleport(pos.getX()+.5,pos.getY(),pos.getZ()+3.5,180,25);});phase=1;age=0;return false;
        }
        if(phase==1){
            require(++age<160,"Container actor/setup projection timed out");if(age<20||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||mc.player.position().distanceToSqr(new Vec3(pos.getX()+.5,pos.getY(),pos.getZ()+3.5))>.001)return false;
            row=new JsonObject();row.addProperty("index",index);row.addProperty("block",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(BLOCKS.get(index)).toString());row.add("draws",new JsonArray());row.add("sounds",new JsonArray());cases.add(row);sounds.clear();drawKeys.clear();drawCount=customCount=0;
            payload=new ItemStack(Items.PAPER,2);payload.set(DataComponents.CUSTOM_NAME,Component.literal("Container AV custody "+index));
            fixture=BLOCKS.get(index).defaultBlockState();if(fixture.hasProperty(ChestBlock.FACING))fixture=fixture.setValue(ChestBlock.FACING,net.minecraft.core.Direction.SOUTH);
            pending=server(()->{empty();quiet();var p=actor();require(p.serverLevel().getBlockState(pos).equals(before)&&p.serverLevel().getBlockEntity(pos)==null,"Container source occupied");p.serverLevel().setBlock(pos,fixture,3);require(tile().isEmpty(),"Declared native container is not empty");p.setItemInHand(InteractionHand.MAIN_HAND,payload.copy());p.inventoryMenu.broadcastChanges();row.addProperty("issued",tag(payload));});phase=2;age=0;return false;
        }
        if(phase==2){
            require(++age<160,"Container closed draw/custody/ray readiness timed out");if(!mc.level.getBlockState(pos).equals(fixture)||!ItemStack.matches(mc.player.getMainHandItem(),payload)||!aim())return false;
            if(age<30)return false;row.addProperty("closedProgress",progress());capture("closed");require(progress()==0,"Closed native container is already open");use();phase=3;age=0;return false;
        }
        if(phase==3){
            require(++age<180,"Original container menu/open projection timed out");if(mc.player.containerMenu==mc.player.inventoryMenu||mc.screen==null||progress()<.99)return false;
            pending=server(()->{var p=actor();require(p.containerMenu!=p.inventoryMenu&&p.containerMenu.getCarried().isEmpty()&&sole(payload)&&tile().isEmpty(),"Native open menu/custody differs");row.addProperty("nativeMenu",p.containerMenu.getClass().getName());});
            if(age<30)return false;row.addProperty("openProgress",progress());capture("open");
            if(modelOnly){row.addProperty("transferComponentRetainedFrom187NotRerun",true);mc.player.closeContainer();phase=8;age=0;return false;}
            int slot=-1;for(var s:mc.player.containerMenu.slots)if(s.container==mc.player.getInventory()&&s.getContainerSlot()==0){require(slot==-1,"Duplicate native hotbar slot");slot=s.index;}require(slot>=0,"Native menu has no source slot");playerMenuSlot=slot;click(slot);phase=4;age=0;return false;
        }
        if(phase==4){
            require(++age<120,"Native deposit projection timed out");serverCondition=false;pending=server(()->{var p=actor();serverCondition=p.getInventory().isEmpty()&&soleTile(payload)&&p.containerMenu.getCarried().isEmpty();});phase=5;return false;
        }
        if(phase==5){
            if(!serverCondition||!mc.player.getInventory().isEmpty()||!ItemStack.matches(mc.player.containerMenu.getSlot(0).getItem(),payload)){phase=4;return false;}
            row.addProperty("nativeDepositFullComponents",true);pickup(0);pickup(playerMenuSlot);phase=6;age=0;return false;
        }
        if(phase==6){
            require(++age<120,"Native withdrawal projection timed out");serverCondition=false;pending=server(()->{serverCondition=sole(payload)&&tile().isEmpty()&&actor().containerMenu.getCarried().isEmpty();});phase=7;return false;
        }
        if(phase==7){
            if(!serverCondition||!ItemStack.matches(mc.player.getMainHandItem(),payload)){phase=6;return false;}
            row.addProperty("nativeWithdrawalFullComponents",true);mc.player.closeContainer();phase=8;age=0;return false;
        }
        if(phase==8){
            require(++age<180,"Native close/lid retirement timed out");if(mc.screen!=null||mc.player.containerMenu!=mc.player.inventoryMenu||progress()!=0||age<40)return false;
            row.addProperty("closedAgainProgress",progress());capture("closed-again");
            pending=server(()->{var p=actor();require(p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty()&&sole(payload)&&tile().isEmpty(),"Native closed custody differs");baseline();quiet();require(p.serverLevel().getBlockState(pos).equals(fixture)&&p.serverLevel().getBlockState(pos.below()).equals(floorState),"Container/source changed unexpectedly");p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();p.serverLevel().setBlock(pos,before,3);require(p.serverLevel().getBlockEntity(pos)==null,"Fixture tile retirement failed");});phase=9;age=0;return false;
        }
        if(phase==9){
            require(++age<200,"Container channel/source retirement timed out");if(age<20||!mc.level.getBlockState(pos).equals(before)||sounds.stream().anyMatch(s->s.row.has("active")&&s.row.get("active").getAsBoolean()))return false;
            row.addProperty("actualModelCompileCalls",drawCount);row.addProperty("actualCustomPartCompileCalls",customCount);row.addProperty("sourceAndChannelsRetired",true);
            if(drawCount==0||customCount==0)failures.add("No actual Fresh custom geometry compile observed for "+index);
            boolean open=false,close=false;for(var s:sounds){String id=s.row.get("id").getAsString();open|=id.endsWith(".open");close|=id.endsWith(".close");if(!s.row.get("admitted").getAsBoolean())failures.add("Unadmitted native container sound "+id);}
            if(!open||!close)failures.add("Native open/close sound coverage missing for "+index);
            if(++index<BLOCKS.size()){phase=1;age=0;return false;}
            pending=server(()->{empty();quiet();baseline();actor().setGameMode(mode);actor().connection.teleport(position.x,position.y,position.z,yaw,pitch);});phase=10;age=0;return false;
        }
        if(phase==10){require(++age<120,"Container actor restoration projection timed out");if(age<12||mc.gameMode.getPlayerMode()!=mode||mc.player.position().distanceToSqr(position)>.0001||!mc.player.getInventory().isEmpty())return false;report.addProperty("fixturesAndActorRestored",true);report.addProperty("observed",failures.isEmpty());done=true;close();require(failures.isEmpty(),"Container coverage refused after restoration: "+failures);return true;}
        throw new IllegalStateException("Unknown container phase "+phase);
    }
    public static void beginDraw(BlockEntity entity){var s=active;if(s!=null&&!s.done&&s.row!=null&&entity.getLevel()==s.mc.level&&entity.getBlockPos().equals(s.pos))DRAW.set(entity);}
    public static void endDraw(){DRAW.remove();}
    public static void compile(ModelPart part,PoseStack.Pose pose){var s=active;if(s==null||DRAW.get()==null)return;s.drawCount++;boolean custom=part.getClass().getName().contains("EMFModelPartCustom");if(custom)s.customCount++;String key=s.phase+":"+System.identityHashCode(part);if(!s.drawKeys.add(key)||s.row.getAsJsonArray("draws").size()>=128)return;var r=new JsonObject();r.addProperty("phase",s.phase);r.addProperty("progress",s.progress());r.addProperty("class",part.getClass().getName());r.addProperty("partIdentity",System.identityHashCode(part));r.addProperty("xScale",part.xScale);r.addProperty("yScale",part.yScale);r.addProperty("zScale",part.zScale);r.addProperty("xRot",part.xRot);r.addProperty("yRot",part.yRot);r.addProperty("zRot",part.zRot);r.addProperty("x",part.x);r.addProperty("y",part.y);r.addProperty("z",part.z);float[] m=new float[16];pose.pose().get(m);var matrix=new JsonArray();for(float f:m){require(Float.isFinite(f),"Nonfinite original container draw matrix");matrix.add(f);}r.add("actualPose",matrix);s.row.getAsJsonArray("draws").add(r);}
    public static void sound(SoundInstance sound,Map<SoundInstance,ChannelAccess.ChannelHandle> channels){var s=active;if(s==null||s.row==null||s.done)return;String id=sound.getLocation().toString();if(!id.contains("chest")&&!id.contains("shulker_box"))return;if(new Vec3(sound.getX(),sound.getY(),sound.getZ()).distanceToSqr(Vec3.atCenterOf(s.pos))>4)return;require(s.sounds.size()<24,"Container sound evidence bound");var r=new JsonObject();r.addProperty("id",id);r.addProperty("source",sound.getSource().getName());r.addProperty("x",sound.getX());r.addProperty("y",sound.getY());r.addProperty("z",sound.getZ());r.addProperty("volume",sound.getVolume());r.addProperty("admitted",channels.containsKey(sound));r.addProperty("active",channels.containsKey(sound));s.sounds.add(new SoundRef(new WeakReference<>(sound),r));s.row.getAsJsonArray("sounds").add(r);}
    public static void soundTick(Map<SoundInstance,ChannelAccess.ChannelHandle> channels){var s=active;if(s==null)return;for(var r:s.sounds){var sound=r.sound.get();boolean current=sound!=null&&channels.containsKey(sound);if(current)r.row.addProperty("admitted",true);r.row.addProperty("active",current);}}
    private float progress(){var be=mc.level.getBlockEntity(pos);return be instanceof LidBlockEntity lid?lid.getOpenNess(1):be instanceof ShulkerBoxBlockEntity shulker?shulker.getProgress(1):0;}
    boolean ownsScreen(){return active==this&&!done&&phase>=3&&phase<=8&&mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen&&screen.getMenu()==mc.player.containerMenu&&(index==2?mc.player.containerMenu instanceof net.minecraft.world.inventory.ShulkerBoxMenu:mc.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu);}
    private boolean aim(){Vec3 delta=Vec3.atCenterOf(pos).subtract(mc.player.getEyePosition());mc.player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90));mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));return mc.hitResult instanceof BlockHitResult h&&h.getType()==HitResult.Type.BLOCK&&h.getBlockPos().equals(pos);}
    private void use(){require(aim(),"Container native ray lost");var hit=(BlockHitResult)mc.hitResult;var result=mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit);row.addProperty("nativeUseReturn",result.toString());require(result.consumesAction(),"Original native container use refused");}
    private void pickup(int slot){mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,slot,0,ClickType.PICKUP,mc.player);}
    private void click(int slot){require(mc.player.containerMenu.getCarried().isEmpty(),"Native container cursor occupied");mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,slot,0,ClickType.QUICK_MOVE,mc.player);}
    private Container tile(){var b=actor().serverLevel().getBlockEntity(pos);require(b instanceof Container,"Fixture has no native container");return (Container)b;}
    private boolean soleTile(ItemStack expected){var c=tile();for(int i=0;i<c.getContainerSize();i++)if(i==0?!ItemStack.matches(c.getItem(i),expected):!c.getItem(i).isEmpty())return false;return true;}
    private boolean sole(ItemStack expected){var p=actor();for(int i=0;i<p.getInventory().getContainerSize();i++)if(i==0?!ItemStack.matches(p.getInventory().getItem(i),expected):!p.getInventory().getItem(i).isEmpty())return false;return true;}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Container actor unavailable");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Container refuses existing custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(6)).isEmpty(),"Container refuses nearby drops");}
    private void baseline(){require(actor().getHealth()==health&&actor().totalExperience==xp&&actor().getFoodData().getFoodLevel()==food,"Container actor health/XP/food changed");}
    private String tag(ItemStack stack){return stack.save(actor().registryAccess()).toString();}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private void capture(String label)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Container capture bound");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Container capture bytes");java.nio.file.Files.write(output.resolve("container-av-"+index+"-"+label+".jpg"),bytes.toByteArray(),java.nio.file.StandardOpenOption.CREATE_NEW);}}
    void close(){if(active==this)active=null;DRAW.remove();}
    private static void require(boolean okay,String message){if(!okay)throw new IllegalStateException(message);}
}
