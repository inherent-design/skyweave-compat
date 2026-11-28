/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.client.ParachutistClient;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Retire only the canopy binding; leave native roll registration and the tick handler intact. */
@Mixin(value = ParachutistClient.class, remap = false)
public abstract class ParachutistControlsMixin {
    @WrapOperation(method = "keys", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/event/RegisterKeyMappingsEvent;register(Lnet/minecraft/client/KeyMapping;)V"),
            require = 3, allow = 3)
    private void skyweave$onlyWingControls(RegisterKeyMappingsEvent event, KeyMapping key, Operation<Void> original) {
        if (key.getName().equals("key.parachutist.toggle")) {
            key.setKey(InputConstants.UNKNOWN);
            key.setDown(false);
            KeyMapping.resetMapping();
        } else original.call(event, key);
    }
}
