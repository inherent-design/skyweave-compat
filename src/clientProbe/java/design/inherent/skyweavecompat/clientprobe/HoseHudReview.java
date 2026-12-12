/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.tiviacz.travelersbackpack.capability.AttachmentUtils;
import com.tiviacz.travelersbackpack.common.ServerActions;
import com.tiviacz.travelersbackpack.components.RenderInfo;
import com.tiviacz.travelersbackpack.init.*;
import com.tiviacz.travelersbackpack.inventory.upgrades.tanks.TanksUpgrade;
import com.tiviacz.travelersbackpack.items.HoseItem;
import com.tiviacz.travelersbackpack.util.FluidStackHelper;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import top.theillusivec4.curios.api.CuriosApi;

/** Native main-hand HUD and drink effects; seeded unpaid fluid/effect inputs are not acquisition claims. */
public final class HoseHudReview {
    private static volatile HoseHudReview active;
    private static final ThreadLocal<JsonObject> HUD=new ThreadLocal<>();
    final JsonObject report=new JsonObject();
    private final Minecraft mc;
    private final int floor;
    private final LanternPhysicsReview.Access access;
    private final Path output;
    private final JsonObject recovery;
    private final JsonObject recoveryReport,recoverySaved,recoveryOriginal;
    private final JsonArray hudRows=new JsonArray(),states=new JsonArray(),finishes=new JsonArray();
    private final Set<String> samples=new HashSet<>();
    private CompletableFuture<Void> pending;
    private int phase,age,ticks,clientFinishes,hudCalls,hiddenCalls;
    private volatile int serverFinishes;
    private volatile boolean interrupted;
    private boolean done,ownsUse,hideGui,recovered;
    private String name;
    private ItemStack hose;
    private FluidStack milk,potion;
    private Vec3 position;
    private float yaw,pitch,health;
    private int xp,food;
    private GameType mode;
    private CameraType camera;

