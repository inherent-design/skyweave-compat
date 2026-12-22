package design.inherent.skyweavecompat.terrain;

import net.minecraft.world.level.levelgen.RandomState;
import org.sathrek.sky_archipelago.worldgen.generator.field.IslandField;

public interface GeologicalGenerator {
    boolean skyweave$isEnabled();
    OreRoster skyweave$ores();
    void skyweave$bindOres(OreRoster roster);
    IslandField skyweave$field(RandomState random);
}
