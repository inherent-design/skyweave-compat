/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe;

import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import punchy.api.PunchyApi;

/** Unaccepted, stateless local FP presentation; the original item owns all input and conversion. */
final class DoughPullPreview {
    private static final String PREFIX="skyweave_compat:prototype_dough_pull/";
    private final Minecraft mc;
    private final BooleanSupplier selected;
    DoughPullPreview(Minecraft mc,BooleanSupplier selected){
        this.mc=mc;this.selected=selected;
        if(!Boolean.getBoolean("skyweave_compat.probe.doughPullOnly")||PunchyApi.version()<3)
            throw new IllegalStateException("Dough API3 trial admission missing");
        PunchyApi.driveClip(PREFIX+"main",actor->drive(actor,true));
        PunchyApi.driveClip(PREFIX+"off",actor->drive(actor,false));
        PunchyApi.offArmVisibility(PREFIX+"support",actor->{
            Boolean visible=activeDough(actor)&&mc.player.getUsedItemHand()==InteractionHand.MAIN_HAND
                    &&mc.player.getOffhandItem().isEmpty()?Boolean.TRUE:null;
            DoughPackageReview.supportVisibility(visible);return visible;
        });
        PunchyApi.drawOnArm(PREFIX+"observe",DoughPackageReview::drawnArm);
    }
    private boolean activeDough(Object actor){
        var p=mc.player;
        if(!selected.getAsBoolean()||p==null||actor!=p||!p.isAlive()||p.isSpectator()
                ||mc.screen!=null||mc.options.getCameraType()!=CameraType.FIRST_PERSON||!p.isUsingItem())return false;
        var using=p.getUseItem();var held=p.getItemInHand(p.getUsedItemHand());
        return !using.isEmpty()&&BuiltInRegistries.ITEM.getKey(using.getItem()).toString().equals("kaleidoscope_cookery:raw_dough")
                &&ItemStack.isSameItemSameComponents(using,held);
    }
    private PunchyApi.ClipRequest drive(Object actor,boolean main){
        if(!activeDough(actor))return null;
        var p=mc.player;
        var hand=main?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
        if(p.getUsedItemHand()!=hand)return null;
        boolean both=p.getItemInHand(main?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND).isEmpty();
        String clip="skyweave_dough_fp_charge"+(both?"":"_one");
        if(!PunchyApi.clipExists(clip))throw new IllegalStateException("Selected own dough trial clip missing");
        float progress=Math.min(1,(p.getTicksUsingItem()+mc.getTimer().getGameTimeDeltaPartialTick(false))/30f);
        int priority=both?PunchyApi.CLIP_TWO_HANDED:PunchyApi.CLIP_USE;
        var request=PunchyApi.ClipRequest.named(clip).hand(main).priority(priority)
                .blendIn(.12f).blendOut(.12f).followProgress(progress).holdLastFrame();
        if(both)request.bothArms();
        DoughPackageReview.requested(main,clip,progress,priority);
        return request;
    }
    void close(){PunchyApi.remove(PREFIX+"main");PunchyApi.remove(PREFIX+"off");PunchyApi.remove(PREFIX+"support");PunchyApi.remove(PREFIX+"observe");}
}
