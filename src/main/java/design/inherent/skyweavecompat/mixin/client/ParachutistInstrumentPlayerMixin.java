/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client;

import com.diggydwarff.parachutist.client.InstrumentHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Let the original instrument reset/sampling path admit each actual client player independently. */
@Mixin(value = InstrumentHud.class, remap = false)
public abstract class ParachutistInstrumentPlayerMixin {
    @Shadow private boolean active;
    @Unique private LocalPlayer skyweave$instrumentPlayer;

    @Inject(method = "tick(Lnet/neoforged/neoforge/client/event/ClientTickEvent$Post;)V", at = @At("HEAD"), require = 1, allow = 1)
    private void skyweave$playerLifetime(ClientTickEvent.Post event, CallbackInfo callback) {
        var player = Minecraft.getInstance().player;
        if (skyweave$instrumentPlayer != player) {
            skyweave$instrumentPlayer = player;
            active = false;
        }
    }
}
