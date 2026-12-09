/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientExtensionStartupTrace;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.tterrag.registrate.builders.ItemBuilder", remap = false)
abstract class ClientExtensionDeclarationWitnessMixin {
    @Inject(method = "registerClientExtension()V", at = @At("HEAD"), require = 1, allow = 1)
    private void declaration(CallbackInfo ci) { ClientExtensionStartupTrace.declaration(this); }
}
