package design.inherent.skyweavecompat.mixin.fishing;

import com.pockyl.handson_fishing.angler.Catches;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A live fish keeps its body across release/save/recapture; no new draw or award occurs in a getter. */
@Mixin(targets = "com.pockyl.handson_fishing.tackle.LiveFish", remap = false)
abstract class HofLiveSpecimenMixin {
    @Inject(method = "itemOf", at = @At("RETURN"), cancellable = true, require = 1)
    private static void skyweave$body(Entity entity, CallbackInfoReturnable<ItemStack> ci) {
        var item = ci.getReturnValue();
        if (item.isEmpty()) return;
        var data = entity.getPersistentData(); var saved = data.getCompound(FishSpecimens.ENTITY_KEY);
        var itemSpecimen = FishSpecimens.read(item); var entitySpecimen = FishSpecimens.read(saved);
        boolean opaqueItem = FishSpecimens.hasData(item) && itemSpecimen.isEmpty();
        boolean opaqueEntity = data.contains(FishSpecimens.ENTITY_KEY) && entitySpecimen.isEmpty();
        if (opaqueItem || opaqueEntity) {
            var copy = item.copy();
            if (opaqueEntity && !opaqueItem) {
                var opaque = data.get(FishSpecimens.ENTITY_KEY).copy();
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, copy, root -> {
                    var own = root.getCompound("skyweave_compat"); own.put(FishSpecimens.KEY, opaque); root.put("skyweave_compat", own);
                });
            }
            if (com.pockyl.handson_fishing.tackle.LiveFish.letGoBefore(entity)) Catches.markAgain(copy);
            ci.setReturnValue(copy); return;
        }
        // Native SC fish and bucket releases already carry their complete item in BODY.
        // An unsupported entity snapshot stays authoritative rather than being replaced by an item guess.
        (saved.isEmpty() ? itemSpecimen : entitySpecimen)
                .filter(value -> BuiltInRegistries.ITEM.getKey(item.getItem()).toString().equals(value.species()))
                .ifPresent(value -> {
                    var copy = item.copy(); FishSpecimens.write(copy, value);
                    boolean again = Catches.again(item) || com.pockyl.handson_fishing.tackle.LiveFish.letGoBefore(entity);
                    double max = Catches.maxWeight(copy.getItem());
                    Catches.write(copy, value.challengeWeight(), max > 0 ? value.challengeWeight() / max : 0, value.giant());
                    if (again) Catches.markAgain(copy);
                    ci.setReturnValue(copy);
                });
    }
}
