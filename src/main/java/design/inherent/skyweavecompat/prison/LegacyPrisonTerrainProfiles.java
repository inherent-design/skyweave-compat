package design.inherent.skyweavecompat.prison;

import design.inherent.skyweaveprison.PrisonHooks;
import design.inherent.skyweavecompat.terrain.GeologicalGenerator;
import design.inherent.skyweavecompat.terrain.GenerationGuard;

/** Reuse the verified generation authority; raw native codecs omit Compat's geological policies. */
public final class LegacyPrisonTerrainProfiles {
    private LegacyPrisonTerrainProfiles() {}
    public static void register() {
        PrisonHooks.additionalProfile=level->level.getChunkSource().getGenerator() instanceof GeologicalGenerator generator&&generator.skyweave$isEnabled()
                ? GenerationGuard.fingerprint(level) : "";
    }
}
