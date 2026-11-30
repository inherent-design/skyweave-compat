package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.input.InvMoveSneakRelease;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Minecraft.class)
abstract class InvMoveScreenExitMixin {
    @WrapMethod(method = "setScreen")
    private void screen(Screen requested, Operation<Void> original) {
        var mc = (Minecraft) (Object) this;
        var exit = InvMoveSneakRelease.before(mc);
        try { original.call(requested); }
        finally { InvMoveSneakRelease.after(mc, exit); }
    }
}
