/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.google.gson.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** Original camera use -> shutter -> native client image upload -> server repository. */
public final class ExposurePhotoReview {
    private static volatile ExposurePhotoReview active;
    final JsonObject report=new JsonObject();
    private final Minecraft mc;
    private final int floor;
    private final LanternPhysicsReview.Access access;
    private final JsonArray cases=new JsonArray(), calls=new JsonArray();
    private final Class<?> cameraType, attachmentType, filmType;
    private final Object attachment;
    private CompletableFuture<Void> pending;
    private ItemStack issued, issuedFilm, producedFilm, finalStack;
    private volatile ItemStack activation;
    private volatile long actionTime=-1;
    private volatile int serverReturns;
    private volatile boolean dataReady;
    private JsonObject row;
    private int phase,age,index,ticks;
    private boolean done;
    private Vec3 priorPosition;
    private float yaw,pitch,health;
    private GameType mode;
    private CameraType view;

    ExposurePhotoReview(Minecraft mc,int floor,LanternPhysicsReview.Access access) throws Exception {
        this.mc=mc;this.floor=floor;this.access=access;
        require(active==null && Boolean.getBoolean("skyweave_compat.probe.exposurePhoto") && Boolean.getBoolean("skyweave_compat.probe.exposureOwner"),"Exact sole photo observer flags required");
        require(net.neoforged.fml.ModList.get().getModContainerById("exposure").map(m->m.getModInfo().getVersion().toString().equals("1.9.21")).orElse(false),"Exposure1.9.21 required");
        cameraType=Class.forName("io.github.mortuusars.exposure.world.item.camera.CameraItem");attachmentType=Class.forName("io.github.mortuusars.exposure.world.item.camera.Attachment");filmType=Class.forName("io.github.mortuusars.exposure.world.item.FilmItem");attachment=attachmentType.getField("FILM").get(null);
        report.addProperty("scope","Original main-hand activation/use/shutter with native factory black-and-white film, original client capture/upload/native server repository; then native no-film refusal. Declared unpaid camera+film fixture via supported native Attachment.set, no fabricated frames/image/ID, no recipe/menu insertion, developer camera or direct capture invocation. Repository outputs retained; no first-person fitting, GPU shader, remote or cost acceptance.");
        report.add("cases",cases);report.add("nativeCalls",calls);active=this;
    }
    boolean tick() throws Exception {
        if(done)return true;access.check();require(++ticks<1500,"Photo workflow exceeded bounded client ticks; preserve fixture");
        if(pending!=null){if(!pending.isDone())return false;pending.join();pending=null;}age++;
        require(!mc.options.keyUse.isDown()&&!mc.options.keyAttack.isDown(),"Photo review refuses held use/attack");
        if(phase==0){
            require(mc.screen==null&&!cameraActive()&&mc.player.getInventory().isEmpty()&&mc.player.getInventory().selected==0,"Neutral empty camera baseline required");
            priorPosition=mc.player.position();yaw=mc.player.getYRot();pitch=mc.player.getXRot();mode=mc.gameMode.getPlayerMode();view=mc.options.getCameraType();
            pending=server(()->{empty();quiet();health=actor().getHealth();});phase=1;return false;
        }
        if(phase==1){
            if(index==2){mc.options.setCameraType(view);pending=server(()->{empty();quiet();actor().setGameMode(mode);actor().connection.teleport(priorPosition.x,priorPosition.y,priorPosition.z,yaw,pitch);});phase=9;age=0;return false;}
            row=new JsonObject();row.addProperty("filmExpected",index==0);cases.add(row);activation=null;actionTime=-1;serverReturns=0;dataReady=false;producedFilm=null;finalStack=null;mc.options.setCameraType(CameraType.FIRST_PERSON);
            pending=server(()->{
                empty();quiet();var items=Class.forName("io.github.mortuusars.exposure.Exposure$Items");
                issued=new ItemStack((net.minecraft.world.item.Item)((java.util.function.Supplier<?>)items.getField("CAMERA").get(null)).get());
                issuedFilm=new ItemStack((net.minecraft.world.item.Item)((java.util.function.Supplier<?>)items.getField("BLACK_AND_WHITE_FILM").get(null)).get());
                require(frames(issuedFilm).isEmpty(),"Factory film not empty");if(index==0)attachmentType.getMethod("set",ItemStack.class,ItemStack.class).invoke(attachment,issued,issuedFilm.copy());
                actor().setGameMode(GameType.SURVIVAL);actor().connection.teleport(10.5,floor+1,-4.5,0,-10);actor().getInventory().selected=0;actor().setItemInHand(InteractionHand.MAIN_HAND,issued.copy());actor().inventoryMenu.broadcastChanges();row.addProperty("issued",issued.save(actor().registryAccess()).toString());row.addProperty("issuedFilm",index==0?issuedFilm.save(actor().registryAccess()).toString():"none");
            });phase=2;age=0;return false;
        }
        if(phase==2){
            require(age<120,"Photo factory projection timeout");if(age<20||!ready())return false;
            use();phase=3;age=0;return false;
        }
        if(phase==3){
            require(age<120,"Original camera activation/typed projection timeout");
            if(activation==null||!cameraActive()||!flag("isActive",mc.player.getMainHandItem()))return false;
            if(!mc.player.getMainHandItem().save(mc.level.registryAccess()).equals(activation.save(mc.level.registryAccess())))return false;
            pending=server(()->{var stack=actor().getMainHandItem();require(ExposureCameraReadiness.matchesActivation(activation.save(actor().registryAccess()),issued.save(actor().registryAccess())),"Native activation changed undeclared components");require(stack.save(actor().registryAccess()).equals(activation.save(actor().registryAccess())),"Native activation client/server mismatch");row.addProperty("activated",stack.save(actor().registryAccess()).toString());row.addProperty("canTakePhotoBefore",canTake(stack));require(canTake(stack)==(index==0),"Native film admission differs");});phase=4;age=0;return false;
        }
        if(phase==4){if(age<20)return false;use();phase=5;age=0;return false;}
        if(phase==5){
            require(age<400,"Original shutter/capture upload/full components timeout");
            if(age%5==0){pending=server(this::observePhoto);return false;}
            if(!dataReady||finalStack==null||!mc.player.getMainHandItem().save(mc.level.registryAccess()).equals(finalStack.save(mc.level.registryAccess())))return false;
            inputEscape();phase=6;age=0;return false;
        }
        if(phase==6){
            require(age<120,"Original camera exit timeout");if(cameraActive()||mc.screen!=null||flag("isActive",mc.player.getMainHandItem()))return false;
            var client=mc.player.getMainHandItem().save(mc.level.registryAccess());
            pending=server(()->{
                var p=actor();var actual=p.getMainHandItem();var expected=expected(false);
                row.addProperty("retiredClient",client.toString());row.addProperty("retiredServer",actual.save(p.registryAccess()).toString());row.addProperty("expected",expected.save(p.registryAccess()).toString());
                require(actual.save(p.registryAccess()).equals(expected.save(p.registryAccess()))&&client.equals(actual.save(p.registryAccess())),"Full camera expected/client/server differs after original photo and exit");
                require(p.getHealth()==health&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Photo actor/cursor changed");
                for(int i=1;i<p.getInventory().getContainerSize();i++)require(p.getInventory().getItem(i).isEmpty(),"Unexpected photo custody");quiet();row.addProperty("nativeXpRetained",p.totalExperience);row.addProperty("nativeServerUseReturns",serverReturns);require(serverReturns==2,"Original activation/shutter call count differs");
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.inventoryMenu.broadcastChanges();row.addProperty("status","pass_native_photo_or_no_film_refusal");
            });phase=7;age=0;return false;
        }
        if(phase==7){require(age<120,"Camera item retirement projection timeout");if(!mc.player.getInventory().isEmpty())return false;index++;phase=1;age=0;return false;}
        if(phase==9){require(age<120,"Photo actor restoration timeout");if(age<15||mc.gameMode.getPlayerMode()!=mode||mc.player.position().distanceToSqr(priorPosition)>.0001)return false;pending=server(()->{empty();quiet();require(actor().getHealth()==health,"Photo reset health changed");});phase=10;return false;}
        if(phase==10){report.addProperty("status","pass_original_photo_upload_then_no_film_refusal_and_reset");close();done=true;return true;}
        throw new IllegalStateException("Unknown photo phase");
    }
    private void observePhoto() throws Exception {
        var p=actor();var stack=p.getMainHandItem();require(stack.getItem()==issued.getItem()&&stack.getCount()==1,"Camera changed identity/count");
        var film=film(stack);var fs=film.isEmpty()?List.of():frames(film);require(fs.size()<=(index==0?1:0),"Unexpected native film frame count");
        var shutter=cameraType.getMethod("getShutter").invoke(stack.getItem());if((boolean)shutter.getClass().getMethod("isOpen",ItemStack.class).invoke(shutter,stack)||p.getCooldowns().isOnCooldown(stack.getItem()))return;
        if(index==0){
            if(fs.size()!=1)return;var frame=fs.getFirst();var identifier=frame.getClass().getMethod("identifier").invoke(frame);var id=(String)identifier.getClass().getMethod("id").invoke(identifier);require(id!=null&&!id.isBlank(),"Original frame has no native image ID");
            var repo=Class.forName("io.github.mortuusars.exposure.ExposureServer").getMethod("exposureRepository").invoke(null);var request=repo.getClass().getMethod("load",String.class).invoke(repo,id);var data=(Optional<?>)request.getClass().getMethod("getData").invoke(request);if(data.isEmpty())return;var image=data.get();int w=(int)image.getClass().getMethod("getWidth").invoke(image),h=(int)image.getClass().getMethod("getHeight").invoke(image);byte[] pixels=(byte[])image.getClass().getMethod("getPixels").invoke(image);require(w>0&&h>0&&w<=4096&&h<=4096&&pixels.length==w*h,"Native uploaded image dimensions invalid");var values=new HashSet<Byte>();for(byte b:pixels)values.add(b);require(values.size()>1,"Native image contains no varied scene data");
            producedFilm=film.copy();var normalized=producedFilm.copy();var frameComponent=Class.forName("io.github.mortuusars.exposure.Exposure$DataComponents").getField("FILM_FRAMES").get(null);var type=(net.minecraft.core.component.DataComponentType<?>)frameComponent;normalized.remove(type);var blank=issuedFilm.copy();blank.remove(type);require(normalized.save(p.registryAccess()).equals(blank.save(p.registryAccess())),"Native film changed undeclared components beyond frames");
            row.addProperty("nativeFrameId",id);row.addProperty("nativeImageWidth",w);row.addProperty("nativeImageHeight",h);row.addProperty("nativeImagePixelBytes",pixels.length);row.addProperty("nativeImageValues",values.size());row.addProperty("nativeImagePixelsSha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(pixels)));row.addProperty("filmAfter",film.save(p.registryAccess()).toString());
        } else {if(age<40)return;require(film.isEmpty()&&!canTake(stack),"No-film native refusal failed");row.addProperty("nativeNoFilmRefusal",true);}
        var expected=expected(true);row.addProperty("photoServer",stack.save(p.registryAccess()).toString());row.addProperty("photoExpected",expected.save(p.registryAccess()).toString());require(stack.save(p.registryAccess()).equals(expected.save(p.registryAccess())),"Photo changed undeclared camera components");finalStack=stack.copy();dataReady=true;
    }
    private ItemStack expected(boolean activeFlag) throws Exception {
        require(activation!=null,"Original activation missing");var e=activation.copy();cameraType.getMethod("setActive",ItemStack.class,boolean.class).invoke(e.getItem(),e,activeFlag);
        var selfie=Class.forName("io.github.mortuusars.exposure.world.item.camera.CameraSettings").getField("SELFIE_MODE").get(null);selfie.getClass().getMethod("set",ItemStack.class,Object.class).invoke(selfie,e,false);
        if(actionTime>=0)cameraType.getMethod("setLastActionTime",ItemStack.class,long.class).invoke(e.getItem(),e,actionTime);
        if(index==0&&producedFilm!=null){attachmentType.getMethod("set",ItemStack.class,ItemStack.class).invoke(attachment,e,producedFilm.copy());var shutter=cameraType.getMethod("getShutter").invoke(e.getItem());var state=Class.forName("io.github.mortuusars.exposure.world.item.camera.ShutterState");shutter.getClass().getMethod("setState",ItemStack.class,state).invoke(shutter,e,state.getField("CLOSED").get(null));}
        return e;
    }
    public static void nativeUse(String stage,Player player,InteractionHand hand,String result) {
        var s=active;if(s==null||hand!=InteractionHand.MAIN_HAND||!player.getUUID().equals(s.mc.player.getUUID()))return;
        synchronized(s.calls){require(s.calls.size()<24,"Native photo call bound");var r=new JsonObject();r.addProperty("case",s.index);r.addProperty("phase",s.phase);r.addProperty("side",player.level().isClientSide?"client":"server");r.addProperty("stage",stage);r.addProperty("result",result);s.calls.add(r);}
        if(stage.equals("return")&&!player.level().isClientSide){s.serverReturns++;if(s.activation==null)s.activation=player.getItemInHand(hand).copy();}
    }
    public static void nativeAction(String stage,Object holder,ItemStack stack,long actionTime) {
        var s=active;if(s==null||!stage.equals("return"))return;
        try{var entity=(net.minecraft.world.entity.Entity)holder.getClass().getMethod("asHolderEntity").invoke(holder);if(!entity.level().isClientSide&&entity.getUUID().equals(s.mc.player.getUUID()))s.actionTime=actionTime;}catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    private ItemStack film(ItemStack camera) throws Exception {var stored=attachmentType.getMethod("get",ItemStack.class).invoke(attachment,camera);return (ItemStack)stored.getClass().getMethod("getCopy").invoke(stored);}
    private List<?> frames(ItemStack film) throws Exception{return (List<?>)filmType.getMethod("getStoredFrames",ItemStack.class).invoke(film.getItem(),film);}
    private boolean canTake(ItemStack stack) throws Exception{return (boolean)cameraType.getMethod("canTakePhoto",Class.forName("io.github.mortuusars.exposure.world.entity.CameraHolder"),ItemStack.class).invoke(stack.getItem(),actor(),stack);}
    private boolean ready(){var stack=mc.player.getMainHandItem();return !stack.isEmpty()&&ExposureCameraReadiness.matches(stack.save(mc.level.registryAccess()),issued.save(mc.level.registryAccess()));}
    private boolean flag(String key,ItemStack stack) throws Exception{return !stack.isEmpty()&&(boolean)cameraType.getMethod(key,ItemStack.class).invoke(stack.getItem(),stack);}
    private static boolean cameraActive() throws Exception{return (boolean)Class.forName("io.github.mortuusars.exposure.client.camera.CameraClient").getMethod("isActive").invoke(null);}
    private void use() throws Exception{var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);}
    private void inputEscape() throws Exception{var method=mc.keyboardHandler.getClass().getDeclaredMethod("keyPress",long.class,int.class,int.class,int.class,int.class);method.setAccessible(true);method.invoke(mc.keyboardHandler,mc.getWindow().getWindow(),256,0,1,0);method.invoke(mc.keyboardHandler,mc.getWindow().getWindow(),256,0,0,0);}
    private ServerPlayer actor(){var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());require(p!=null&&p.isAlive(),"Missing living photo actor");return p;}
    private void empty(){var p=actor();require(p.getInventory().isEmpty()&&p.containerMenu==p.inventoryMenu&&p.containerMenu.getCarried().isEmpty(),"Photo baseline custody");}
    private void quiet(){require(actor().serverLevel().getEntitiesOfClass(ItemEntity.class,new AABB(7,floor,-8,16,floor+7,1)).isEmpty(),"Photo corridor items");}
    private CompletableFuture<Void> server(LanternPhysicsReview.Access action){return CompletableFuture.runAsync(()->{try{access.check();action.check();}catch(Exception e){throw new IllegalStateException(e);}},mc.getSingleplayerServer());}
    void close(){if(active==this)active=null;if(view!=null)mc.options.setCameraType(view);}
    private static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
}
