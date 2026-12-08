package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.pockyl.handson_fishing.compat.CatchPool;
import design.inherent.skyweavecompat.fishing.LocalCatchResolver.Budget;
import design.inherent.skyweavecompat.fishing.NativeCatch;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.pockyl.handson_fishing.compat.tide.TideBridge", remap = false)
public abstract class TideCandidatesMixin {
    @WrapOperation(method = "pool(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/item/ItemStack;ILjava/util/function/Predicate;Lnet/minecraft/util/RandomSource;Ljava/lang/String;Ljava/util/function/BooleanSupplier;)Lcom/pockyl/handson_fishing/compat/CatchPool;",
            at = @At(value = "INVOKE", target =
            "Lcom/pockyl/handson_fishing/compat/CatchPool$Builder;add(DLjava/util/function/Supplier;)Lcom/pockyl/handson_fishing/compat/CatchPool$Builder;"), require = 1, allow = 1)
    private static CatchPool.Builder skyweave$nameEligibleCatch(CatchPool.Builder builder, double weight,
            Supplier<ItemStack> factory, Operation<CatchPool.Builder> original, @Local(name = "kind") Item item) {
        return original.call(builder, weight, new NativeCatch(item, "tide", Budget.FISH, factory));
    }
}
