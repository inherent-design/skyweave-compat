/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnimationAdmissionPolicyTest {
    private static final List<Feature> UNITS = List.of(Feature.AMENDMENTS_CAULDRON_MODELS,
            Feature.FWA_CAULDRONS, Feature.FWA_JUKEBOXES, Feature.SUBTLE_CAULDRON_PARTICLES,
            Feature.TOUCH_CAULDRONS);

    @Test void privateUnitsDoNotInheritAnUnrelatedPublicApiFamily() {
        assertTrue(DependencyVersions.contract("architectury", "13.0.12").accepts("13.0.13"));
        for (var feature : UNITS) {
            var contract = FeatureSelection.dependencyContract(feature, "architectury", "13.0.12");
            assertTrue(contract.accepts("13.0.12"));
            for (var version : List.of("13.0.11", "13.0.13", "14.0.0", "13.0.12-rc.1", "13.0.12+unknown"))
                assertFalse(contract.accepts(version), feature.key + ": " + version);
        }
    }

    @Test void inactiveUnitsDoNotConstrainInstalledProviders() {
        for (var feature : UNITS) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var f : Feature.values()) values.put(f, false);
            var future = new HashMap<>(FeatureSelection.dependencies(feature));
            future.replaceAll((id, version) -> "future-unreviewed");
            assertTrue(FeatureSelection.select(new FeatureSettings(values), future, true).mixins(true).isEmpty());
            values.put(feature, true);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), future, false).mixins(false).isEmpty());
            if (feature == Feature.SUBTLE_CAULDRON_PARTICLES) {
                var selected = FeatureSelection.select(new FeatureSettings(values), future, true);
                assertEquals(FeatureSelection.InactiveKind.PREREQUISITE, selected.reasons().get(feature).kind());
                assertTrue(selected.mixins(true).isEmpty());
            }
        }
    }

    @Test void unsupportedModelLoaderExplainsTheExactContractAndOptOut() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var f : Feature.values()) values.put(f, false);
        values.put(Feature.AMENDMENTS_CAULDRON_MODELS, true);
        var installed = new HashMap<>(FeatureSelection.dependencies(Feature.AMENDMENTS_CAULDRON_MODELS));
        installed.put("amendments", "1.21-2.3.2");
        var unavailable = design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable(
                () -> FeatureSelection.select(new FeatureSettings(values), installed, true));
        assertFalse(unavailable.enabled(Feature.AMENDMENTS_CAULDRON_MODELS));
        for (var text : List.of("amendments.redstone_tweaks_cauldrons", "developed against 1.21-2.3.6",
                "installed 1.21-2.3.2")) assertTrue(unavailable.describe(Feature.AMENDMENTS_CAULDRON_MODELS).contains(text));
        assertTrue(values.get(Feature.AMENDMENTS_CAULDRON_MODELS), "saved request is not rewritten");
    }
}
