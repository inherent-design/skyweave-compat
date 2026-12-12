/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.client.settings.KeyModifier;

/** Actual host-posted native input; read-only callback journal and guarded camera fixtures. */
public final class ExposureInputReview {
    private static volatile ExposureInputReview active;
    private static final List<String> SCENARIOS=List.of("modified-short","plain-inventory","modified-base-first","modified-modifier-first","middle-controls","screen-text","remap-modified","remap-bare","mouse-modified","mouse-bare","unbound-fallback");
    final JsonObject report=new JsonObject();
    private final Minecraft mc; private final int floor; private final LanternPhysicsReview.Access access;
    private final Path root,output; private final String runId; private final boolean expected;
    private final JsonObject recovery; private final boolean skipKeyboardRemap; private final InputConstants.Key loadedKey; private final KeyModifier loadedModifier; private boolean recoveryApplied; private volatile boolean recoveredBindingReady; private Vec3 recoveredPosition; private GameType recoveredMode;
    private final JsonArray cases=new JsonArray(),events=new JsonArray();
    private final Class<?> cameraType; private final KeyMapping binding;
    private CompletableFuture<Void> pending; private JsonObject row; private int index,phase,age,ticks,cleanupEscapes;
    private boolean done; private ItemStack issued; private volatile ItemStack activated; private volatile long actionTime=-1;
    private Vec3 position; private float yaw,pitch,health; private GameType mode; private CameraType view; private net.minecraft.world.entity.player.ChatVisiblity priorChat;
    private InputConstants.Key priorKey; private KeyModifier priorModifier; private Screen ownTextScreen,ownControlsScreen; private String requestId;

    ExposureInputReview(Minecraft mc,int floor,LanternPhysicsReview.Access access,Path root,Path output,String runId,boolean expected,JsonObject recovery,int firstCase,boolean skipKeyboardRemap,JsonObject packBindings) throws Exception {
        this.mc=mc;this.floor=floor;this.access=access;this.root=root;this.output=output;this.runId=runId;this.expected=expected;this.recovery=recovery;this.skipKeyboardRemap=skipKeyboardRemap;report.addProperty("skipKeyboardRemap",skipKeyboardRemap);require(firstCase>=0&&firstCase<SCENARIOS.size(),"Invalid explicit remaining input case");this.index=firstCase;report.addProperty("firstCase",firstCase);
        require(active==null&&Boolean.getBoolean("skyweave_compat.probe.exposureInput")&&Boolean.getBoolean("skyweave_compat.probe.exposureOwner"),"Explicit sole input observer flags required");
        require(net.neoforged.fml.ModList.get().getModContainerById("exposure").map(m->m.getModInfo().getVersion().toString().equals("1.9.21")).orElse(false),"Exposure1.9.21 required");
        cameraType=Class.forName("io.github.mortuusars.exposure.world.item.camera.CameraItem");
        var keys=Class.forName("io.github.mortuusars.exposure.client.input.KeyboardHandler");binding=(KeyMapping)keys.getMethod("getCameraControlsKey").invoke(null);
        // Resolve the configured mapping itself, not the native unbound fallback.
        var configured=keys.getDeclaredField("openCameraControlsKey");configured.setAccessible(true);require(binding==configured.get(null)||((KeyMapping)configured.get(null)).isUnbound(),"Unexpected camera mapping owner");
        actualBinding=(KeyMapping)configured.get(null);loadedKey=actualBinding.getKey();loadedModifier=actualBinding.getKeyModifier();
        if(packBindings!=null){
            var observed=new JsonObject();
            for(var entry:packBindings.entrySet()){
                var matches=Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals(entry.getKey())).toList();
                require(matches.size()==1,"Pack input mapping absent/duplicate: "+entry.getKey());
                var mapping=matches.get(0);var value=new JsonObject();value.addProperty("input",mapping.getKey().getName());value.addProperty("modifier",mapping.getKeyModifier().name());
                observed.add(entry.getKey(),value);require(value.equals(entry.getValue()),"Actual binding differs from authored input map: "+entry.getKey()+" expected="+entry.getValue()+" observed="+value);
            }
            report.add("admittedPackBindings",observed);
        }

