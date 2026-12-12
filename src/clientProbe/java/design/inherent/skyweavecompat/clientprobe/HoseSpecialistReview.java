/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.tiviacz.travelersbackpack.capability.AttachmentUtils;
import com.tiviacz.travelersbackpack.client.screens.ToolsScreen;
import com.tiviacz.travelersbackpack.client.screens.RadialToolsOverlay;
import com.tiviacz.travelersbackpack.handlers.ModClientEventHandler;
import com.tiviacz.travelersbackpack.handlers.NeoForgeClientEventHandler;
import com.tiviacz.travelersbackpack.init.*;
import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import com.tiviacz.travelersbackpack.inventory.upgrades.tanks.TanksUpgrade;
import com.tiviacz.travelersbackpack.items.HoseItem;
import com.tiviacz.travelersbackpack.util.FluidStackHelper;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.lwjgl.glfw.GLFW;
import top.theillusivec4.curios.api.CuriosApi;

/** Original radial input, item interactions and fluid custody; fixture setup is not equipment acquisition. */
public final class HoseSpecialistReview {
    private static volatile HoseSpecialistReview active;
    final JsonObject report=new JsonObject();
    private final Minecraft mc;
    private final LanternPhysicsReview.Access access;
    private final Path output,driver;
    private final int floor;
    private final JsonObject recovery;
    private boolean recovered;
    private final JsonArray choices=new JsonArray(), actions=new JsonArray(), states=new JsonArray(), drawSamples=new JsonArray();
    private final Map<Integer,Integer> radialSamples=new HashMap<>();
    private final int[] menuChoices={1,0,2,1,3,4};
    private final int[][] expectedModes={{3,1},{1,1},{1,2},{3,2},{3,1},{2,1}};
    private CompletableFuture<Void> pending;
    private ItemStack issuedPack,issuedHose;
    private FluidStack milk,potion;
    private UUID cowId,potionId;
    private Vec3 position;
    private float yaw,pitch,health;
    private int xp,food,ticks,phase,age,menuIndex,finishServer,finishClient;
    private GameType mode;
    private CameraType camera;
    private Process keyProcess;
    private int menuDesired=-1,menuAge;
    private boolean menuOpenSeen,menuHoverSeen,done,ownsUse;
    private volatile boolean serverReady,retiredPotion;
    private float cowHealth;
    private String fixtureName;

