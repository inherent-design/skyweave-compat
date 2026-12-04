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
