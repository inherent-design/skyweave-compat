package design.inherent.skyweavecompat.mixin.client.fwa;

import net.mehvahdjukaar.amendments.client.model.CauldronBakedModel;
import net.minecraft.client.resources.model.BakedModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exact native semantic vessel boundary; no texture-name classification. */
@Mixin(value = CauldronBakedModel.class, remap = false)
public interface CauldronModelAccess {
    @Accessor("cauldron") BakedModel skyweave$vessel();
    @Accessor("hasTranslucent") boolean skyweave$translucent();
}
