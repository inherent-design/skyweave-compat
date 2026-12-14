package design.inherent.skyweavecompat.mixin.exposure;

import io.github.mortuusars.exposure.ExposureServer;
import io.github.mortuusars.exposure.world.level.storage.ExposureFrameHistory;
import io.github.mortuusars.exposure.world.level.storage.ExposureRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Selected only for the qualified optional Exposure lifecycle contract. */
@Mixin(value = ExposureServer.class, remap = false)
public interface ExposureServerAccessor {
    @Accessor("vault")
    static ExposureRepository skyweave$repository() { throw new AssertionError("Mixin accessor not applied"); }

    @Accessor("vault")
    static void skyweave$repository(ExposureRepository repository) { throw new AssertionError("Mixin accessor not applied"); }

    @Accessor("frameHistory")
    static void skyweave$frameHistory(ExposureFrameHistory history) { throw new AssertionError("Mixin accessor not applied"); }
}
