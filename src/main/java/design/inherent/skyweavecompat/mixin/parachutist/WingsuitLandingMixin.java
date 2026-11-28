/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.parachutist;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.parachutist.WingsuitLanding;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerPlayer.class)
public abstract class WingsuitLandingMixin implements WingsuitLanding.Owner {
    @Unique private WingsuitLanding.Episode skyweave$episode;
    @Unique private boolean skyweave$predictingPosition;
    @Override public WingsuitLanding.Episode skyweave$flightEpisode() { return skyweave$episode; }
    @Override public void skyweave$flightEpisode(WingsuitLanding.Episode value) { skyweave$episode = value; }
    @Override public boolean skyweave$predictingPosition() { return skyweave$predictingPosition; }
    @Override public void skyweave$predictingPosition(boolean value) { skyweave$predictingPosition = value; }

    @WrapMethod(method = "doCheckFallDamage", require = 1, allow = 1)
    private void skyweave$originalLanding(double x, double y, double z, boolean grounded, Operation<Void> original) {
        var player = (ServerPlayer)(Object)this;
        var episode = WingsuitLanding.beginLanding(player, grounded);
        try { original.call(x, y, z, grounded); }
        finally { WingsuitLanding.endLanding(player, grounded, episode); }
    }
}
