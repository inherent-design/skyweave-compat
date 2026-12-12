package design.inherent.skyweavecompat.mixin.fishing;

import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.registry.SCDataComponents;
import design.inherent.skyweavecompat.fishing.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native yield/knife/bones remain; an actual remainder carries a proportional mass and explicit parent lineage. */
@Mixin(targets = "com.pockyl.handson_fishing.angler.Fillets", remap = false)
abstract class HofPortionSpecimenMixin {
    @Inject(method = "rest", at = @At("RETURN"), require = 1, allow = 1)
    private static void skyweave$remainder(ItemStack source, int left, int before, CallbackInfoReturnable<ItemStack> ci) {
        var rest = ci.getReturnValue();
        if (rest == null || rest.isEmpty() || left <= 0 || before <= 0 || left >= before) return;
        FishSpecimens.read(source).ifPresent(value -> {
            var portion = new FishSpecimen(java.util.UUID.randomUUID(), value.species(), value.model(), value.profileHash(),
                    value.lengthCm(), value.massGrams() * left / before, value.referenceRank(), value.challengeWeight(),
                    value.challengePower(), value.rewardGrade(), value.giant(), value.baseRarity(), value.golden(), "processed-remainder", value.giantStartRank());
            FishSpecimens.write(rest, portion);
            CustomData.update(DataComponents.CUSTOM_DATA, rest, root -> {
                var own = root.getCompound("skyweave_compat"); var data = own.getCompound(FishSpecimens.KEY);
                data.putUUID("parent", value.id()); data.putInt("portionsLeft", left); data.putInt("portionsBefore", before);
                own.put(FishSpecimens.KEY, data); root.put("skyweave_compat", own);
            });
            if (SCDataComponents.has(rest, SCDataComponents.CAUGHT_FISH_INFO)) {
                var old = SCDataComponents.get(rest, SCDataComponents.CAUGHT_FISH_INFO);
                SCDataComponents.set(rest, SCDataComponents.CAUGHT_FISH_INFO,
                        new CaughtFishInfo(old.size(), (float) portion.massGrams(), old.percentile(), old.rarity()));
            }
        });
    }
}
