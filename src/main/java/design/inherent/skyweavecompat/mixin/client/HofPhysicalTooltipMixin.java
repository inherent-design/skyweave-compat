package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.PhysicalFishTooltips;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.pockyl.handson_fishing.client.FishLook", remap = false)
abstract class HofPhysicalTooltipMixin {
    @WrapOperation(method = "onTooltip", at = @At(value = "INVOKE",
            target = "Lcom/pockyl/handson_fishing/compat/Starcatcher;showsWeight(Lnet/minecraft/world/item/ItemStack;)Z"), require = 1, allow = 1)
    private static boolean skyweave$keepHandlingWeight(ItemStack fish, Operation<Boolean> original) {
        return FishSpecimens.read(fish).isPresent() || original.call(fish) && !PhysicalFishTooltips.measured(fish);
    }
    @WrapOperation(method = "onTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;translatable(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"), require = 1)
    private static MutableComponent skyweave$handlingLabel(String key, Object[] args, Operation<MutableComponent> original) {
        return original.call(key.equals("tooltip.handson_fishing.weight") ? "skyweave_compat.fishing.handling_weight" : key, args);
    }
}
