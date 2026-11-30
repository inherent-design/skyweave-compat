package design.inherent.skyweavecompat.mixin.inventory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;

/** Cookery 1.7 owns accounting/caller copying; retain slot, resident and component bounds. */
@Mixin(targets = "com.github.ysbbbbbb.kaleidoscopecookery.inventory.itemhandler.MillstoneInputHandler", remap = false)
abstract class CookeryMillstoneInputMixin {
    @WrapMethod(method = "insertItem")
    private ItemStack skyweave$insert(int slot, ItemStack stack, boolean simulate, Operation<ItemStack> original) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        var handler = (IItemHandler) (Object) this;
        if (slot != 0 || !handler.getStackInSlot(0).isEmpty()) return stack;
        int limit = Math.min(handler.getSlotLimit(0), stack.getMaxStackSize());
        if (limit <= 0) return stack;
        // The qualified native handler now reports bounded simulation and copies commit input.
        // Delegate ordinary stacks intact rather than layering the retired accounting repair.
        if (stack.getMaxStackSize() >= handler.getSlotLimit(0)) return original.call(slot, stack, simulate);
        int offered = Math.min(stack.getCount(), limit);
        if (offered <= 0) return stack;
        var remainder = original.call(slot, stack.copyWithCount(offered), simulate);
        int accepted = offered - remainder.getCount();
        return accepted == 0 ? stack : stack.copyWithCount(stack.getCount() - accepted);
    }
}
