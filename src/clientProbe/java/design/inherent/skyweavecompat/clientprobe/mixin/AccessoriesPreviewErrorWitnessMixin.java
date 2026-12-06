package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientAccessoriesPreviewProbe;
import io.wispforest.accessories.api.client.AccessoryRenderer;
import io.wispforest.accessories.client.AccessoryRendererErrorCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AccessoryRendererErrorCache.class)
abstract class AccessoriesPreviewErrorWitnessMixin {
    @Inject(method = "logIfTimeAllotted", at = @At("HEAD"), require = 1)
    private static void observe(Entity entity, ItemStack item, AccessoryRenderer renderer, Throwable cause, CallbackInfo ci) {
        ClientAccessoriesPreviewProbe.error(item, cause);
    }
}
