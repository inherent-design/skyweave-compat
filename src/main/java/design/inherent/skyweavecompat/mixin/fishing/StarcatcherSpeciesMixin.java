package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.wdiscute.starcatcher.fish.CatchInfo;
import com.wdiscute.starcatcher.fish.FishProperties;
import com.wdiscute.starcatcher.fish.Rarity;
import net.minecraft.core.Registry;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Broaden this bridge's species test, without changing global tags or its measured weight table. */
@Mixin(targets = "com.pockyl.handson_fishing.compat.starcatcher.StarcatcherBridge", remap = false)
public abstract class StarcatcherSpeciesMixin {
    @Shadow private static Registry<FishProperties> registry() { throw new AssertionError(); }

    @ModifyExpressionValue(method = "weights", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"), require = 1, allow = 1)
    private static boolean skyweave$recognizeDeclaredSpecies(boolean original, @Local(argsOnly = true) Item kind) {
        if (original) return true;
        var species = registry();
        if (species == null) return false;
        for (var fish : species) {
            if (fish.catchInfo().fishEntryType() == CatchInfo.FishEntryType.FISH
                    && fish.rarity() != Rarity.TRASH && !fish.catchInfo().alwaysSpawnEntity()
                    && fish.catchInfo().fish().toItem() == kind) return true;
        }
        return false;
    }
}
