/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pockyl.handson_fishing.angler.Catches;
import com.pockyl.handson_fishing.tackle.Catch;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Keep native level/strength gates; use the rod owner's species definition for its own fish paths. */
@Mixin(value = Catch.class, remap = false)
abstract class HofCatchSpeciesMixin {
    @WrapOperation(method = "somethingComes(Ljava/util/List;Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"), require = 2, allow = 2)
    private boolean skyweave$approachFish(ItemStack stack, TagKey<Item> tag, Operation<Boolean> original) {
        return skyweave$nativeSpecies(stack, tag, original);
    }

    @WrapOperation(method = "forLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"), require = 1, allow = 1)
    private static boolean skyweave$rerolledFish(ItemStack stack, TagKey<Item> tag, Operation<Boolean> original) {
        return skyweave$nativeSpecies(stack, tag, original);
    }

    @WrapOperation(method = "lambda$somethingComes$2", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/tags/TagKey;)Z"), require = 1, allow = 1)
    private static boolean skyweave$nearbyFish(ItemStack stack, TagKey<Item> tag, Operation<Boolean> original) {
        return skyweave$nativeSpecies(stack, tag, original);
    }

    @Unique private static boolean skyweave$nativeSpecies(ItemStack stack, TagKey<Item> tag, Operation<Boolean> original) {
        return original.call(stack, tag) || tag.equals(ItemTags.FISHES) && Catches.isFish(stack.getItem());
    }
}
