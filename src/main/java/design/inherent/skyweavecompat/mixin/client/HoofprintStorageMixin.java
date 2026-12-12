/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hoofprint's physical-client registry is also reached by integrated-server Surveyor callbacks. */
@Pseudo
@Mixin(targets = "garden.hestia.hoofprint.HoofprintMapStorage", remap = false)
public abstract class HoofprintStorageMixin {
    @Shadow @Final @Mutable private static Map<Object, Object> INSTANCES;

    @Inject(method = "<clinit>", at = @At("TAIL"), require = 1, allow = 1)
    private static void skyweave$serializeRegistry(CallbackInfo callback) {
        // Native storage, factory, and disconnect remain the owners; install one shared monitor
        // before class initialization publishes the registry to either logical thread.
        INSTANCES = java.util.Collections.synchronizedMap(INSTANCES);
    }
}
