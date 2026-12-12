package design.inherent.skyweavecompat.mixin.fishing;

import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve body identity through the native bucket carrier; unknown data is copied intact, never interpreted. */
@Mixin(Bucketable.class)
interface BucketSpecimenMixin {
    @Inject(method = "saveDefaultDataToBucketTag", at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$save(Mob fish, ItemStack bucket, CallbackInfo ci) {
        var data = fish.getPersistentData();
        if (!data.contains(FishSpecimens.ENTITY_KEY)) return;
        var specimen = data.get(FishSpecimens.ENTITY_KEY).copy();
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA, bucket, tag -> {
            tag.put(FishSpecimens.ENTITY_KEY, specimen.copy());
            if (com.pockyl.handson_fishing.tackle.LiveFish.letGoBefore(fish)) tag.putBoolean("skyweave_compat_fish_released", true);
        });
        CustomData.update(DataComponents.CUSTOM_DATA, bucket, tag -> {
            var own = tag.getCompound("skyweave_compat"); own.put(FishSpecimens.KEY, specimen.copy()); tag.put("skyweave_compat", own);
        });
    }
    @Inject(method = "loadDefaultDataFromBucketTag", at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$load(Mob fish, CompoundTag tag, CallbackInfo ci) {
        if (tag.contains(FishSpecimens.ENTITY_KEY)) {
            fish.getPersistentData().put(FishSpecimens.ENTITY_KEY, tag.get(FishSpecimens.ENTITY_KEY).copy());
            if (tag.getBoolean("skyweave_compat_fish_released")) com.pockyl.handson_fishing.tackle.LiveFish.markLetGo(fish);
        }
    }
}
