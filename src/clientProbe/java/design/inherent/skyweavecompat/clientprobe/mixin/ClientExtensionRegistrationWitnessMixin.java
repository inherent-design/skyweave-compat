/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import design.inherent.skyweavecompat.clientprobe.ClientExtensionStartupTrace;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager", remap = false)
abstract class ClientExtensionRegistrationWitnessMixin {
    @Inject(method = "register(Ljava/lang/Object;Ljava/util/Map;[Ljava/lang/Object;)V", at = @At("HEAD"), require = 1, allow = 1)
    private static void registration(@Coerce Object extension, Map<?, ?> target, Object[] objects, CallbackInfo ci) {
        ClientExtensionStartupTrace.registration(extension, target, objects);
    }
}
