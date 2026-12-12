/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.NativeInputAdmission;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Reuse native modifier, context, and modified-owner priority for Exposure's mapped presses. */
@Pseudo
@Mixin(targets = "io.github.mortuusars.exposure.client.input.Key", remap = false)
interface ExposureMappedKeysMixin {
    @WrapOperation(method = "lambda$press$4(Lnet/minecraft/client/KeyMapping;IIII)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;matches(II)Z"), require = 1, allow = 1)
    private static boolean skyweave$mappedPress(KeyMapping mapping, int key, int scan, Operation<Boolean> original) {
        // Native image/album screens reuse inventory E as their UI close procedure.
        // Their own screen dispatch remains authoritative, independent of gameplay contexts.
        return original.call(mapping, key, scan)
                && (Minecraft.getInstance().screen != null || NativeInputAdmission.keyboard(mapping, key, scan));
    }
}
