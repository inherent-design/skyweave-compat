package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.pockyl.handson_fishing.compat.LandedCatch;
import com.wdiscute.starcatcher.data.CaughtFishInfo;
import com.wdiscute.starcatcher.fish.Rarity;
import design.inherent.skyweavecompat.fishing.PhysicalMeasurements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Change only physical fields before native bucket copying. The original grade and rarity remain untouched. */
@Mixin(targets = "com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge", remap = false)
abstract class StarcatcherPhysicalMeasurementsMixin {
    @WrapMethod(method = "landed")
    private static LandedCatch skyweave$landingScope(ServerPlayer player, ItemStack rod, ItemStack fish, Vec3 at,
            int ticks, boolean perfect, boolean first, Operation<LandedCatch> original) {
        PhysicalMeasurements.prepare(player, fish);
        try { return original.call(player, rod, fish, at, ticks, perfect, first); }
        finally { PhysicalMeasurements.finish(fish); }
    }

    @WrapOperation(method = "landed", at = @At(value = "NEW", target = "(FFFLcom/wdiscute/starcatcher/fish/Rarity;)Lcom/wdiscute/starcatcher/data/CaughtFishInfo;"), require = 1, allow = 1)
    private static CaughtFishInfo skyweave$physicalFields(float size, float mass, float grade, Rarity rarity,
            Operation<CaughtFishInfo> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish) {
        var prepared = PhysicalMeasurements.pending(fish);
        if (prepared == null) return original.call(size, mass, grade, rarity);
        var estimate = prepared.estimate();
        var result = original.call((float) estimate.sizeCm(), (float) estimate.massGrams(), grade, rarity);
        PhysicalMeasurements.mark(fish, prepared);return result;
    }

    // Native unweighed catches skip the component constructor but still reach this normal-fish ledger.
    // Reuse its original grade/golden decision; do not assign a synthetic handling weight or reroll.
    @WrapOperation(method = "landed", at = @At(value = "INVOKE", target = "Lcom/wdiscute/starcatcher/data/FishCaughtCounter;awardFishCaughtCounter(Lcom/wdiscute/starcatcher/fish/FishProperties;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/world/entity/player/Player;IFZZZZ)V", ordinal = 1), require = 1, allow = 1)
    private static void skyweave$masslessMetadata(com.wdiscute.starcatcher.fish.FishProperties profile,
            net.minecraft.resources.ResourceLocation key, net.minecraft.world.entity.player.Player player,
            int ticks, float grade, boolean perfect, boolean caught, boolean golden, boolean update,
            Operation<Void> original, @Local(argsOnly = true, ordinal = 1) ItemStack fish) {
        var prepared = PhysicalMeasurements.pending(fish);
        if (prepared != null && prepared.estimate().massGrams() == 0
                && com.pockyl.handson_fishing.angler.Catches.weight(fish) <= 0
                && profile.catchInfo().fishEntryType() == com.wdiscute.starcatcher.fish.CatchInfo.FishEntryType.FISH
                && profile.hasGuideEntry() && com.wdiscute.starcatcher.SCConfig.SAVE_DATA_TO_ITEMS.get()
                && !com.wdiscute.starcatcher.registry.SCDataComponents.has(fish,
                        com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO)) {
            com.wdiscute.starcatcher.registry.SCDataComponents.set(fish,
                    com.wdiscute.starcatcher.registry.SCDataComponents.CAUGHT_FISH_INFO,
                    new CaughtFishInfo((float) prepared.estimate().sizeCm(), 0, grade, golden ? Rarity.GOLDEN : profile.rarity()));
            PhysicalMeasurements.mark(fish, prepared);
        }
        original.call(profile, key, player, ticks, grade, perfect, caught, golden, update);
    }

}
