/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import design.inherent.skyweavecompat.parachutist.RopeFlight;
import design.inherent.skyweavecompat.parachutist.RopeMovement;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerPlayer.class)
public abstract class WingsuitRopeStateMixin implements RopeFlight.Owner, RopeMovement {
    @Unique private RopeFlight.State skyweave$ropeFlight;
    @Override public RopeFlight.State skyweave$ropeFlight() { return skyweave$ropeFlight; }
    @Override public void skyweave$ropeFlight(RopeFlight.State value) { skyweave$ropeFlight = value; }
    @Override public boolean skyweave$ropeMovementActive() { return RopeFlight.blocked((ServerPlayer)(Object)this); }
}
