package design.inherent.skyweavecompat.mixin.fishing;

import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.tackle.CatchRoll;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import design.inherent.skyweavecompat.fishing.FishingPopulations;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = CatchRoll.class, remap = false)
public abstract class CommonCatchPoolMixin {
    private static final String ROLL = "roll(Lcom/pockyl/handson_fishing/tackle/TackleEntity;Lcom/pockyl/handson_fishing/tackle/CatchRoll$Pools;)Ljava/util/List;";

    @Redirect(method = ROLL, at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/compat/Tide;reroll(Ljava/util/List;Ljava/util/function/Supplier;Lnet/minecraft/util/RandomSource;)Ljava/util/List;"), require = 1, allow = 1)
    private static List<ItemStack> skyweave$oneWaterPool(List<ItemStack> loot, Supplier<CatchPool> tide, RandomSource random,
            TackleEntity tackle, @Coerce Object pools) {
        if (!FishingPopulations.waterBudget(loot))
            return com.pockyl.handson_fishing.compat.Tide.reroll(loot, tide, random);
        var context = (CatchPoolsAccess)pools;
        var result = FishingPopulations.water(tackle, loot, tide.get(), context.skyweave$starcatcher().get(), random);
        return result == null ? com.pockyl.handson_fishing.compat.Tide.reroll(loot, tide, random) : result;
    }

    @Redirect(method = ROLL, at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/compat/Starcatcher;reroll(Ljava/util/List;Ljava/util/function/Supplier;Lnet/minecraft/util/RandomSource;)Ljava/util/List;"), require = 1, allow = 1)
    private static List<ItemStack> skyweave$doNotRerollUnifiedCatch(List<ItemStack> loot, Supplier<CatchPool> starcatcher,
            RandomSource random) {
        return loot instanceof FishingPopulations.UnifiedLoot ? loot
                : com.pockyl.handson_fishing.compat.Starcatcher.reroll(loot, starcatcher, random);
    }

    @Redirect(method = ROLL, at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/compat/CatchPool;pick(Lnet/minecraft/util/RandomSource;)Lnet/minecraft/world/item/ItemStack;"), require = 1, allow = 1)
    private static ItemStack skyweave$oneAirPool(CatchPool nativeChoice, RandomSource random,
            TackleEntity tackle, @Coerce Object pools) {
        var context = (CatchPoolsAccess)pools;
        var result = FishingPopulations.air(tackle, context.skyweave$tideVoid().get(), context.skyweave$starcatcher().get(), random);
        return result == null ? nativeChoice.pick(random) : result;
    }
}
