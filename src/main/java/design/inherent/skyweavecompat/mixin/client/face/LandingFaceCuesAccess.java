/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.face;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "punchymoves.client.face.FaceCues", remap = false)
public interface LandingFaceCuesAccess {
    @Accessor("hurt") boolean skyweave$hurt();
    @Accessor("hurtTicks") float skyweave$hurtTicks();
    @Accessor("landingWeight") int skyweave$landingWeight();
    @Accessor("landingWeight") void skyweave$landingWeight(int weight);
}
