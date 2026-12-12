package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimationFeatureSelectionTest {
    @Test void refreshedAmendmentsCohortRetainsExactOptOutAndPhysicalSideBoundaries() {
        for (var feature : new Feature[]{Feature.TOUCH_CAULDRONS, Feature.SUBTLE_CAULDRON_PARTICLES,
                Feature.AMENDMENTS_CAULDRON_MODELS, Feature.AMENDMENTS_DYE_HEAT,
                Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES}) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var f : Feature.values()) values.put(f, f == feature);
            if (feature == Feature.SUBTLE_CAULDRON_PARTICLES) values.put(Feature.FWA_CAULDRONS, true);
            var settings = new FeatureSettings(values);
            var current = new HashMap<>(FeatureSelection.dependencies(feature));
            assertEquals("1.21-2.3.6", current.get("amendments"));
            assertEquals("1.21.1-3.9.4", current.get("moonlight"));
            assertTrue(FeatureSelection.select(settings, current, true).enabled(feature));
            assertEquals(feature == Feature.AMENDMENTS_DYE_HEAT,
                    FeatureSelection.select(settings, current, false).enabled(feature));
            var prior = new HashMap<>(current);
            prior.put("amendments", "1.21-2.3.1"); prior.put("moonlight", "1.21.1-3.8.3");
            assertTrue(FeatureSelection.select(settings, prior, true).enabled(feature));
            for (String provider : new String[]{"amendments", "moonlight"}) {
                var missing = new HashMap<>(current); missing.remove(provider);
                assertFalse(FeatureSelection.select(settings, missing, true).enabled(feature));
                var unknown = new HashMap<>(current); unknown.put(provider, "future");
                assertUnavailable(() -> FeatureSelection.select(settings, unknown, true));
                var disabled = new EnumMap<>(values);
                disabled.put(feature, false);
                if (feature == Feature.SUBTLE_CAULDRON_PARTICLES) disabled.put(Feature.FWA_CAULDRONS, false);
                assertFalse(FeatureSelection.select(new FeatureSettings(disabled), unknown, true).enabled(feature));
            }
        }
    }

    @Test void lanternAssetsAndHookWithdrawWithEitherRequiredAdapterOrProvider() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var f : Feature.values()) values.put(f, f == Feature.LANTERN_GRIP
                || f == Feature.MOVES_OVERLAY_BONES || f == Feature.ITEM_DEFINITIONS);
        var mods = FeatureSelection.dependencies(Feature.LANTERN_GRIP);
        assertTrue(FeatureSelection.select(new FeatureSettings(values), mods, true).enabled(Feature.LANTERN_GRIP));
        assertFalse(FeatureSelection.select(new FeatureSettings(values), mods, false).enabled(Feature.LANTERN_GRIP));
        for (var dependency : new Feature[]{Feature.LANTERN_GRIP, Feature.MOVES_OVERLAY_BONES, Feature.ITEM_DEFINITIONS}) {
            var disabled = new EnumMap<>(values); disabled.put(dependency, false);
            var selected = FeatureSelection.select(new FeatureSettings(disabled), mods, true);
            assertFalse(selected.enabled(Feature.LANTERN_GRIP));
            assertFalse(selected.mixins(true).contains("client.LanternGripMixin"));
        }
        for (String provider : mods.keySet()) {
            var absent = new HashMap<>(mods); absent.remove(provider);
            assertFalse(FeatureSelection.select(new FeatureSettings(values), absent, true).enabled(Feature.LANTERN_GRIP));
        }
    }

    @Test void animationAdaptersHaveIndependentExactClientAdmissionAndOptOuts() {
        for (var feature : new Feature[]{Feature.MOVES_OVERLAY_BONES, Feature.COMBAT_ATTACK_PITCH}) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var f : Feature.values()) values.put(f, f == feature);
            var settings = new FeatureSettings(values);
            var providers = FeatureSelection.dependencies(feature);
            assertTrue(FeatureSelection.select(settings, providers, true).enabled(feature));
            assertFalse(FeatureSelection.select(settings, providers, false).enabled(feature));
            for (var provider : providers.keySet()) {
                var missing = new HashMap<>(providers); missing.remove(provider);
                assertTrue(FeatureSelection.select(settings, missing, true).mixins(true).isEmpty());
                var future = new HashMap<>(providers); future.put(provider, "future");
                assertUnavailable(() -> FeatureSelection.select(settings, future, true));
            }
            values.put(feature, false);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), Map.of("punchy_moves", "future",
                    "bettercombat", "future", "playeranimator", "future"), true).mixins(true).isEmpty());
        }
    }
}
