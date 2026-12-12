/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.input;

import design.inherent.skyweavecompat.client.input.WheelSensitivitySaveScope;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Wrap the complete getter, including Kiwi's cancellable HEAD return. */
@Mixin(value = OptionInstance.class, priority = 900)
public abstract class KiwiWheelSensitivitySaveMixin<T> {
    @Shadow T value;

    @WrapMethod(method = "get()Ljava/lang/Object;")
    private T skyweave$saveStoredWheelSensitivity(Operation<T> original) {
        if (WheelSensitivitySaveScope.active(this)) return value;
        return original.call();
    }
}
