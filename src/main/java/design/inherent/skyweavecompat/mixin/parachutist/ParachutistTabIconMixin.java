/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.diggydwarff.parachutist.Parachutist;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Pinned native lazy icon supplier; the tab keeps its original caching and identity. */
@Mixin(value = Parachutist.class, remap = false)
public abstract class ParachutistTabIconMixin {
    @ModifyReturnValue(method = "lambda$static$9()Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"), require = 1, allow = 1)
    private static ItemStack skyweave$wingsuitIcon(ItemStack original) {
        return Parachutist.WINGSUIT.get().getDefaultInstance();
    }
}
