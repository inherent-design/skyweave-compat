/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Native placement owns the debit and block update; only its transient merged contents are scoped. */
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.item.SteamerItem", remap = false)
abstract class CookerySteamerItemMixin extends BlockItem {
    private CookerySteamerItemMixin(Block block, Item.Properties properties) { super(block, properties); }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        var held = context.getItemInHand();
        var originalContents = held.get(DataComponents.BLOCK_ENTITY_DATA);
        if (originalContents == null) return super.place(context);
        try {
            // The upstream merge writes both tiers to this stack before BlockItem installs the data.
            return super.place(context);
        } finally {
            // Keep the remaining containers' original contents, including Creative and failed placement.
            if (!held.isEmpty()) held.set(DataComponents.BLOCK_ENTITY_DATA, originalContents);
        }
    }

    @ModifyExpressionValue(method = "placeBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;getCount()I"), require = 1, allow = 1)
    private int skyweave$mergeOnePlacedTier(int count) {
        return count > 1 ? 1 : count;
    }
}
