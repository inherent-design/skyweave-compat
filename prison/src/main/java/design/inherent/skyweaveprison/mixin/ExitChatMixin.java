/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweaveprison.PrisonContent;
import design.inherent.skyweaveprison.client.ExitChat;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Only closed chat uses the shorter lifetime of superseded guides and exit answers. */
@Mixin(ChatComponent.class)
abstract class ExitChatMixin {
    @Unique private final ExitChat prison$exitChat = new ExitChat();

    @ModifyExpressionValue(method = "addMessageToDisplayQueue", at = @At(value = "NEW",
            target = "net/minecraft/client/GuiMessage$Line"), require = 1, allow = 1)
    private GuiMessage.Line prison$track(GuiMessage.Line line, GuiMessage message) {
        if (PrisonContent.active()) prison$exitChat.wrapped(message, line);
        return line;
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/GuiMessage$Line;addedTime()I"), require = 1, allow = 1)
    private int prison$display(GuiMessage.Line line, Operation<Integer> original, GuiGraphics graphics,
                               int tick, int mouseX, int mouseY, boolean focused) {
        int added = original.call(line);
        return PrisonContent.active() ? prison$exitChat.displayTime(line, added, tick, focused) : added;
    }
}
