package design.inherent.skyweavecompat.mixin.dh;

import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.seibel.distanthorizons.core.render.RenderBufferHandler", remap = false)
public interface CoverageRenderDefinitionAccess {
    @Accessor("currentRenderDefinition") AbstractDhApiRenderDefinition skyweave$definition();
}
