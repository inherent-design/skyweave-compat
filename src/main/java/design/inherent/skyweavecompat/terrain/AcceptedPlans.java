package design.inherent.skyweavecompat.terrain;

import java.util.List;
import org.sathrek.sky_archipelago.config.SkyIslandSettings;
import org.sathrek.sky_archipelago.worldgen.generator.field.model.IslandTerrainPlan;

/** Uses the provider's final plan cache after admission and effective bounds changes. */
public interface AcceptedPlans {
    int skyweave$spacing(SkyIslandSettings settings);
    List<IslandTerrainPlan> skyweave$plans(int x, int z, SkyIslandSettings settings);
}
