/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import com.diggydwarff.parachutist.WingsuitState;
import com.google.gson.*;
import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import top.theillusivec4.curios.api.CuriosApi;

/** Native local layer consumers plus resource reload; generated cape is explicit fixture input. */
final class WingsuitPresentationLayers {
    private final Minecraft mc=Minecraft.getInstance();
    private final Path root;
    private final JsonObject report;
    private final java.util.function.Supplier<AbstractClientPlayer> watched;
    private final JsonArray rows=new JsonArray();
    private final Map<String,Integer> counts=new TreeMap<>();
    private final Set<Object> wingOwners=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Object> beforeReloadOwners=Collections.newSetFromMap(new IdentityHashMap<>());
    private ResourceLocation cape;
    private CompletableFuture<Void> reload;
    private int epoch,afterReloadWings;
    private boolean capturePending,captured,newPostReloadOwner;

    WingsuitPresentationLayers(Path root,JsonObject report) {
        this(root,report,()->Minecraft.getInstance().player);
    }
    WingsuitPresentationLayers(Path root,JsonObject report,java.util.function.Supplier<AbstractClientPlayer> watched) {
        this.root=root;this.report=report;
        this.watched=watched;
        report.add("nativeEquipmentLayerDraws",rows);
        report.addProperty("equipmentLayerScope","Actual local armor/backpack/cape consumers with Body wingsuit, original flight input and native profile model. Generated checker cape changes only cape texture input; no pose/matrix replacement. Original resource reload/new wingsuit layer owner; no tracked player or shader acceptance.");
    }
    ResourceLocation cape(UUID actor){var target=watched.get();return target!=null && target.getUUID().equals(actor)?cape:null;}
    void tick() {
        if(cape==null) {
            var image=new com.mojang.blaze3d.platform.NativeImage(64,32,false);
            for(int x=0;x<64;x++)for(int y=0;y<32;y++)image.setPixelRGBA(x,y,((x/4+y/4)&1)==0?0xff4a40f0:0xffe8e8e8);
            cape=mc.getTextureManager().register("skyweave_wingsuit_fixture_cape",new net.minecraft.client.renderer.texture.DynamicTexture(image));
            report.addProperty("generatedCapeFixture",cape.toString());
        }
    }
    void owner(Object owner,AbstractClientPlayer actor) {
        if(actor==watched.get() && !WingsuitState.equipped(actor).isEmpty()){wingOwners.add(owner);if(epoch==1 && !beforeReloadOwners.contains(owner))newPostReloadOwner=true;}
    }
    void wing(AbstractClientPlayer actor) {if(epoch==1 && actor==watched.get() && !WingsuitState.equipped(actor).isEmpty())afterReloadWings++;}
    void draw(String kind,LivingEntity actor,PoseStack pose) {
        var player=watched.get();if(player==null || actor!=player || mc.screen!=null || mc.getOverlay()!=null || WingsuitState.equipped(player).isEmpty())return;
        try {
            var marker=report.getAsJsonObject("marker");
            check(player.getSkin().model().name().equals(marker.get("expectedPresentationSkin").getAsString()),"Actual native skin model differs from requested profile");
            var chest=BuiltInRegistries.ITEM.getKey(player.getItemBySlot(EquipmentSlot.CHEST).getItem()).toString();
            var back=CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("back").orElseThrow().getStacks().getStackInSlot(0);
            check(chest.equals("minecraft:iron_chestplate") && BuiltInRegistries.ITEM.getKey(back.getItem()).toString().equals("travelersbackpack:standard"),"Native layer equipment differs");
            float[] matrix=new float[16];pose.last().pose().get(matrix);for(float f:matrix)check(Float.isFinite(f),"Nonfinite native equipment layer matrix");
            String state=WingsuitState.flying(player)?"flight":"stowed",key=epoch+":"+kind+":"+state;
            int count=counts.merge(key,1,Integer::sum);
            if(rows.size()<512 && (count<=4 || player.tickCount%10==0)) {
                var row=new JsonObject();row.addProperty("kind",kind);row.addProperty("epoch",epoch);row.addProperty("state",state);row.addProperty("actorTick",player.tickCount);
                row.addProperty("actor",player.getUUID().toString());row.addProperty("skin",player.getSkin().model().name());row.addProperty("chest",chest);row.addProperty("back",BuiltInRegistries.ITEM.getKey(back.getItem()).toString());
                var values=new JsonArray();for(float f:matrix)values.add(f);row.add("matrix",values);rows.add(row);
            }
        }catch(Throwable failure){report.addProperty("wingsuitPresentationError",failure.toString());}
    }
    boolean finishReady() {
        if(reload==null) {
            for(String kind:List.of("armor","backpack","cape"))for(String state:List.of("stowed","flight"))check(counts.getOrDefault("0:"+kind+":"+state,0)>3,"Missing actual pre-reload "+kind+" "+state+" geometry");
            report.add("equipmentLayerCountsBeforeReload",new Gson().toJsonTree(counts));
            beforeReloadOwners.addAll(wingOwners);
            reload=mc.reloadResourcePacks();return false;
        }
        if(!reload.isDone())return false;reload.join();
        if(epoch==0){epoch=1;report.addProperty("nativeEquipmentReloadCompleted",true);return false;}
        if(afterReloadWings<10)return false;
        check(wingOwners.size()>=2 && newPostReloadOwner,"Native reload did not replace observed wingsuit layer owner");
        for(String kind:List.of("armor","backpack","cape"))check(counts.getOrDefault("1:"+kind+":stowed",0)>3,"Missing actual post-reload "+kind+" geometry");
        if(!capturePending && !captured) {
            capturePending=true;Screenshot.grab(root.toFile(),"wingsuit-equipment-reloaded.png",mc.getMainRenderTarget(),message->mc.execute(()->{captured=Files.isRegularFile(root.resolve("screenshots/wingsuit-equipment-reloaded.png"));capturePending=false;}));return false;
        }
        if(capturePending)return false;check(captured,"Reloaded equipment capture missing");return true;
    }
    void complete() {
        report.add("nativeEquipmentLayerCounts",new Gson().toJsonTree(counts));report.addProperty("nativeWingsuitLayerOwnerCount",wingOwners.size());report.addProperty("nativeEquipmentLayersPassed",true);
        if(cape!=null)mc.getTextureManager().release(cape);cape=null;
    }
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
