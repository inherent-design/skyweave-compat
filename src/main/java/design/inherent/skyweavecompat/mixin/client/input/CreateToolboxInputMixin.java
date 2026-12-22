package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import design.inherent.skyweavecompat.client.input.NativeInputAdmission;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Keep native eligibility; do not let the raw opener bypass a modified binding's priority. */
@Mixin(targets = "com.simibubi.create.content.equipment.toolbox.ToolboxHandlerClient", remap = false)
abstract class CreateToolboxInputMixin {
    @WrapOperation(method = "onKeyInput", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/AllKeys;doesModifierAndCodeMatch(I)Z"), require = 1, allow = 1)
    private static boolean admitted(@Coerce Object key, int code, Operation<Boolean> original) {
        return original.call(key, code)
                && NativeInputAdmission.active(((CreateKeysAccess) key).skyweave$mapping());
    }
}
