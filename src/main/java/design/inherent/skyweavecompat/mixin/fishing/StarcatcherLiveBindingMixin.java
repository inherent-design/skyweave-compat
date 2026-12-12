package design.inherent.skyweavecompat.mixin.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.pockyl.handson_fishing.compat.Starcatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SC4's fish renderer and persistence read BODY. Keep its native drop policy and existing item components. */
@Mixin(targets = "com.pockyl.handson_fishing.compat.Starcatcher", remap = false)
abstract class StarcatcherLiveBindingMixin {
    @WrapOperation(method = "dress", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;setItemSlot(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V"), require = 1, allow = 1)
    private static void skyweave$nativeBodySlot(LivingEntity entity, EquipmentSlot slot, ItemStack item, Operation<Void> original) {
        original.call(entity, Starcatcher.isStandIn(entity) ? EquipmentSlot.BODY : slot, item);
    }

    @Inject(method = "wornFish", at = @At("HEAD"), cancellable = true, require = 1)
    private static void skyweave$preserveFish(Entity entity, CallbackInfoReturnable<ItemStack> ci) {
        if (!Starcatcher.isStandIn(entity) || !(entity instanceof LivingEntity living)) return;
        var item = living.getItemBySlot(EquipmentSlot.BODY);
        // Older HOF-created entities remain readable without migrating their equipment in a getter.
        if (item.isEmpty()) item = living.getItemBySlot(EquipmentSlot.CHEST);
        ci.setReturnValue(item.isEmpty() ? ItemStack.EMPTY : item.copyWithCount(1));
    }
}