        boolean mapped=Arrays.stream(Class.forName("io.github.mortuusars.exposure.client.input.Key").getDeclaredMethods()).anyMatch(m->m.getName().contains("skyweave$mappedPress"));
        boolean screen=Arrays.stream(Class.forName("io.github.mortuusars.exposure.client.camera.viewfinder.Viewfinder").getDeclaredMethods()).anyMatch(m->m.getName().contains("skyweave$screenKeyboard"));
        require(mapped==expected&&screen==expected,"Actual input hooks differ from explicit expected policy");
        Minecraft.class.getDeclaredMethod("openChatScreen",String.class);
        report.addProperty("expectedInputPatch",expected);report.addProperty("actualMappedHook",mapped);report.addProperty("actualScreenHook",screen);
        report.addProperty("scope","Host-posted physical keys/mouse under matching desktop ownership and exact foreground native PID. Existing world, original camera, selected Control/Mod+E then supported native rebindings, native control release orders, middle-click and actual chat focus. No photograph/attachment/camera-pose/OS-layout/general-UI acceptance.");report.add("cases",cases);report.add("events",events);active=this;
    }
    private final KeyMapping actualBinding;
    boolean tick() throws Exception {
        if(done)return true;access.check();require(++ticks<3000,"Exposure input review tick bound; preserve fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}age++;
        if(recovery!=null&&!recoveryApplied){require(mc.screen==null&&(!cameraActive()||recovery.has("sourceSession")&&recovery.get("sourceSession").getAsString().equals("151")),"Retained input recovery refuses unexpected active screen/camera");recoveryApplied=true;pending=server(this::recover145);phase=-1;age=0;return false;}
        if(phase==-1){require(age<120,"145 native recovery projection timeout");if(cameraActive()||!recoveredBindingReady||!mc.player.getInventory().isEmpty()||mc.gameMode.getPlayerMode()!=recoveredMode||mc.player.position().distanceToSqr(recoveredPosition)>.0001)return false;phase=0;age=0;return false;}
        if(phase==0){require(mc.screen==null&&!cameraActive()&&mc.player.getInventory().isEmpty()&&mc.player.getInventory().selected==0,"Neutral empty camera input baseline required");position=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();view=mc.options.getCameraType();priorChat=mc.options.chatVisibility().get();report.addProperty("priorChatVisibility",priorChat.name());priorKey=actualBinding.getKey();priorModifier=actualBinding.getKeyModifier();report.addProperty("priorKey",priorKey.getName());report.addProperty("priorModifier",priorModifier.name());pending=server(()->{empty();quiet();health=actor().getHealth();});phase=1;age=0;return false;}
        if(phase==1){
            if(skipKeyboardRemap&&index==6)index=8;
            if(index==SCENARIOS.size()){actualBinding.setKeyModifierAndCode(priorModifier,priorKey);mc.options.setCameraType(view);pending=server(()->{empty();quiet();actor().setGameMode(mode);actor().connection.teleport(position.x,position.y,position.z,yaw,pitch);});phase=9;age=0;return false;}
            require(!Screen.hasControlDown()&&!Screen.hasShiftDown()&&!Screen.hasAltDown(),"Input fixture refuses held modifiers");
            if(index==8||index==9)require(Arrays.stream(mc.options.keyMappings).noneMatch(k->k!=actualBinding&&k.getKey().equals(InputConstants.Type.MOUSE.getOrCreate(4))),"Declared temporary mouse binding has an existing native owner");
            if(index==6||index==7)require(Arrays.stream(mc.options.keyMappings).noneMatch(k->k!=actualBinding&&k.getKey().equals(InputConstants.Type.KEYSYM.getOrCreate(283))),"Declared native PrintScreen remap fixture already has a native owner");
            var key=index>=8?InputConstants.Type.MOUSE.getOrCreate(4):InputConstants.Type.KEYSYM.getOrCreate(index>=6?283:69);
            actualBinding.setKeyModifierAndCode(index==10?KeyModifier.NONE:KeyModifier.CONTROL,index==10?InputConstants.UNKNOWN:key);mc.options.setCameraType(CameraType.FIRST_PERSON);activated=null;actionTime=-1;ownTextScreen=null;ownControlsScreen=null;cleanupEscapes=0;
            row=new JsonObject();row.addProperty("scenario",SCENARIOS.get(index));row.addProperty("key",actualBinding.getKey().getName());row.addProperty("modifier",actualBinding.getKeyModifier().name());cases.add(row);
            pending=server(()->{empty();quiet();var item=(net.minecraft.world.item.Item)((java.util.function.Supplier<?>)Class.forName("io.github.mortuusars.exposure.Exposure$Items").getField("CAMERA").get(null)).get();issued=new ItemStack(item);actor().setGameMode(GameType.SURVIVAL);actor().connection.teleport(10.5,floor+1,-4.5,0,0);actor().getInventory().selected=0;actor().setItemInHand(InteractionHand.MAIN_HAND,issued.copy());actor().inventoryMenu.broadcastChanges();row.addProperty("issued",issued.save(actor().registryAccess()).toString());});phase=2;age=0;return false;
        }
        if(phase==2){require(age<120,"Input factory projection timeout");if(age<20||mc.player.getMainHandItem().isEmpty()||!ExposureCameraReadiness.matches(mc.player.getMainHandItem().save(mc.level.registryAccess()),issued.save(mc.level.registryAccess())))return false;var use=Minecraft.class.getDeclaredMethod("startUseItem");use.setAccessible(true);use.invoke(mc);phase=3;age=0;return false;}
        if(phase==3){require(age<120,"Input original activation timeout");if(activated==null||!cameraActive()||!mc.player.getMainHandItem().save(mc.level.registryAccess()).equals(activated.save(mc.level.registryAccess())))return false;require(ExposureCameraReadiness.matchesActivation(activated.save(mc.level.registryAccess()),issued.save(mc.level.registryAccess())),"Input camera activation changed undeclared components");if(index==5){mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.FULL);row.addProperty("nativeChatVisibilityForTextContext",mc.options.chatVisibility().get().name());var open=Minecraft.class.getDeclaredMethod("openChatScreen",String.class);open.setAccessible(true);open.invoke(mc,"");require(mc.screen instanceof ChatScreen,"Original chat did not open");ownTextScreen=mc.screen;}phase=4;age=0;return false;}
        if(phase==4){if(age<15)return false;require((index==5?!cameraActive():cameraActive())&&mc.isWindowActive(),"Native camera screen-policy or focus differs before actual input request");if(index==5)require(mc.screen==ownTextScreen&&mc.screen.getFocused() instanceof EditBox,"Original chat input focus unavailable");requestId=UUID.randomUUID().toString();var request=new JsonObject();request.addProperty("owner","skyweave-animation-review");request.addProperty("runId",runId);request.addProperty("requestId",requestId);request.addProperty("case",index);request.addProperty("scenario",SCENARIOS.get(index));request.addProperty("nativePid",ProcessHandle.current().pid());request.addProperty("output",output.toString());request.addProperty("expiresMillis",System.currentTimeMillis()+20000);write(root.resolve("exposure-input-request.json"),request);row.addProperty("requestId",requestId);row.addProperty("cameraBefore",cameraActive());row.addProperty("screenBefore",mc.screen==null?"none":mc.screen.getClass().getName());phase=5;age=0;return false;}
        if(phase==5){
            require(age<420,"Actual input acknowledgement timeout");var file=root.resolve("exposure-input-ack.json");if(!Files.isRegularFile(file))return false;var ack=JsonParser.parseString(Files.readString(file)).getAsJsonObject();if(!requestId.equals(ack.get("requestId").getAsString()))return false;require(ack.get("completed").getAsBoolean(),"Host input refused/failed: "+ack);if(age<10)return false;
            require(!Screen.hasControlDown()&&!Screen.hasShiftDown()&&!Screen.hasAltDown(),"Host left modifier held");row.add("hostAck",ack);row.addProperty("cameraAfter",cameraActive());row.addProperty("controlsAfter",controlsActive());row.addProperty("screenAfter",mc.screen==null?"none":mc.screen.getClass().getName());if(index==5){boolean own=mc.screen==ownTextScreen&&mc.screen.getFocused() instanceof EditBox;row.addProperty("textOwnerRetained",own);row.addProperty("textAfter",own?((EditBox)mc.screen.getFocused()).getValue():"unavailable_after_original_route");if(expected)require(own,"Original chat owner/focus changed");}
            long actualEvents=events.asList().stream().filter(v->v.getAsJsonObject().get("case").getAsInt()==index).count();require(actualEvents>=2,"No actual native input callbacks observed");row.addProperty("nativeCallbacks",actualEvents);
            boolean desiredCamera=index!=1&&index!=5;boolean desiredControls=index==0||index==4||index==6||index==8||index==10;
            if(expected){require(cameraActive()==desiredCamera&&controlsActive()==desiredControls,"Changed input route differs from native channel expectation");if(index==5)require("e".equals(row.get("textAfter").getAsString()),"Chat did not receive native typed e");}
            else {row.addProperty("originalRouteMatchesDesired",cameraActive()==desiredCamera&&controlsActive()==desiredControls);}
            phase=6;age=0;return false;
        }
        if(phase==6){require(age<140,"Input native close timeout");if(mc.screen!=null||cameraActive()){if(age%8==0){require(++cleanupEscapes<=4,"Native Escape did not retire input context");escape();}return false;}var client=mc.player.getMainHandItem().save(mc.level.registryAccess());pending=server(()->{var p=actor();var actual=p.getMainHandItem();var expected=activated.copy();cameraType.getMethod("setActive",ItemStack.class,boolean.class).invoke(expected.getItem(),expected,false);var selfie=Class.forName("io.github.mortuusars.exposure.world.item.camera.CameraSettings").getField("SELFIE_MODE").get(null);selfie.getClass().getMethod("set",ItemStack.class,Object.class).invoke(selfie,expected,false);if(actionTime>=0)cameraType.getMethod("setLastActionTime",ItemStack.class,long.class).invoke(expected.getItem(),expected,actionTime);row.addProperty("retiredServer",actual.save(p.registryAccess()).toString());row.addProperty("expectedRetired",expected.save(p.registryAccess()).toString());row.addProperty("retiredClient",client.toString());require(actual.save(p.registryAccess()).equals(expected.save(p.registryAccess()))&&client.equals(actual.save(p.registryAccess())),"Input camera full typed client/server/expected differs");for(int i=1;i<p.getInventory().getContainerSize();i++)require(p.getInventory().getItem(i).isEmpty(),"Input unexpected custody");require(p.getHealth()==health&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Input actor/cursor changed");quiet();p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();row.addProperty("nativeFactoryRetired",true);});phase=7;age=0;return false;}
        if(phase==7){require(age<100,"Input camera retirement projection timeout");if(!mc.player.getInventory().isEmpty())return false;if(index==5)mc.options.chatVisibility().set(priorChat);index++;phase=1;age=0;return false;}
        if(phase==9){require(age<120,"Input actor restoration timeout");if(age<15||mc.gameMode.getPlayerMode()!=mode||mc.player.position().distanceToSqr(position)>.0001)return false;require(actualBinding.getKey().equals(priorKey)&&actualBinding.getKeyModifier()==priorModifier,"Native binding restoration failed");pending=server(()->{empty();quiet();require(actor().getHealth()==health,"Input reset changed health");});phase=10;return false;}
        if(phase==10){report.addProperty("status",expected?"pass_native_modified_channels_and_screen_ownership":"observed_original_routes_custody_and_reset");done=true;close();return true;}throw new IllegalStateException("Unknown input phase");
    }
    private void recover145() throws Exception {
        String source=recovery.has("sourceSession")?recovery.get("sourceSession").getAsString():"145";
        require(source.equals("145")||source.equals("149")||source.equals("150")||source.equals("151"),"Unrecognized retained input source");
        boolean after149=source.equals("149"),after150=source.equals("150"),after151=source.equals("151");
        var reportPath=root.resolve("packet-sessions/"+(after151?"0143":after150?"0142":after149?"0141":"0137")+"/animation-review-result.json");
        var base=Path.of("/Users/zer0cell/.moment/coordination/animation-execution-20261209/exposure-input");
        var actorPath=base.resolve("native"+source+"/saved-actor.json");
        var beforePath=base.resolve("native145/level.dat_old-actor.json");
        require(Files.size(reportPath)<8*1024*1024&&Files.size(actorPath)<65536&&Files.size(beforePath)<65536,"145 source sizes");
        for(var entry:Map.of(reportPath,"reportSha256",actorPath,"savedActorSha256",beforePath,"beforeActorSha256").entrySet())
            require(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(entry.getKey()))).equals(recovery.get(entry.getValue()).getAsString()),"145 source hash changed");
        var old=JsonParser.parseString(Files.readString(reportPath)).getAsJsonObject();
        require(old.get("failure").getAsString().equals(after150||after151?"java.lang.IllegalStateException: Changed input route differs from native channel expectation":after149?"java.lang.IllegalStateException: Camera or focus lost before actual input request":"java.lang.IllegalStateException: No actual native input callbacks observed"),"Unexpected retained input failure");
        var input=old.getAsJsonObject("exposureInput");var items=input.getAsJsonArray("cases");
        require(items.size()==(after151?1:after150?3:after149?6:2)&&!items.get(items.size()-1).getAsJsonObject().has("nativeFactoryRetired"),"Retained input case count/progress differs");
        for(int n=0;n<items.size()-1;n++)require(items.get(n).getAsJsonObject().get("nativeFactoryRetired").getAsBoolean(),"Prior input fixture not retired");
        if(after149)require(input.getAsJsonObject("guarded145Recovery").get("exactUnpaidCameraRetired").getAsBoolean()&&items.get(5).getAsJsonObject().get("scenario").getAsString().equals("screen-text")&&!items.get(5).getAsJsonObject().has("requestId"),"149 source recovery/text progress differs");
        if(after150)require(input.get("firstCase").getAsInt()==5&&input.getAsJsonObject("guarded149Recovery").get("exactUnpaidCameraRetired").getAsBoolean()&&items.get(2).getAsJsonObject().get("scenario").getAsString().equals("remap-bare"),"150 source partial/provenance differs");
        if(after151)require(input.get("firstCase").getAsInt()==6&&input.getAsJsonObject("guarded150Recovery").get("exactUnpaidCameraRetired").getAsBoolean()&&items.get(0).getAsJsonObject().get("key").getAsString().equals("key.keyboard.f13")&&items.get(0).getAsJsonObject().getAsJsonObject("hostAck").get("completed").getAsBoolean(),"151 exact source alias/provenance differs");
        var current=JsonParser.parseString(Files.readString(actorPath)).getAsJsonObject();var before=JsonParser.parseString(Files.readString(beforePath)).getAsJsonObject();
        require(current.get("uuid").equals(before.get("uuid"))&&before.get("mode").getAsInt()==1&&before.get("inventoryCount").getAsInt()==0&&before.get("health").getAsFloat()==20&&before.get("xp").getAsInt()==63,"145 native prior actor provenance differs");
        var p=actor();var pos=current.getAsJsonArray("position");var expectedPosition=new Vec3(pos.get(0).getAsDouble(),pos.get(1).getAsDouble(),pos.get(2).getAsDouble());
        require(p.getUUID().toString().equals(current.get("uuid").getAsString())&&p.gameMode.getGameModeForPlayer()==GameType.byId(current.get("mode").getAsInt())&&p.getHealth()==current.get("health").getAsFloat()&&p.totalExperience==current.get("xp").getAsInt()&&p.position().distanceToSqr(expectedPosition)<.000001&&p.getInventory().selected==0,"145 current actor changed");
        require(p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"145 cursor/menu custody");for(int i=1;i<p.getInventory().getContainerSize();i++)require(p.getInventory().getItem(i).isEmpty(),"145 unexpected inventory");quiet();
        var stack=p.getMainHandItem();var full=net.minecraft.nbt.TagParser.parseTag(current.get("camera").getAsString());var issued=net.minecraft.nbt.TagParser.parseTag(items.get(items.size()-1).getAsJsonObject().get("issued").getAsString());
        boolean exactSource=stack.save(p.registryAccess()).equals(full),nativeReloadInactive=false;
        if(after151&&!exactSource){
            var expectedReload=ItemStack.parseOptional(p.registryAccess(),full);
            require(!expectedReload.isEmpty()&&ExposureCameraReadiness.matchesActivation(full,issued),"151 active source is not the exact native fixture");
            cameraType.getMethod("setActive",ItemStack.class,boolean.class).invoke(expectedReload.getItem(),expectedReload,false);
            nativeReloadInactive=stack.save(p.registryAccess()).equals(expectedReload.save(p.registryAccess()));
        }
        require(!stack.isEmpty()&&stack.getCount()==1&&(exactSource||nativeReloadInactive)&&(after151?ExposureCameraReadiness.matchesActivation(full,issued):ExposureCameraReadiness.matchesClosedInputFixture(full,issued)),"Full unpaid input camera source differs");
        report.addProperty("retainedFactoryMatchedOriginalNativeInactiveCopy",nativeReloadInactive);
        var beforePosition=before.getAsJsonArray("position");var rotation=before.getAsJsonArray("rotation");recoveredPosition=new Vec3(beforePosition.get(0).getAsDouble(),beforePosition.get(1).getAsDouble(),beforePosition.get(2).getAsDouble());recoveredMode=GameType.byId(before.get("mode").getAsInt());
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();p.setGameMode(recoveredMode);p.connection.teleport(recoveredPosition.x,recoveredPosition.y,recoveredPosition.z,rotation.get(0).getAsFloat(),rotation.get(1).getAsFloat());
        var key=input.get("priorKey").getAsString();var modifier=KeyModifier.valueOf(input.get("priorModifier").getAsString());require(key.equals("key.keyboard.unknown")&&modifier==KeyModifier.NONE,"145 prior binding differs");
        mc.execute(()->{actualBinding.setKeyModifierAndCode(loadedModifier,loadedKey);recoveredBindingReady=true;});
        var receipt=new JsonObject();receipt.addProperty("sourceReportSha256",recovery.get("reportSha256").getAsString());receipt.addProperty("nativeBeforeActorSha256",recovery.get("beforeActorSha256").getAsString());receipt.addProperty("exactUnpaidCameraRetired",true);receipt.addProperty("nativePriorModePositionRotationRestored",true);receipt.addProperty("noHealthXpStatsEffectsWritesOrRefund",true);report.add("guarded"+source+"Recovery",receipt);
    }
    boolean running(){return !done;}
    public boolean ownsScreen(){if(done||mc.screen==null)return false;if(mc.screen==ownTextScreen||mc.screen==ownControlsScreen)return true;try{var finder=Class.forName("io.github.mortuusars.exposure.client.camera.CameraClient").getMethod("viewfinder").invoke(null);if(finder==null)return false;boolean own=((Optional<?>)finder.getClass().getMethod("controlsScreen").invoke(finder)).filter(s->s==mc.screen).isPresent();if(own)ownControlsScreen=mc.screen;return own;}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}}
    public static void keyboard(long window,int key,int scan,int action,int mods){var s=active;if(s==null||s.phase!=5||window!=s.mc.getWindow().getWindow())return;var r=s.event("keyboard");r.addProperty("key",key);r.addProperty("scan",scan);r.addProperty("action",action);r.addProperty("mods",mods);r.addProperty("nativeControlDown",Screen.hasControlDown());r.addProperty("nativeInventoryRaw",s.mc.options.keyInventory.matches(key,scan));r.addProperty("nativeControlsEligible",s.actualBinding.isActiveAndMatches(InputConstants.getKey(key,scan)));}
    public static void mouse(long window,int button,int action,int mods){var s=active;if(s==null||s.phase!=5||window!=s.mc.getWindow().getWindow())return;var r=s.event("mouse");r.addProperty("button",button);r.addProperty("action",action);r.addProperty("mods",mods);r.addProperty("nativeControlDown",Screen.hasControlDown());}
    private JsonObject event(String channel){require(events.size()<160,"Input callback journal bound");var r=new JsonObject();r.addProperty("case",index);r.addProperty("scenario",SCENARIOS.get(index));r.addProperty("channel",channel);r.addProperty("cameraActive",cameraActiveUnchecked());r.addProperty("controlsActive",controlsActiveUnchecked());r.addProperty("windowActive",mc.isWindowActive());events.add(r);return r;}
    public static void nativeUse(String stage,Player p,InteractionHand hand,String result){var s=active;if(s!=null&&stage.equals("return")&&!p.level().isClientSide&&hand==InteractionHand.MAIN_HAND&&p.getUUID().equals(s.mc.player.getUUID())&&s.activated==null)s.activated=p.getMainHandItem().copy();}
    public static void nativeAction(String stage,Object holder,ItemStack stack,long time){var s=active;if(s==null||!stage.equals("return"))return;try{var e=(net.minecraft.world.entity.Entity)holder.getClass().getMethod("asHolderEntity").invoke(holder);if(!e.level().isClientSide&&e.getUUID().equals(s.mc.player.getUUID()))s.actionTime=time;}catch(Exception e){throw new IllegalStateException(e);}}
    private boolean cameraActiveUnchecked(){try{return cameraActive();}catch(Exception e){throw new IllegalStateException(e);}}
    private boolean controlsActiveUnchecked(){try{return controlsActive();}catch(Exception e){throw new IllegalStateException(e);}}
    private static boolean cameraActive() throws Exception{return (boolean)Class.forName("io.github.mortuusars.exposure.client.camera.CameraClient").getMethod("isActive").invoke(null);}
    private static boolean controlsActive() throws Exception{var f=Class.forName("io.github.mortuusars.exposure.client.camera.CameraClient").getMethod("viewfinder").invoke(null);return f!=null&&(boolean)f.getClass().getMethod("controlsActive").invoke(f);}
    private void escape() throws Exception{var m=net.minecraft.client.KeyboardHandler.class.getDeclaredMethod("keyPress",long.class,int.class,int.class,int.class,int.class);m.setAccessible(true);m.invoke(mc.keyboardHandler,mc.getWindow().getWindow(),256,0,1,0);m.invoke(mc.keyboardHandler,mc.getWindow().getWindow(),256,0,0,0);}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Missing living input actor");return p;}
    private void empty(){require(actor().getInventory().isEmpty()&&actor().containerMenu==actor().inventoryMenu&&actor().containerMenu.getCarried().isEmpty(),"Input actor custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(7,floor,-8,16,floor+7,1)).isEmpty(),"Input corridor drops");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access action){return CompletableFuture.runAsync(()->{try{access.check();action.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    private static void write(Path path,JsonObject value)throws Exception{var temp=path.resolveSibling(path.getFileName()+".tmp");Files.writeString(temp,value.toString());Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
    void close(){if(active==this)active=null;if(priorChat!=null)mc.options.chatVisibility().set(priorChat);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
