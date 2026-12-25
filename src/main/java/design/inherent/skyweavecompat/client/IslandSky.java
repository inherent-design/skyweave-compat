package design.inherent.skyweavecompat.client;

import design.inherent.skyweavecompat.climate.IslandClimate;
import design.inherent.skyweavecompat.terrain.GenerationProfile;
import design.inherent.skyweavecompat.terrain.RegionalWorld;
import design.inherent.skyweavecompat.OptionalIntegrations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;

/** A separate effects provider avoids changing the shared vanilla Overworld singleton. */
public final class IslandSky extends DimensionSpecialEffects.OverworldEffects {
    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        var key = OptionalIntegrations.loaded("skyweave") ? RegionalWorld.ISLANDS : ResourceLocation.parse(GenerationProfile.ID);
        event.register(key, new IslandSky());
    }
    @Override public float getCloudHeight() {
        var level = Minecraft.getInstance().level;
        return level != null && IslandClimate.islandEnvironment(level)
                ? RenderingPreferences.cloudHeight(super.getCloudHeight(), level.getMinBuildHeight(), level.getHeight())
                : super.getCloudHeight();
    }
}
