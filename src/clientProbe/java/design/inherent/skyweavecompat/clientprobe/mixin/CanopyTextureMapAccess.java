/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.clientprobe.mixin;

import java.util.Map;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read the already registered native texture without invoking lazy texture creation. */
@Mixin(TextureManager.class)
public interface CanopyTextureMapAccess {
    @Accessor("byPath") Map<ResourceLocation,AbstractTexture> canopy$registeredTextures();
}
