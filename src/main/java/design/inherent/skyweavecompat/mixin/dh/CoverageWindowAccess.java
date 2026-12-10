package design.inherent.skyweavecompat.mixin.dh;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Selected from metadata only for DH's cropped-storage family; absent on 3.4.0. */
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource", remap = false)
public interface CoverageWindowAccess {
    @Accessor("minX") int skyweave$minX();
    @Accessor("maxX") int skyweave$maxX();
    @Accessor("minZ") int skyweave$minZ();
    @Accessor("maxZ") int skyweave$maxZ();
}
