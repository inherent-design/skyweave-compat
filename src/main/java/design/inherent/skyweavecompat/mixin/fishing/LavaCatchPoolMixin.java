package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.tackle.TackleEntity;
import design.inherent.skyweavecompat.fishing.FishingPopulations;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.pockyl.handson_fishing.tackle.LavaRoll", remap = false)
public abstract class LavaCatchPoolMixin {
    @WrapOperation(method = "roll", at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;", ordinal = 2),
            require = 1, allow = 1)
    private static Object skyweave$oneLavaPool(Supplier<List<ItemStack>> nativeChoice, Operation<Object> original,
            @Local(argsOnly = true) TackleEntity tackle, @Local(name = "table") List<ItemStack> nativeFish,
            @Local(argsOnly = true, ordinal = 0) Supplier<CatchPool> tide,
            @Local(argsOnly = true, ordinal = 1) Supplier<CatchPool> starcatcher,
            @Local net.minecraft.util.RandomSource random) {
        var result = FishingPopulations.lava(tackle, nativeFish, tide.get(), starcatcher.get(), random);
        return result == null ? original.call(nativeChoice) : result;
    }
}
