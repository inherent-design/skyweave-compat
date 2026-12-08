/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.probe.mixin.canopy;
import design.inherent.skyweavecompat.probe.CanopySessionProbe;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="com.diggydwarff.parachutist.ParachuteState",remap=false)
public abstract class CanopyToggleWitness {
    @Inject(method="set",at=@At("HEAD"),require=1,allow=1)
    private static void stateWrite(ServerPlayer player, boolean value, CallbackInfo callback) { CanopySessionProbe.canopySet(player,value); }
    @Inject(method="toggle",at=@At("HEAD"),require=1,allow=1)
    private static void observe(ServerPlayer player, CallbackInfo callback) { CanopySessionProbe.toggle(player); }
}
