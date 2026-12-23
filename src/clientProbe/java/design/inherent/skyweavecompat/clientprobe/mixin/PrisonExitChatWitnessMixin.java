/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.clientprobe.PrisonExitRows;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
abstract class PrisonExitChatWitnessMixin {
    @Inject(method="render", at=@At("HEAD"), require=1)
    private void prison$chat(GuiGraphics graphics, int tick, int x, int y, boolean focused, CallbackInfo ci) {
        PrisonExitRows.begin(tick, focused);
    }

    @WrapOperation(method="render", at=@At(value="INVOKE", target=
            "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)I"),
            require=1, allow=1)
    private int prison$draw(GuiGraphics graphics, Font font, FormattedCharSequence text, int x, int y, int color,
                            Operation<Integer> original) {
        int result = original.call(graphics,font,text,x,y,color);
        PrisonExitRows.drawn(text,color);
        return result;
    }
}
