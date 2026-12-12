/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.input.WheelSensitivitySaveScope;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Options.class)
public abstract class KiwiOptionsSaveMixin {
    @Shadow public abstract OptionInstance<Double> mouseWheelSensitivity();

    @WrapMethod(method = "save()V")
    private void skyweave$saveConfiguredWheelSensitivity(Operation<Void> original) {
        WheelSensitivitySaveScope.save(mouseWheelSensitivity(), () -> original.call());
    }
}