    HoseHudReview(Minecraft mc,int floor,LanternPhysicsReview.Access access,Path output,JsonObject recovery)throws Exception{
        this.mc=mc;this.floor=floor;this.access=access;this.output=output;this.hideGui=mc.options.hideGui;this.recovery=recovery;
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.hoseHudEffects"),"Hose HUD admission missing");
        require(net.neoforged.fml.ModList.get().getModContainerById("travelersbackpack").map(c->c.getModInfo().getVersion().toString().equals("10.1.42")).orElse(false),"Exact hose HUD provider required");
        report.addProperty("scope","Actual native HUD invocation/tank drawing inputs/selected-frame blits, original main-hand milk interruption/cure and typed potion drink/expiry; native handler tank selection, not wire/OSinput. Seeded unpaid Curios/fluid/benign effect inputs. No production patch, cache/clock/health write, broad fluid/FP/remote/shader/pixel claim.");
        recoveryReport=recovery==null?null:readRecovery("reportPath","reportSHA256");recoverySaved=recovery==null?null:readRecovery("savedActorPath","savedActorSHA256");recoveryOriginal=recovery==null?null:readRecovery("originalActorPath","originalActorSHA256");
        report.add("nativeHud",hudRows);report.add("nativeStates",states);report.add("nativeFinishes",finishes);active=this;
        report.addProperty("remainingPotionOnly",recovery!=null);
        if(recovery!=null)report.addProperty("scope","Remaining typedpotion/HUD/effectexpiry/hideGUI/unequip/cleanup only. Exact179 saved empty fixture retires after original native effect expiry, no500refund; new declared independent potion input. Milk component stays attributed to179, not rerun. Owned input releases at ORIGINAL completed-use client hook; no forced finish/clock write. No production patch/wire/OSinput/FP/remote/shader/pixel claim.");
    }
    boolean tick()throws Exception{
        if(done)return true;access.check();require(++ticks<1600,"Hose HUD lifetime bound; preserve exact fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(recovery!=null&&!recovered){require(++age<240,"179 native effect retirement/recovery timed out");pending=server(()->recover179());return false;}
        if(phase==-1){require(++age<160,"179 exact recovery projection timed out");if(age<20||AttachmentUtils.isWearingBackpack(mc.player)||!mc.player.getInventory().isEmpty()||!mc.player.getActiveEffects().isEmpty()||mc.gameMode.getPlayerMode()!=GameType.CREATIVE)return false;phase=0;age=0;return false;}
        if(phase==0){
            require(mc.screen==null&&!mc.player.isUsingItem()&&!mc.options.keyUse.isDown(),"Hose HUD refuses prior UI/use");position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();camera=mc.options.getCameraType();hideGui=mc.options.hideGui;require(!hideGui,"Hose HUD refuses already hidden GUI");name="Skyweave hose HUD "+UUID.randomUUID();report.addProperty("fixtureName",name);
            pending=server(()->{var p=actor();empty();require(slot().getStackInSlot(0).isEmpty()&&!AttachmentUtils.isWearingBackpack(p)&&p.getActiveEffects().isEmpty(),"Hose HUD refuses prior equipment/effects");health=p.getHealth();xp=p.totalExperience;food=p.getFoodData().getFoodLevel();var pack=new ItemStack(ModItems.STANDARD_TRAVELERS_BACKPACK.get());pack.set(DataComponents.CUSTOM_NAME,Component.literal(name));com.tiviacz.travelersbackpack.inventory.BackpackWrapper.initializeSize(pack);slot().setStackInSlot(0,pack);var w=AttachmentUtils.getBackpackWrapper(p,AttachmentUtils.LOAD_ALL.get());w.getUpgrades().setStackInSlot(0,new ItemStack(ModItems.TANKS_UPGRADE.get()));if(recovery==null){milk=new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("minecraft:milk")),1000);require(milk.getFluid()!=Fluids.EMPTY&&tanks().getLeftTank().fill(milk.copy(),FluidAction.EXECUTE)==1000,"Hose HUD milk fixture refused");require(tanks().getRightTank().isEmpty(),"Unexpected initial right fluid");}else seedPotion();hose=new ItemStack(ModItems.HOSE.get());hose.set(DataComponents.CUSTOM_NAME,Component.literal(name));hose.set(ModDataComponents.HOSE_MODES,List.of(3,recovery==null?1:2));p.setItemInHand(InteractionHand.MAIN_HAND,hose.copy());if(recovery==null)p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,600));p.setGameMode(GameType.SURVIVAL);p.connection.teleport(40.5,floor+1,0,180,0);p.inventoryMenu.broadcastChanges();snapshot(recovery==null?"issued-milk-and-benign-effect":"issued-independent-fresh-potion");});mc.options.setCameraType(CameraType.FIRST_PERSON);phase=recovery==null?1:6;age=0;return false;
        }
        if(phase==1){require(++age<180,"Hose HUD milk projection timed out");if(age<25||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||!clientFluids(milk,FluidStack.EMPTY)||!mc.player.hasEffect(MobEffects.NIGHT_VISION)||!observed(1,1000,0,false))return false;capture("milk-left");beginUse();phase=2;age=0;return false;}
        if(phase==2){if(++age<10)return false;require(mc.player.isUsingItem()&&clientFinishes==0,"Milk interruption did not precede native finish");endUse();phase=3;age=0;return false;}
        if(phase==3){require(++age<140,"Interrupted milk projection timed out");if(age<20||mc.player.isUsingItem()||!mc.player.hasEffect(MobEffects.NIGHT_VISION)||!clientFluids(milk,FluidStack.EMPTY))return false;if(!interrupted){pending=server(()->{require(!actor().isUsingItem()&&actor().hasEffect(MobEffects.NIGHT_VISION)&&serverFinishes==0,"Interrupted milk cured/finished unexpectedly");fluids(milk,FluidStack.EMPTY);snapshot("interrupted-milk-unchanged");interrupted=true;});return false;}beginUse();phase=4;age=0;return false;}
        if(phase==4){require(++age<160,"Native milk finish timed out");if(clientFinishes==0||mc.player.isUsingItem())return false;releaseKey();if(serverFinishes<1)return false;pending=server(()->{baseline();require(serverFinishes==1&&!actor().isUsingItem()&&actor().getActiveEffects().isEmpty(),"Native milk cure or count differs");fluids(FluidStack.EMPTY,FluidStack.EMPTY);snapshot("native-milk-cure-and-cost");});phase=5;age=0;return false;}
        if(phase==5){require(++age<160,"Native empty HUD projection timed out");if(age<25||!mc.player.getActiveEffects().isEmpty()||!clientFluids(FluidStack.EMPTY,FluidStack.EMPTY)||!observed(1,0,0,true))return false;capture("milk-consumed");pending=server(()->{seedPotion();ServerActions.toggleHoseTank(actor(),2);require(HoseItem.getHoseTank(actor().getMainHandItem())==2,"Native tank handler refused right tank");snapshot("declared-potion-right-native-selection");});phase=6;age=0;return false;}
        if(phase==6){require(++age<180,"Typed potion HUD projection timed out");if(age<25||!clientFluids(FluidStack.EMPTY,potion)||HoseItem.getHoseTank(mc.player.getMainHandItem())!=2||!observed(2,0,500,false))return false;capture("potion-right");beginUse();phase=7;age=0;return false;}
        if(phase==7){require(++age<160,"Native potion finish timed out");if(clientFinishes<expectedFinishes()||mc.player.isUsingItem())return false;releaseKey();if(serverFinishes<expectedFinishes()||!mc.player.hasEffect(MobEffects.WATER_BREATHING))return false;pending=server(()->{baseline();require(serverFinishes==expectedFinishes()&&actor().hasEffect(MobEffects.WATER_BREATHING),"Native potion effect/count missing");fluids(FluidStack.EMPTY,potion.copyWithAmount(250));snapshot("native-potion-effect-and250cost");});phase=8;age=0;return false;}
        if(phase==8){require(++age<180,"Consumed potion HUD projection timed out");if(age<25||!clientFluids(FluidStack.EMPTY,potion.copyWithAmount(250))||!observed(2,0,250,false))return false;hiddenCalls=hudCalls;mc.options.hideGui=true;phase=9;age=0;return false;}
        if(phase==9){if(++age<12)return false;require(hudCalls==hiddenCalls,"Native HUD drew while GUI hidden");report.addProperty("nativeHiddenGuiSuppression",true);mc.options.hideGui=hideGui;phase=10;age=0;return false;}
        if(phase==10){require(++age<240,"Native potion effect expiry timed out");if(age<20||!mc.player.getActiveEffects().isEmpty())return false;pending=server(()->{var p=actor();baseline();require(p.getActiveEffects().isEmpty()&&!p.isUsingItem()&&serverFinishes==expectedFinishes(),"Native effect did not expire or repeated use occurred");fluids(FluidStack.EMPTY,potion.copyWithAmount(250));var pack=AttachmentUtils.getWearingBackpack(p);require(pack.is(ModItems.STANDARD_TRAVELERS_BACKPACK.get())&&Component.literal(name).equals(pack.get(DataComponents.CUSTOM_NAME)),"Owned backpack identity changed");require(p.getMainHandItem().is(ModItems.HOSE.get())&&Component.literal(name).equals(p.getMainHandItem().get(DataComponents.CUSTOM_NAME))&&HoseItem.getHoseMode(p.getMainHandItem())==3&&HoseItem.getHoseTank(p.getMainHandItem())==2,"Owned hose state changed");var w=AttachmentUtils.getBackpackWrapper(p,AttachmentUtils.LOAD_ALL.get());require(emptyHandler(w.getStorage())&&emptyHandler(w.getTools()),"Foreign backpack contents appeared");require(p.getInventory().items.stream().filter(s->!s.isEmpty()).count()==1&&p.getInventory().armor.stream().allMatch(ItemStack::isEmpty)&&p.getInventory().offhand.stream().allMatch(ItemStack::isEmpty)&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Foreign inventory/cursor appeared");snapshot("native-expiry-full-final-fixture");slot().setStackInSlot(0,ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();empty();require(!AttachmentUtils.isWearingBackpack(p),"Owned backpack did not retire");p.setGameMode(mode);p.connection.teleport(position.x,position.y,position.z,yaw,pitch);});phase=11;age=0;return false;}
        if(phase==11){require(++age<160,"Hose HUD final projection timed out");if(age<20||AttachmentUtils.isWearingBackpack(mc.player)||!mc.player.getInventory().isEmpty()||mc.gameMode.getPlayerMode()!=mode)return false;hiddenCalls=hudCalls;phase=12;age=0;return false;}
        if(phase==12){if(++age<12)return false;require(hudCalls==hiddenCalls,"Native HUD persisted without worn backpack");require(mc.player.getActiveEffects().isEmpty()&&clientFinishes==expectedFinishes(),"Final client effect/finish count differs");report.addProperty("nativeNoBackpackSuppression",true);report.addProperty("exactUnpaidFixturesRetired",true);report.addProperty("complete",true);mc.options.setCameraType(camera);done=true;return true;}
        return false;
    }
    public static JsonObject enter(ItemStack stack,Minecraft client){var prior=HUD.get();HUD.remove();var s=active;if(s==null||s.done||client!=s.mc)return prior;s.hudCalls++;String key=s.phase+":"+client.player.tickCount/5;if(!s.samples.add(key))return prior;require(s.hudRows.size()<256,"Hose HUD evidence bound");var r=new JsonObject();r.addProperty("phase",s.phase);r.addProperty("age",s.age);r.addProperty("actorTick",client.player.tickCount);r.addProperty("hoseTank",HoseItem.getHoseTank(client.player.getMainHandItem()));r.addProperty("hasTanks",stack.getOrDefault(ModDataComponents.RENDER_INFO,RenderInfo.EMPTY).hasTanks());r.add("tanks",new JsonArray());r.add("frameBlits",new JsonArray());r.addProperty("returned",false);s.hudRows.add(r);HUD.set(r);return prior;}
    public static void finishHud(){var r=HUD.get();if(r!=null)r.addProperty("returned",true);}
    public static void leave(JsonObject prior){if(prior==null)HUD.remove();else HUD.set(prior);}
    public static void blit(int x,int y,int u,int v,int width,int height){var r=HUD.get();if(r==null)return;var b=new JsonObject();b.addProperty("x",x);b.addProperty("y",y);b.addProperty("u",u);b.addProperty("v",v);b.addProperty("width",width);b.addProperty("height",height);r.getAsJsonArray("frameBlits").add(b);}
    public static void tank(Object nativeTank,FluidStack fluid,int amount,int capacity,int x,int y,int height,int width){var r=HUD.get();if(r==null)return;try{var t=new JsonObject();t.addProperty("fluid",fluid.isEmpty()?"empty":BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString());t.addProperty("fullFluid",fluid.saveOptional(Minecraft.getInstance().player.registryAccess()).toString());t.addProperty("amount",amount);t.addProperty("capacity",capacity);for(String key:List.of("displayedHeight","targetHeight")){var f=nativeTank.getClass().getDeclaredField(key);f.setAccessible(true);float value=f.getFloat(nativeTank);require(Float.isFinite(value),"Nonfinite native tank interpolation");t.addProperty(key,value);}r.getAsJsonArray("tanks").add(t);}catch(ReflectiveOperationException e){throw new IllegalStateException("Native tank observer contract changed",e);}}
    public static synchronized void finished(ItemStack stack,net.minecraft.world.level.Level level,LivingEntity actor){var s=active;if(s==null||!actor.getUUID().equals(s.mc.player.getUUID())||!stack.is(ModItems.HOSE.get()))return;if(level.isClientSide){s.clientFinishes++;if(s.ownsUse&&(s.phase==4||s.phase==7))s.releaseKey();}else s.serverFinishes++;var r=new JsonObject();r.addProperty("client",level.isClientSide);r.addProperty("actorTick",actor.tickCount);r.addProperty("remaining",actor.getUseItemRemainingTicks());s.finishes.add(r);}
    private int expectedFinishes(){return recovery==null?2:1;}
    private void seedPotion(){var item=new ItemStack(Items.POTION);item.set(DataComponents.POTION_CONTENTS,new PotionContents(Optional.empty(),Optional.empty(),List.of(new MobEffectInstance(MobEffects.WATER_BREATHING,100))));potion=new FluidStack(ModFluids.POTION_FLUID.get(),500);FluidStackHelper.setFluidStackData(item,potion,0);require(tanks().getRightTank().fill(potion.copy(),FluidAction.EXECUTE)==500,"Typed potion fixture fill differs");}
    private void recover179()throws Exception{
        var source=recoveryReport;require(source.get("failure").getAsString().endsWith("Native potion effect/count missing")&&source.get("casesCompleted").getAsInt()==0,"179 failure provenance differs");var old=source.getAsJsonObject("hoseHud");require(old.getAsJsonArray("nativeStates").size()==4&&old.getAsJsonArray("nativeFinishes").size()==6,"179 partial action provenance differs");
        var saved=recoverySaved;var p=actor();require(p.getUUID().toString().equals(saved.get("uuid").getAsString())&&p.getHealth()==20&&p.totalExperience==63&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.getInventory().selected==0&&p.position().distanceToSqr(new Vec3(40.5,floor+1,0))<.0001,"179 interrupted actor differs");
        ItemStack expectedPack=null,expectedHose=null;for(var value:saved.getAsJsonArray("backpackItems")){var i=value.getAsJsonObject();if(i.get("id").getAsString().equals("travelersbackpack:standard"))expectedPack=ItemStack.parseOptional(p.registryAccess(),net.minecraft.nbt.TagParser.parseTag(i.get("tag").getAsString()));if(i.get("id").getAsString().equals("travelersbackpack:hose"))expectedHose=ItemStack.parseOptional(p.registryAccess(),net.minecraft.nbt.TagParser.parseTag(i.get("tag").getAsString()));}
        require(expectedPack!=null&&expectedHose!=null&&ItemStack.matches(AttachmentUtils.getWearingBackpack(p),expectedPack)&&ItemStack.matches(p.getMainHandItem(),expectedHose),"179 exact saved backpack/hose changed");require(p.getInventory().items.stream().filter(s->!s.isEmpty()).count()==1&&p.getInventory().armor.stream().allMatch(ItemStack::isEmpty)&&p.getInventory().offhand.stream().allMatch(ItemStack::isEmpty)&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"179 extra custody appeared");fluids(FluidStack.EMPTY,FluidStack.EMPTY);
        for(var effect:p.getActiveEffects())require(effect.getEffect().equals(MobEffects.WATER_BREATHING)&&effect.getAmplifier()==0&&effect.getDuration()>0&&effect.getDuration()<=98,"179 unexpected effect context");
        if(!p.getActiveEffects().isEmpty())return;
        var base=recoveryOriginal;require(base.get("health").getAsFloat()==20&&base.get("totalXP").getAsInt()==63&&base.get("mode").getAsInt()==1&&base.get("inventory").getAsString().equals("[]"),"179 prior healthy-empty baseline differs");var tag=net.minecraft.nbt.TagParser.parseTag("{P:"+base.get("position").getAsString()+",R:"+base.get("rotation").getAsString()+"}");var pos=tag.getList("P",net.minecraft.nbt.Tag.TAG_DOUBLE);var rot=tag.getList("R",net.minecraft.nbt.Tag.TAG_FLOAT);require(pos.size()==3&&rot.size()==2,"179 original actor coordinates missing");
        slot().setStackInSlot(0,ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();empty();require(!AttachmentUtils.isWearingBackpack(p),"179 empty fixture did not retire");p.setGameMode(GameType.CREATIVE);p.connection.teleport(pos.getDouble(0),pos.getDouble(1),pos.getDouble(2),rot.getFloat(0),rot.getFloat(1));report.addProperty("exact179RecoveryAfterNaturalEffectExpiry",true);report.addProperty("refundOfConsumed500",false);recovered=true;phase=-1;age=0;
    }
    private JsonObject readRecovery(String path,String sha)throws Exception{var p=Path.of(recovery.get(path).getAsString());require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))).equals(recovery.get(sha).getAsString()),"179 recovery source bytes differ: "+path);return JsonParser.parseString(Files.readString(p)).getAsJsonObject();}
    private boolean observed(int selected,int left,int right,boolean emptySettled){return hudRows.asList().stream().map(JsonElement::getAsJsonObject).filter(r->r.get("phase").getAsInt()==phase&&r.get("returned").getAsBoolean()&&r.get("hoseTank").getAsInt()==selected).anyMatch(r->{var a=r.getAsJsonArray("tanks");var b=r.getAsJsonArray("frameBlits");return a.size()==2&&b.size()==2&&a.get(0).getAsJsonObject().get("amount").getAsInt()==right&&a.get(1).getAsJsonObject().get("amount").getAsInt()==left&&b.get(0).getAsJsonObject().get("u").getAsInt()==(selected==2?0:10)&&b.get(1).getAsJsonObject().get("u").getAsInt()==(selected==1?0:10)&&(!emptySettled||a.asList().stream().allMatch(e->e.getAsJsonObject().get("displayedHeight").getAsFloat()==0));});}
    private boolean clientFluids(FluidStack left,FluidStack right){if(!AttachmentUtils.isWearingBackpack(mc.player)||!mc.player.getMainHandItem().is(ModItems.HOSE.get()))return false;var info=AttachmentUtils.getWearingBackpack(mc.player).getOrDefault(ModDataComponents.RENDER_INFO,RenderInfo.EMPTY);return info.hasTanks()&&FluidStack.matches(info.getLeftFluidStack(),left)&&FluidStack.matches(info.getRightFluidStack(),right);}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Hose HUD actor unavailable");return p;}
    private net.neoforged.neoforge.items.IItemHandlerModifiable slot(){var b=CuriosApi.getCuriosInventory(actor()).orElseThrow().getCurios().get("back");require(b!=null&&b.getStacks().getSlots()>0,"Native back slot missing");return b.getStacks();}
    private TanksUpgrade tanks(){return AttachmentUtils.getBackpackWrapper(actor(),AttachmentUtils.LOAD_ALL.get()).getUpgradeManager().getUpgrade(TanksUpgrade.class).orElseThrow();}
    private void fluids(FluidStack left,FluidStack right){require(FluidStack.matches(tanks().getLeftTank().getFluid(),left)&&FluidStack.matches(tanks().getRightTank().getFluid(),right),"Hose full fluid components/quantity changed");}
    private void empty(){var p=actor();require(p.getInventory().isEmpty()&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Hose HUD refuses prior items/cursor");}
    private void baseline(){var p=actor();require(p.getHealth()==health&&p.totalExperience==xp&&p.getFoodData().getFoodLevel()==food,"Hose HUD actor health/XP/food changed");}
    private static boolean emptyHandler(net.neoforged.neoforge.items.IItemHandler h){for(int i=0;i<h.getSlots();i++)if(!h.getStackInSlot(i).isEmpty())return false;return true;}
    private void snapshot(String label){var r=new JsonObject();r.addProperty("label",label);r.addProperty("actorTick",actor().tickCount);r.addProperty("hose",actor().getMainHandItem().save(actor().registryAccess()).toString());r.addProperty("backpack",AttachmentUtils.getWearingBackpack(actor()).save(actor().registryAccess()).toString());r.addProperty("left",tanks().getLeftTank().getFluid().saveOptional(actor().registryAccess()).toString());r.addProperty("right",tanks().getRightTank().getFluid().saveOptional(actor().registryAccess()).toString());r.addProperty("nightVision",actor().hasEffect(MobEffects.NIGHT_VISION));r.addProperty("waterBreathing",actor().hasEffect(MobEffects.WATER_BREATHING));states.add(r);}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access action){return CompletableFuture.runAsync(()->{try{access.check();action.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private void beginUse()throws Exception{require(!mc.player.isUsingItem()&&!mc.options.keyUse.isDown(),"Hose HUD prior use owner");mc.options.keyUse.setDown(true);ownsUse=true;var m=Minecraft.class.getDeclaredMethod("startUseItem");m.setAccessible(true);m.invoke(mc);require(mc.player.isUsingItem(),"Original hose did not start drink");}
    private void releaseKey(){mc.options.keyUse.setDown(false);ownsUse=false;}
    private void endUse(){releaseKey();mc.gameMode.releaseUsingItem(mc.player);}
    private void capture(String label)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"HUD capture dimensions");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"HUD capture bytes");Files.write(output.resolve("hose-hud-"+label+".jpg"),bytes.toByteArray(),StandardOpenOption.CREATE_NEW);}}
    void close(){if(ownsUse)releaseKey();mc.options.hideGui=hideGui;if(camera!=null)mc.options.setCameraType(camera);if(active==this)active=null;HUD.remove();}
    private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
}
