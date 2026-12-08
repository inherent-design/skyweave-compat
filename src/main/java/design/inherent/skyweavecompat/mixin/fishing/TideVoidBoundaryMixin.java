package design.inherent.skyweavecompat.mixin.fishing;

import com.li64.tide.data.fishing.mediums.FishingMedium;
import com.pockyl.handson_fishing.compat.CatchPool;
import com.pockyl.handson_fishing.compat.TideExtras;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ask Tide's own configured surface; other providers retain their sky-fishing rules. */
@Mixin(targets = "com.pockyl.handson_fishing.compat.tide.TideBridge", remap = false)
abstract class TideVoidBoundaryMixin {
    @Inject(method = "pool(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/item/ItemStack;ILjava/util/function/Predicate;Lnet/minecraft/util/RandomSource;Ljava/lang/String;Ljava/util/function/BooleanSupplier;)Lcom/pockyl/handson_fishing/compat/CatchPool;",
            at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$voidFish(ServerLevel level, Vec3 at, ItemStack rod, int luck, Predicate<Item> takes,
            RandomSource random, String medium, BooleanSupplier open, CallbackInfoReturnable<CatchPool> result) {
        if (skyweave$outsideVoid(level, at, medium)) result.setReturnValue(CatchPool.NONE);
    }

    @Inject(method = "first", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void skyweave$voidExtras(ServerLevel level, Vec3 at, ItemStack rod, ItemStack bait, int luck,
            String medium, BooleanSupplier open, RandomSource random,
            Function<ResourceKey<LootTable>, java.util.List<ItemStack>> table, CallbackInfoReturnable<TideExtras> result) {
        if (skyweave$outsideVoid(level, at, medium)) result.setReturnValue(TideExtras.NONE);
    }

    @Unique private static boolean skyweave$outsideVoid(ServerLevel level, Vec3 at, String medium) {
        // Tide's canFishIn requires positive depth, including at an absolute or
        // dimension-relative configured boundary. Do not approximate by world bottom.
        return medium.equals("void") && at.y() >= FishingMedium.VOID.getVoidSurface(level);
    }
}
