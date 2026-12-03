/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.mixin.client.fwa;

import fr.madu59.fwa.rendering.AnimationRenderingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AnimationRenderingContext.class, remap = false)
public interface CauldronFrameAccess {
    @Accessor("frameCount") static long skyweave$frameCount() { throw new AssertionError("Mixin not applied"); }
}
