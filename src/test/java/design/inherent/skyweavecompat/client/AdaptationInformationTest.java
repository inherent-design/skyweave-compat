package design.inherent.skyweavecompat.client;

import design.inherent.reform.minecraft.client.ClientEntryFacts;
import design.inherent.skyweavecompat.Feature;
import design.inherent.skyweavecompat.FeatureSelection;
import design.inherent.skyweavecompat.FeatureSettings;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdaptationInformationTest {
    @Test void informationRetainsFeatureSpecificProviderAdmission() {
        var feature = Feature.ROPE_CONNECTOR_RANGES;
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var item : Feature.values()) values.put(item, false);
        values.put(feature, true);
        var selection = FeatureSelection.select(new FeatureSettings(values),
                Map.of("create_aeronautics_throwable_rope_connector", "0.5.1", "simulated", "1.3.3"), true);
        assertTrue(selection.enabled(feature));
        var information = AdaptationInformation.dependencyFact(feature,
                "create_aeronautics_throwable_rope_connector", selection, Map.of()).value().getString();
        assertTrue(information.contains("accepts 0.4.3, 0.5.1;"), information);
        assertTrue(information.contains("installed 0.5.1"), information);
        assertFalse(information.contains("0.5.2"), information);
    }

    @Test void informationIncludesOnlyPresentConditionalProviders() {
        var feature = Feature.EFFORTLESS_HISTORY_CUSTODY;
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var item : Feature.values()) values.put(item, false);
        values.put(feature, true);
        var settings = new FeatureSettings(values);
        var without = FeatureSelection.select(settings, Map.of("effortlessbuilding", "4.2"), false);
        assertTrue(without.enabled(feature));
        assertFalse(without.dependencyDescriptions(feature).containsKey("offgrid"));
        var with = FeatureSelection.select(settings,
                Map.of("effortlessbuilding", "4.2", "offgrid", "1.0.7+1.21.1"), false);
        assertTrue(with.enabled(feature));
        var fact = AdaptationInformation.dependencyFact(feature, "offgrid", with, Map.of()).value().getString();
        assertTrue(fact.contains("installed 1.0.7+1.21.1"), fact);
        assertTrue(with.describe(feature).contains(fact), "Information and diagnostics must use the same facts");
        assertThrows(UnsupportedOperationException.class,
                () -> with.dependencyDescriptions(feature).put("extra", "not a provider"));
    }

    @Test void cachedChoicesKeepDraftSavedLoadedAndMissingDependencyDistinct() {
        var feature = Feature.BETTER_COMBAT_MINING_USE;
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var f : Feature.values()) values.put(f, false);
        values.put(feature, true);
        var loaded = new FeatureSettings(values);
        var missing = FeatureSelection.select(loaded, Map.of(), true);
        assertEquals(ClientEntryFacts.State.UNAVAILABLE,
                AdaptationInformation.startupStatus(feature, missing, loaded, Optional.of(true), Optional.of(true), false, Map.of()).orElseThrow().state());
        var unsaved = AdaptationInformation.startupStatus(feature, missing, loaded, Optional.of(false), Optional.of(true), true, Map.of()).orElseThrow();
        assertEquals(ClientEntryFacts.State.PENDING_APPLICATION, unsaved.state());
        assertTrue(unsaved.text().getString().contains("status_unsaved"));
        var saved = AdaptationInformation.startupStatus(feature, missing, loaded, Optional.of(false), Optional.of(false), false, Map.of()).orElseThrow();
        assertEquals(ClientEntryFacts.State.PENDING_APPLICATION, saved.state());
        assertTrue(saved.text().getString().contains("status_saved_pending"));
        assertFalse(saved.failure());
        assertEquals(ClientEntryFacts.State.UNKNOWN,
                AdaptationInformation.startupStatus(feature, missing, loaded, Optional.empty(), Optional.of(true), false, Map.of()).orElseThrow().state());
        values.put(feature, false);
        var off = new FeatureSettings(values);
        assertEquals(ClientEntryFacts.State.OFF,
                AdaptationInformation.startupStatus(feature, FeatureSelection.select(off, Map.of(), true), off, Optional.of(false), Optional.of(false), false, Map.of()).orElseThrow().state());
        var active = FeatureSelection.select(loaded, FeatureSelection.dependencies(feature), true);
        assertTrue(AdaptationInformation.startupStatus(feature, active, loaded, Optional.of(true), Optional.of(true), false, Map.of()).isEmpty(),
                "A running adapter must not be presented as unknown or failed");
    }
}