    HoseSpecialistReview(Minecraft mc,int floor,LanternPhysicsReview.Access access,Path output,Path driver,String driverSha,JsonObject recovery)throws Exception{
        this.recovery=recovery;this.mc=mc;this.floor=floor;this.access=access;this.output=output;this.driver=driver;
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.hoseSpecialist")&&mc.getSingleplayerServer()!=null,"Explicit hose specialist admission required");
        require(net.neoforged.fml.ModList.get().getModContainerById("travelersbackpack").map(m->m.getModInfo().getVersion().toString().equals("10.1.42")).orElse(false),"Exact native Backpack10.1.42 required");
        require(Files.isRegularFile(driver)&&Files.isExecutable(driver),"Native self-releasing fixture key driver missing");
        require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(driver))).equals(driverSha),"Native key driver bytes differ from selected source");report.addProperty("nativeKeyDriverSHA256",driverSha);
        var check=new ProcessBuilder(driver.toString(),"check").redirectErrorStream(true).start();require(check.waitFor(3,java.util.concurrent.TimeUnit.SECONDS)&&check.exitValue()==0,"Native event-post permission unavailable; no request or bypass");
        require(ToolsScreen.getHoseMenu().size()==5,"Pinned native hose radial roster differs");
        require(ModClientEventHandler.SWAP_TOOL.getKey().getValue()==GLFW.GLFW_KEY_EQUAL,"Authored native backpack = binding differs");
        report.addProperty("scope","Actual self-releasing macOS = key/GLFW native radial, original pointer hover/render-release and native server mode/tank procedures; original cow milking/refusal, water drinking interruption/completion, full potion-fluid splash throw/cost/native retirement. Declared unpaid Curios/tank fixture setup, no manual equipment/acquisition, broad fit, other platforms, remote/dedicated wire, shader/replay/cost claim.");
        report.add("nativeMenuSelections",choices);report.add("nativeActions",actions);report.add("custodyStates",states);report.add("radialDrawObservations",drawSamples);report.addProperty("modeMapping",ModClientEventHandler.SWAP_TOOL.getName()+"="+ModClientEventHandler.SWAP_TOOL.getKey().getName());active=this;
    }
    boolean tick()throws Exception{
        if(done)return true;access.check();require(++ticks<4000,"Hose specialist lifetime bound; preserve exact fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}
        if(recovery!=null&&!recovered){pending=server(()->recover165());recovered=true;phase=-1;age=0;return false;}
        if(phase==-1){require(++age<120,"165 recovery projection timed out");if(age<16||!mc.player.getInventory().isEmpty()||AttachmentUtils.isWearingBackpack(mc.player)||mc.gameMode.getPlayerMode()!=GameType.CREATIVE||mc.player.position().distanceToSqr(new Vec3(.5,-60,8.65))>.0001)return false;phase=0;age=0;return false;}
        if(menuDesired>=0){if(!menuTick())return false;return false;}
        if(phase==0){
            require(mc.screen==null&&!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Hose refuses existing UI/use owner");position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();camera=mc.options.getCameraType();fixtureName="Skyweave hose fixture "+UUID.randomUUID();report.addProperty("fixtureName",fixtureName);report.addProperty("actorBeforePosition",position.toString());report.addProperty("actorBeforeMode",mode.getName());
            pending=server(()->{var p=actor();empty();quiet();require(backSlot().getStackInSlot(0).isEmpty()&&!AttachmentUtils.isWearingBackpack(p),"Hose refuses existing worn backpack");require(p.getActiveEffects().isEmpty()&&!p.isOnFire(),"Hose refuses actor effects/fire");health=p.getHealth();xp=p.totalExperience;food=p.getFoodData().getFoodLevel();
                var w=p.serverLevel();for(int x=38;x<=44;x++)for(int z=-3;z<=3;z++){var c=new BlockPos(x,floor+1,z);require(w.getBlockState(c).isAir()&&w.getBlockState(c.above()).isAir()&&w.getBlockState(c.below()).isSolidRender(w,c.below()),"Hose requires existing clear stable fixture floor");}
                issuedPack=new ItemStack(ModItems.STANDARD_TRAVELERS_BACKPACK.get());issuedPack.set(DataComponents.CUSTOM_NAME,Component.literal(fixtureName));BackpackWrapper.initializeSize(issuedPack);backSlot().setStackInSlot(0,issuedPack);require(AttachmentUtils.isWearingBackpack(p),"Native Curios back integration not effective");var wrapper=wrapper();wrapper.getUpgrades().setStackInSlot(0,new ItemStack(ModItems.TANKS_UPGRADE.get()));require(tanks().getRightTank().fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE)==1000,"Declared right water fixture fill differs");
                issuedHose=new ItemStack(ModItems.HOSE.get());issuedHose.set(DataComponents.CUSTOM_NAME,Component.literal(fixtureName));p.setItemInHand(InteractionHand.MAIN_HAND,issuedHose.copy());p.getInventory().selected=0;p.setGameMode(GameType.SURVIVAL);
                var cow=EntityType.COW.create(w);require(cow!=null,"Native cow factory missing");cow.setPos(40.5,floor+1,2.5);cow.setNoAi(true);cow.setPersistenceRequired();cow.setCustomName(Component.literal(fixtureName));require(w.addFreshEntity(cow),"Owned native cow refused");cowId=cow.getUUID();cowHealth=cow.getHealth();report.addProperty("ownedCowUuid",cowId.toString());report.addProperty("ownedCowHealth",cowHealth);p.connection.teleport(40.5,floor+1,0,0,8);snapshot("issued");});mc.options.setCameraType(CameraType.FIRST_PERSON);phase=1;age=0;return false;
        }
        if(phase==1){require(++age<180,"Hose equipment/aim projection timed out");if(age<30||mc.gameMode.getPlayerMode()!=GameType.SURVIVAL||!mc.player.getMainHandItem().is(ModItems.HOSE.get())||!AttachmentUtils.isWearingBackpack(mc.player))return false;beginMenu(0);phase=2;age=0;return false;}
        if(phase==2){ // Empty selected tank refuses drink; normal native use, not direct Hose.use.
            useOnce();pending=server(()->{require(!actor().isUsingItem(),"Empty hose tank unexpectedly started drink");fluids(FluidStack.EMPTY,new FluidStack(Fluids.WATER,1000));snapshot("empty-left-drink-refused");});phase=3;age=0;return false;
        }
        if(phase==3){if(++age<10)return false;require(!mc.player.isUsingItem(),"Empty hose drink retained client use");beginMenu(1);phase=4;age=0;return false;}
        if(phase==4){aimCow();phase=5;age=0;return false;}
        if(phase==5){require(++age<100,"Native cow hit readiness timed out");if(!(mc.hitResult instanceof EntityHitResult hit)||!hit.getEntity().getUUID().equals(cowId))return false;capture("milk-before");useOnce();phase=6;age=0;return false;}
        if(phase==6){require(++age<100,"Native cow milking did not project");pending=server(()->{milk=new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("minecraft:milk")),1000);require(milk.getFluid()!=Fluids.EMPTY,"Native milk fluid unavailable");serverReady=FluidStack.matches(tanks().getLeftTank().getFluid(),milk);if(serverReady){fluids(milk,new FluidStack(Fluids.WATER,1000));snapshot("native-cow-milk");}});if(!serverReady)return false;serverReady=false;beginMenu(2);phase=7;age=0;return false;}
        if(phase==7){aimCow();phase=8;age=0;return false;}
        if(phase==8){require(++age<100,"Native cow refusal hit readiness timed out");if(!(mc.hitResult instanceof EntityHitResult hit)||!hit.getEntity().getUUID().equals(cowId))return false;useOnce();phase=9;age=0;return false;}
        if(phase==9){if(++age<10)return false;pending=server(()->{fluids(milk,new FluidStack(Fluids.WATER,1000));snapshot("water-tank-cow-refused");});beginMenu(3);phase=10;age=0;return false;}
        if(phase==10){aimAway();phase=11;age=0;return false;}
        if(phase==11){if(++age<10)return false;beginUse();phase=12;age=0;return false;}
        if(phase==12){require(++age<100,"Hose interruption readiness timed out");if(age==8){require(mc.player.isUsingItem(),"Native hose drink did not start before interruption");capture("drink-interrupt");endUse();pending=server(()->{fluids(milk,new FluidStack(Fluids.WATER,1000));require(!actor().isUsingItem(),"Server drink did not release");snapshot("interrupted-drink");});phase=13;age=0;}return false;}
        if(phase==13){if(++age<12)return false;require(!mc.player.isUsingItem(),"Client interrupted drink retained");beginUse();phase=14;age=0;return false;}
        if(phase==14){require(++age<120,"Native full drink did not finish");if(age==10)capture("drink-active");if(age<32||mc.player.isUsingItem())return false;endUse();pending=server(()->{fluids(milk,FluidStack.EMPTY);require(!actor().isUsingItem()&&finishServer==1,"Original server hose finish missing/multiple");snapshot("native-water-drink-finished");});beginMenu(4);phase=15;age=0;return false;}
        if(phase==15){
            pending=server(()->{fluids(milk,FluidStack.EMPTY);var retired=tanks().getLeftTank().drain(1000,FluidAction.EXECUTE);require(FluidStack.matches(retired,milk)&&tanks().getLeftTank().isEmpty(),"Exact unpaid native milk fixture retirement refused");var splash=PotionContents.createItemStack(Items.SPLASH_POTION,Potions.WATER);potion=new FluidStack(ModFluids.POTION_FLUID.get(),1000);FluidStackHelper.setFluidStackData(splash,potion,1);require(tanks().getLeftTank().fill(potion.copy(),FluidAction.EXECUTE)==1000,"Typed splash fixture fill refused");snapshot("declared-splash-input");});beginMenu(5);phase=16;age=0;return false;
        }
        if(phase==16){pending=server(()->{var p=actor();p.connection.teleport(p.getX(),p.getY(),p.getZ(),180,75);});phase=17;age=0;return false;}
        if(phase==17){if(++age<10)return false;capture("splash-before");useOnce();phase=18;age=0;return false;}
        if(phase==18){require(++age<160,"Native splash/cost/retirement timed out");pending=server(()->{var expected=potion.copy();expected.setAmount(750);fluids(expected,FluidStack.EMPTY);require(potionId!=null,"No original native projectile addition observed");retiredPotion=actor().serverLevel().getEntity(potionId)==null;if(retiredPotion)snapshot("splash250cost-natural-retirement");});if(!retiredPotion)return false;capture("splash-after");phase=19;age=0;return false;}
        if(phase==19){pending=server(()->{var p=actor();var w=p.serverLevel();var expected=potion.copy();expected.setAmount(750);fluids(expected,FluidStack.EMPTY);baseline();quiet();require(p.getInventory().items.stream().filter(s->!s.isEmpty()).count()==1&&p.getInventory().armor.stream().allMatch(ItemStack::isEmpty)&&p.getInventory().offhand.stream().allMatch(ItemStack::isEmpty),"Hose final inventory changed");var expectedHose=issuedHose.copy();expectedHose.set(ModDataComponents.HOSE_MODES.get(),List.of(2,1));require(ItemStack.matches(p.getMainHandItem(),expectedHose),"Full typed owned hose identity/components changed");var pack=AttachmentUtils.getWearingBackpack(p);require(pack.is(ModItems.STANDARD_TRAVELERS_BACKPACK.get())&&pack.getHoverName().getString().equals(fixtureName)&&emptyHandler(wrapper().getStorage())&&emptyHandler(wrapper().getTools()),"Backpack fixture identity/storage changed");require(wrapper().getUpgrades().getStackInSlot(0).is(ModItems.TANKS_UPGRADE.get())&&wrapper().getUpgrades().getStackInSlot(0).getCount()==1,"Tanks upgrade changed");for(int i=1;i<wrapper().getUpgrades().getSlots();i++)require(wrapper().getUpgrades().getStackInSlot(i).isEmpty(),"Foreign upgrade appeared");
                var cow=w.getEntity(cowId);require(cow instanceof Cow ownedCow&&cow.getCustomName()!=null&&cow.getCustomName().getString().equals(fixtureName)&&ownedCow.getHealth()==cowHealth,"Owned cow changed");report.addProperty("finalFixtureBackpack",tag(pack));report.addProperty("finalFixtureHose",tag(p.getMainHandItem()));cow.discard();require(w.getEntity(cowId)==null&&w.getEntity(potionId)==null,"Owned native entities did not retire");backSlot().setStackInSlot(0,ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();empty();require(!AttachmentUtils.isWearingBackpack(p),"Native worn backpack not retired");p.setGameMode(mode);p.connection.teleport(position.x,position.y,position.z,yaw,pitch);});mc.options.setCameraType(camera);phase=20;age=0;return false;}
        if(phase==20){require(++age<160,"Hose native actor/equipment restore projection timed out");if(age<16||mc.screen!=null||mc.player.isUsingItem()||!mc.player.getInventory().isEmpty()||AttachmentUtils.isWearingBackpack(mc.player)||mc.gameMode.getPlayerMode()!=mode||mc.player.position().distanceToSqr(position)>.0001)return false;require(choices.size()==6&&finishServer==1&&finishClient==1,"Native menu/finish coverage incomplete");report.addProperty("allFixturesActorAndInputsRestored",true);report.addProperty("nativeServerFinishes",finishServer);report.addProperty("nativeClientFinishes",finishClient);report.addProperty("observed",true);done=true;close();return true;}
        throw new IllegalStateException("Unknown hose specialist phase "+phase);
    }
    private void beginMenu(int index){require(menuDesired<0&&keyProcess==null,"Nested hose input owner");menuIndex=index;menuDesired=menuChoices[index];menuAge=0;menuOpenSeen=menuHoverSeen=false;}
    private boolean menuTick()throws Exception{
        require(++menuAge<160,"Native radial input/selection timed out");
        if(keyProcess==null){require(mc.screen==null&&mc.isWindowActive(),"Native radial refuses foreign screen/focus");keyProcess=new ProcessBuilder(driver.toString(),"equals","2000").redirectErrorStream(true).start();return false;}
        if(mc.screen instanceof ToolsScreen screen){menuOpenSeen=true;require(NeoForgeClientEventHandler.isKeyDown(ModClientEventHandler.SWAP_TOOL)||!keyProcess.isAlive(),"GLFW native held key receipt missing");var c=screen.getScaledWindow(true);double angle=-Math.PI/2+2*Math.PI*menuDesired/5;double mx=c.getFirst()+60*Math.cos(angle),my=c.getSecond()+60*Math.sin(angle);require(RadialToolsOverlay.getHoveredIndex(c.getFirst(),c.getSecond(),(int)mx,(int)my,5)==menuDesired,"Native radial geometry prediction differs");double ratio=(double)mc.getWindow().getScreenWidth()/mc.getWindow().getGuiScaledWidth();double requestedX=mx*ratio,requestedY=my*ratio;GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),requestedX,requestedY);
            double[] actualX={0},actualY={0};GLFW.glfwGetCursorPos(mc.getWindow().getWindow(),actualX,actualY);require(Math.abs(actualX[0]-requestedX)<1&&Math.abs(actualY[0]-requestedY)<1,"Native GLFW cursor refused requested window position");
            if(!report.has("nativePointerDelivery")){var r=new JsonObject();r.addProperty("requestedX",requestedX);r.addProperty("requestedY",requestedY);r.addProperty("glfwX",actualX[0]);r.addProperty("glfwY",actualY[0]);r.addProperty("priorMouseHandlerX",mc.mouseHandler.xpos());r.addProperty("priorMouseHandlerY",mc.mouseHandler.ypos());r.addProperty("route","Original MouseHandler.onMove with actual GLFW readback after programmatic warp; actualOSheldkey, logical native pointer callback, no selected-index/hover writes");report.add("nativePointerDelivery",r);}
            var move=MouseHandler.class.getDeclaredMethod("onMove",long.class,double.class,double.class);move.setAccessible(true);move.invoke(mc.mouseHandler,mc.getWindow().getWindow(),actualX[0],actualY[0]);return false;}
        if(keyProcess.isAlive())return false;require(keyProcess.exitValue()==0&&menuOpenSeen&&menuHoverSeen,"Native radial OS/hover route incomplete");require(choices.size()==menuIndex+1&&choices.get(menuIndex).getAsJsonObject().get("index").getAsInt()==menuDesired,"Native render-release selected wrong action");
        var expected=expectedModes[menuIndex];if(HoseItem.getHoseMode(mc.player.getMainHandItem())!=expected[0]||HoseItem.getHoseTank(mc.player.getMainHandItem())!=expected[1])return false;
        pending=server(()->{require(HoseItem.getHoseMode(actor().getMainHandItem())==expected[0]&&HoseItem.getHoseTank(actor().getMainHandItem())==expected[1],"Native server radial state differs");snapshot("native-menu-"+menuIndex);});keyProcess=null;menuDesired=-1;return true;
    }
    public static void radial(int cx,int cy,int mx,int my,int result){var s=active;if(s==null||s.menuDesired<0||!(s.mc.screen instanceof ToolsScreen))return;if(result==s.menuDesired)s.menuHoverSeen=true;int retained=s.radialSamples.getOrDefault(s.menuIndex,0);if(retained<16&&s.drawSamples.size()<96){s.radialSamples.put(s.menuIndex,retained+1);var r=new JsonObject();r.addProperty("menu",s.menuIndex);r.addProperty("nativeResult",result);r.addProperty("cx",cx);r.addProperty("cy",cy);r.addProperty("mouseX",mx);r.addProperty("mouseY",my);r.addProperty("actualGlfwKeyDown",NeoForgeClientEventHandler.isKeyDown(ModClientEventHandler.SWAP_TOOL));s.drawSamples.add(r);}}
    public static void selected(Player player,int index){var s=active;if(s==null||player!=s.mc.player)return;var r=new JsonObject();r.addProperty("index",index);r.addProperty("menu",s.menuIndex);r.addProperty("originalCaller",StackWalker.getInstance().walk(f->f.limit(6).map(StackWalker.StackFrame::getMethodName).toList()).toString());s.choices.add(r);}
    public static synchronized void switched(Player player,String kind,int requested){var s=active;if(s==null||!player.getUUID().equals(s.mc.player.getUUID())||player.level().isClientSide)return;var r=new JsonObject();r.addProperty("kind",kind);r.addProperty("requested",requested);r.addProperty("serverActorTick",player.tickCount);r.addProperty("mode",HoseItem.getHoseMode(player.getMainHandItem()));r.addProperty("tank",HoseItem.getHoseTank(player.getMainHandItem()));s.actions.add(r);}
    public static synchronized void finished(ItemStack stack,Level level,LivingEntity entity){var s=active;if(s==null||!entity.getUUID().equals(s.mc.player.getUUID())||!stack.is(ModItems.HOSE.get()))return;if(level.isClientSide)s.finishClient++;else s.finishServer++;var r=new JsonObject();r.addProperty("kind","native-finish");r.addProperty("client",level.isClientSide);r.addProperty("actorTick",entity.tickCount);r.addProperty("remaining",entity.getUseItemRemainingTicks());s.actions.add(r);}
    public static void projectile(Level level,Entity entity,boolean admitted){var s=active;if(s==null||level.isClientSide||!(entity instanceof ThrownPotion potion)||potion.getOwner()==null||!potion.getOwner().getUUID().equals(s.mc.player.getUUID()))return;require(admitted&&s.potionId==null&&s.potion!=null&&ItemStack.matches(potion.getItem(),FluidStackHelper.getSplashItemStackFromFluidStack(s.potion)),"Native splash add/full components refused/multiple");s.potionId=potion.getUUID();var r=new JsonObject();r.addProperty("kind","native-potion-added");r.addProperty("uuid",s.potionId.toString());r.addProperty("stack",s.tag(potion.getItem()));s.actions.add(r);}
    private void recover165()throws Exception{
        var path=Path.of(recovery.get("reportPath").getAsString());require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))).equals(recovery.get("reportSHA256").getAsString()),"165 source report bytes differ");var source=JsonParser.parseString(Files.readString(path)).getAsJsonObject();require(source.get("failure").getAsString().equals("java.lang.IllegalStateException: Native radial OS/hover route incomplete")&&source.get("casesCompleted").getAsInt()==0,"165 failure provenance differs");var h=source.getAsJsonObject("hoseSpecialist");require(h.getAsJsonArray("nativeMenuSelections").size()==1&&h.getAsJsonArray("nativeMenuSelections").get(0).getAsJsonObject().get("index").getAsInt()==-1&&h.getAsJsonArray("nativeActions").isEmpty()&&h.getAsJsonArray("custodyStates").size()==1,"165 preaction provenance differs");var issued=h.getAsJsonArray("custodyStates").get(0).getAsJsonObject();require(issued.get("label").getAsString().equals("issued"),"165 issued fixture missing");var p=actor();require(p.getUUID().toString().equals("380df991-f603-344c-a090-369bad2a924a")&&p.getHealth()==20&&p.totalExperience==63&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.position().distanceToSqr(new Vec3(40.5,-60,0))<.0001,"165 source actor differs");
        var expectedPack=ItemStack.parseOptional(p.registryAccess(),net.minecraft.nbt.TagParser.parseTag(issued.get("backpack").getAsString()));var expectedHose=ItemStack.parseOptional(p.registryAccess(),net.minecraft.nbt.TagParser.parseTag(issued.get("hose").getAsString()));require(ItemStack.matches(AttachmentUtils.getWearingBackpack(p),expectedPack)&&ItemStack.matches(p.getMainHandItem(),expectedHose),"165 full typed fixture custody differs");require(p.getInventory().items.stream().filter(x->!x.isEmpty()).count()==1&&p.getInventory().armor.stream().allMatch(ItemStack::isEmpty)&&p.getInventory().offhand.stream().allMatch(ItemStack::isEmpty)&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"165 extra custody appeared");fluids(FluidStack.EMPTY,new FluidStack(Fluids.WATER,1000));quiet();var w=p.serverLevel();var sourceCow=UUID.fromString(recovery.get("cowUUID").getAsString());var e=w.getEntity(sourceCow);require(e instanceof Cow c&&c.getHealth()==10&&c.isNoAi()&&c.getCustomName()!=null&&c.getCustomName().equals(expectedPack.get(DataComponents.CUSTOM_NAME))&&c.position().distanceToSqr(new Vec3(40.5,-60,2.5))<.0001,"165 exact named cow provenance differs");
        e.discard();backSlot().setStackInSlot(0,ItemStack.EMPTY);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();empty();require(w.getEntity(sourceCow)==null&&!AttachmentUtils.isWearingBackpack(p),"165 native fixture retirement failed");p.setGameMode(GameType.CREATIVE);p.connection.teleport(.5,-60,8.65,0,0);var row=new JsonObject();row.addProperty("sourceReportSHA256",recovery.get("reportSHA256").getAsString());row.addProperty("exactTypedHoseBackpackWaterAndNamedCowRetired",true);row.addProperty("noRefundHealthXpStatWrites",true);report.add("exact165Recovery",row);
    }
    boolean ownsScreen(){return active==this&&menuDesired>=0&&mc.screen instanceof ToolsScreen;}
    private static boolean emptyHandler(net.neoforged.neoforge.items.IItemHandler handler){for(int i=0;i<handler.getSlots();i++)if(!handler.getStackInSlot(i).isEmpty())return false;return true;}
    private net.neoforged.neoforge.items.IItemHandlerModifiable backSlot(){var back=CuriosApi.getCuriosInventory(actor()).orElseThrow().getCurios().get("back");require(back!=null&&back.getStacks().getSlots()>0,"Authored native Curios back slot missing");return back.getStacks();}
    private BackpackWrapper wrapper(){return AttachmentUtils.getBackpackWrapper(actor(),AttachmentUtils.LOAD_ALL.get());}
    private TanksUpgrade tanks(){return wrapper().getUpgradeManager().getUpgrade(TanksUpgrade.class).orElseThrow();}
    private void fluids(FluidStack left,FluidStack right){require(FluidStack.matches(tanks().getLeftTank().getFluid(),left)&&FluidStack.matches(tanks().getRightTank().getFluid(),right),"Native full fluid type/components/quantity differs");}
    private void snapshot(String label){var r=new JsonObject();r.addProperty("label",label);r.addProperty("hose",tag(actor().getMainHandItem()));r.addProperty("backpack",tag(AttachmentUtils.getWearingBackpack(actor())));r.addProperty("left",tanks().getLeftTank().getFluid().saveOptional(actor().registryAccess()).toString());r.addProperty("right",tanks().getRightTank().getFluid().saveOptional(actor().registryAccess()).toString());states.add(r);}
    private String tag(ItemStack stack){return stack.isEmpty()?"empty":stack.save(actor().registryAccess()).toString();}
    private void aimCow(){pending=server(()->{var p=actor();var cow=p.serverLevel().getEntity(cowId);require(cow instanceof Cow,"Owned cow missing");var delta=cow.position().add(0,cow.getBbHeight()/2,0).subtract(p.getEyePosition());p.connection.teleport(p.getX(),p.getY(),p.getZ(),(float)Math.toDegrees(Math.atan2(-delta.x,delta.z)),(float)-Math.toDegrees(Math.atan2(delta.y,Math.sqrt(delta.x*delta.x+delta.z*delta.z))));});}
    private void aimAway(){pending=server(()->{var p=actor();p.connection.teleport(p.getX(),p.getY(),p.getZ(),180,0);});}
    private void useOnce()throws Exception{beginUse();mc.options.keyUse.setDown(false);ownsUse=false;}
    private void beginUse()throws Exception{require(mc.screen==null&&!mc.options.keyUse.isDown()&&!mc.player.isUsingItem(),"Hose native use owner refusal");mc.options.keyUse.setDown(true);ownsUse=true;var m=Minecraft.class.getDeclaredMethod("startUseItem");m.setAccessible(true);m.invoke(mc);}
    private void endUse(){mc.options.keyUse.setDown(false);ownsUse=false;mc.gameMode.releaseUsingItem(mc.player);}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Hose actor unavailable");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Hose refuses existing inventory/cursor");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(38,floor,-4,45,floor+5,4)).isEmpty(),"Hose fixture has foreign drops");}
    private void baseline(){require(actor().getHealth()==health&&actor().totalExperience==xp&&actor().getFoodData().getFoodLevel()==food&&actor().getActiveEffects().isEmpty(),"Hose actor health/XP/food/effects changed");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access task){return CompletableFuture.runAsync(()->{try{access.check();task.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private void capture(String label)throws Exception{try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){int w=image.getWidth(),h=image.getHeight();require(w>0&&h>0&&w<=4096&&h<=4096,"Hose capture dimensions");var small=new java.awt.image.BufferedImage(640,Math.max(1,h*640/w),java.awt.image.BufferedImage.TYPE_INT_RGB);for(int y=0;y<small.getHeight();y++)for(int x=0;x<640;x++){int c=image.getPixelRGBA(x*w/640,y*h/small.getHeight());small.setRGB(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));}var bytes=new java.io.ByteArrayOutputStream();require(javax.imageio.ImageIO.write(small,"jpg",bytes)&&bytes.size()<128*1024,"Hose capture bound");Files.write(output.resolve("hose-specialist-"+label+".jpg"),bytes.toByteArray(),StandardOpenOption.CREATE_NEW);}}
    void close(){if(ownsUse){mc.options.keyUse.setDown(false);ownsUse=false;}if(keyProcess!=null&&keyProcess.isAlive()){try{require(keyProcess.waitFor(3,java.util.concurrent.TimeUnit.SECONDS),"Self-releasing native key driver did not settle");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}}if(active==this)active=null;}
    private static void require(boolean okay,String message){if(!okay)throw new IllegalStateException(message);}
}
