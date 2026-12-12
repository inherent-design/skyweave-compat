/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import punchy.api.PunchyApi;

/** Private, source-owned gesture preview through the original public API. No gameplay/clock writes. */
final class SpecialistGesturePreview {
    private static final Set<String> PACKAGES=Set.of("create:cardboard_package_10x8","create:cardboard_package_10x12","create:cardboard_package_12x10","create:cardboard_package_12x12");
    private static final String PREFIX="skyweave_compat:prototype_specialist/";
    private final Minecraft mc;
    private final BooleanSupplier selected;
    private final boolean nativePackageThrow=Boolean.getBoolean("skyweave_compat.probe.doughPackageNativeThrow");
    private final HandDriver main=new HandDriver(true),off=new HandDriver(false);
    SpecialistGesturePreview(Minecraft mc,BooleanSupplier selected){
        this.mc=mc;this.selected=selected;
        if(!Boolean.getBoolean("skyweave_compat.probe.doughPackage")||PunchyApi.version()<3)throw new IllegalStateException("Private API3 gesture preview admission missing");
        PunchyApi.driveClip(PREFIX+"main",main::drive);PunchyApi.driveClip(PREFIX+"off",off::drive);
        if(nativePackageThrow)PunchyApi.itemRole(PREFIX+"role",(candidate,role)->selected.getAsBoolean()&&role.equals("thrown_charge")&&candidate instanceof ItemStack stack&&PACKAGES.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())?Boolean.TRUE:null);
    }
    private final class HandDriver {
        final boolean main;
        ItemStack owner=ItemStack.EMPTY;
        Level world;
        int slot=-1,releaseTick=-1;
        boolean wasUsing;
        String kind;
        HandDriver(boolean main){this.main=main;}
        PunchyApi.ClipRequest drive(Object candidate){
            if(!selected.getAsBoolean()||candidate!=mc.player||!(candidate instanceof LocalPlayer p)||mc.screen!=null||mc.options.getCameraType()!=CameraType.FIRST_PERSON){reset();return null;}
            var hand=main?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
            var stack=p.getItemInHand(hand);var other=p.getItemInHand(main?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND);
            boolean using=p.isUsingItem()&&p.getUsedItemHand()==hand;
            String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();String current=id.equals("kaleidoscope_cookery:raw_dough")?"dough":PACKAGES.contains(id)?"package":null;
            if(nativePackageThrow&&"package".equals(current)){reset();return null;}
            float partial=mc.getTimer().getGameTimeDeltaPartialTick(false);
            if(using&&current!=null){
                owner=stack.copy();world=p.level();slot=p.getInventory().selected;wasUsing=true;releaseTick=-1;kind=current;
                return request("skyweave_"+kind+"_fp_charge",Math.min(1,(p.getTicksUsingItem()+partial)/(kind.equals("dough")?40f:20f)),other.isEmpty());
            }
            if(wasUsing){wasUsing=false;releaseTick=p.tickCount;}
            if(releaseTick>=0&&world==p.level()&&slot==p.getInventory().selected&&(stack.isEmpty()||ItemStack.isSameItemSameComponents(stack,owner))&&p.tickCount-releaseTick<=5){
                return request("skyweave_"+kind+"_fp_release",Math.min(1,(p.tickCount-releaseTick+partial)/5f),other.isEmpty());
            }
            reset();
            if(current!=null&&current.equals("package")&&!p.isUsingItem())return request("skyweave_package_fp_carry",0,other.isEmpty()).loop();
            return null;
        }
        PunchyApi.ClipRequest request(String name,float progress,boolean both){
            String clip=name+(both?"":"_one");if(!PunchyApi.clipExists(clip))throw new IllegalStateException("Selected own preview clip unavailable: "+clip);
            // Registration ordering (PRIORITY_*) and native clip arbitration (CLIP_*) are separate APIs.
            int priority=name.endsWith("_carry")?PunchyApi.CLIP_VARIATION:both?PunchyApi.CLIP_TWO_HANDED:PunchyApi.CLIP_USE;
            var request=PunchyApi.ClipRequest.named(clip).hand(main).priority(priority).blendIn(.12f).blendOut(.12f).followProgress(progress);
            if(name.endsWith("_charge"))request.holdLastFrame();
            if(both)request.bothArms();DoughPackageReview.requested(main,clip,progress,priority);return request;
        }
        void reset(){owner=ItemStack.EMPTY;world=null;slot=-1;releaseTick=-1;wasUsing=false;kind=null;}
    }
    void close(){PunchyApi.remove(PREFIX+"main");PunchyApi.remove(PREFIX+"off");PunchyApi.remove(PREFIX+"role");main.reset();off.reset();}
}
