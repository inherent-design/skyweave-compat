package design.inherent.skyweavecompat.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.fishing.FishSpecimens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Leave the original action-bar lane available for HOF records, XP, and hints. */
@Mixin(targets = "com.wdiscute.starcatcher.guide.FishCaughtLayer", remap = false)
abstract class StarcatcherCatchLayoutMixin {
    @Shadow public static ItemStack fish;

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;guiHeight()I"), require = 1, allow = 1)
    private int skyweave$leaveActionBarRoom(GuiGraphics graphics, Operation<Integer> original) {
        int height = original.call(graphics);
        return FishSpecimens.read(fish).isPresent() ? height - 2 * Minecraft.getInstance().font.lineHeight : height;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/wdiscute/utils/ScreenUtils;centeredText(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V", ordinal = 1), require = 1, allow = 1)
    private void skyweave$readableMeasurements(GuiGraphics graphics, Font font, Component text, int x, int y,
            int color, boolean shadow, Operation<Void> original) {
        if (FishSpecimens.read(fish).isPresent()) { color = (color & 0xff000000) | 0xffffff; shadow = true; }
        original.call(graphics, font, text, x, y, color, shadow);
    }
}
