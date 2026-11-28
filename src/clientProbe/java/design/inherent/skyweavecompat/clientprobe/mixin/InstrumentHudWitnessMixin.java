/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import com.diggydwarff.parachutist.client.InstrumentHud;
import design.inherent.skyweavecompat.clientprobe.ClientInstrumentJourney;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InstrumentHud.class)
public abstract class InstrumentHudWitnessMixin {
    @Shadow private ClientLevel lastLevel;
    @Shadow private double lastY,groundY,descent;
    @Shadow private int nextSample;
    @Shadow private boolean active;
    @Inject(method="tick",at=@At("HEAD"),require=1)
    private void skyweave$before(ClientTickEvent.Post event,CallbackInfo callback){ClientInstrumentJourney.observe(this,false,active,lastLevel,lastY,groundY,descent,nextSample);}
    @Inject(method="tick",at=@At("RETURN"),require=1)
    private void skyweave$after(ClientTickEvent.Post event,CallbackInfo callback){ClientInstrumentJourney.observe(this,true,active,lastLevel,lastY,groundY,descent,nextSample);}
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientLevel;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"),require=1)
    private net.minecraft.world.phys.BlockHitResult skyweave$query(ClientLevel level,net.minecraft.world.level.ClipContext context,Operation<net.minecraft.world.phys.BlockHitResult> original){
        var hit=original.call(level,context);ClientInstrumentJourney.queried(level,context,hit);return hit;
    }
}
