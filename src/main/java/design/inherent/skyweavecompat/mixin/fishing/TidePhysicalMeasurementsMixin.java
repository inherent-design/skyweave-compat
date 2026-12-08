package design.inherent.skyweavecompat.mixin.fishing;

import com.li64.tide.data.ItemDataKey;
import com.li64.tide.data.item.TideItemData;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.fishing.PhysicalMeasurements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.pockyl.handson_fishing.compat.tide.TideBridge", remap = false)
abstract class TidePhysicalMeasurementsMixin {
    @Inject(method = "landed", at = @At("HEAD"), require = 1, allow = 1)
    private static void skyweave$keepFactoryMeasurement(ServerPlayer player, ItemStack fish, CallbackInfo callback) {
        PhysicalMeasurements.prepare(player, fish);
    }
    @WrapOperation(method = "landed", at = @At(value = "INVOKE",
            target = "Lcom/li64/tide/data/ItemDataKey;set(Lnet/minecraft/world/item/ItemStack;Ljava/lang/Object;)V"), require = 1, allow = 1)
    private static void skyweave$physicalJournalSize(ItemDataKey<?> key, ItemStack fish, Object value, Operation<Void> original) {
        var prepared = PhysicalMeasurements.pending(fish);
        original.call(key, fish, key == TideItemData.FISH_LENGTH && prepared != null ? prepared.estimate().sizeCm() : value);
    }
}
