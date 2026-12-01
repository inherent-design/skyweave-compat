/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.inventory;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.common.CommonHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native rollback restores the server stack; publish it to retire the client's predicted debit. */
@Mixin(value = CommonHooks.class, remap = false)
abstract class CookerySteamerPlacementSyncMixin {
    @Inject(method = "onPlaceItemIntoWorld", at = @At("RETURN"), require = 1)
    private static void skyweave$publishRefusedSteamer(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (callback.getReturnValue() != InteractionResult.FAIL || !(context.getPlayer() instanceof ServerPlayer player)) return;
        var held = context.getItemInHand();
        if (held != player.getItemInHand(context.getHand()) || !held.has(DataComponents.BLOCK_ENTITY_DATA)) return;
        var id = BuiltInRegistries.ITEM.getKey(held.getItem());
        if (!id.getNamespace().equals("kaleidoscope_cookery") || !id.getPath().equals("steamer")) return;
        // Preserve the authoritative native rollback and unrelated inventory; do not replace stacks.
        player.inventoryMenu.broadcastFullState();
    }
}
