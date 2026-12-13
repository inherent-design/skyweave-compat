package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DirectSourceUpdateAdmissionTest {
    private static FeatureSettings only(Feature... enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        for (var feature : enabled) values.put(feature, true);
        return new FeatureSettings(values);
    }

    @Test void reviewedSuccessorsReachEveryDeclaredConsumer() {
        var versions = Map.of("ssrd", "2.1.1-beta", "parachutist", "1.2.0",
                "colorwheel", "1.3.3+mc1.21.1", "lambdynlights", "4.8.12+1.21.1",
                "ponder", "1.0.92+mc1.21.1", "ftblibrary", "2101.1.41", "ftbquests", "2101.1.41",
                "hmioutline", "2.3.3+mc1.21.1");
        for (var feature : Feature.values())
            for (var entry : FeatureSelection.dependencies(feature).entrySet()) {
                var successor = versions.get(entry.getKey());
                if (successor != null) assertTrue(FeatureSelection.dependencyContract(feature, entry.getKey(), entry.getValue())
                        .accepts(successor), feature.key + ": " + entry.getKey());
            }
    }

    @Test void responsiveGroundHookFollowsActualNativeCallsite() {
        var settings = only(Feature.PARACHUTIST_EQUIPMENT, Feature.PARACHUTIST_RESPONSIVE_DEPLOYMENT);
        for (boolean client : new boolean[]{false, true}) {
            var old = FeatureSelection.select(settings, Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1"), client).mixins(client);
            var current = FeatureSelection.select(settings, Map.of("parachutist", "1.2.0", "curios", "9.6.1+1.21.1"), client).mixins(client);
            assertTrue(old.contains("parachutist.ResponsiveGroundLegacyMixin"));
            assertFalse(old.contains("parachutist.ResponsiveGroundMixin"));
            assertTrue(current.contains("parachutist.ResponsiveGroundMixin"));
            assertFalse(current.contains("parachutist.ResponsiveGroundLegacyMixin"));
            assertTrue(current.contains("parachutist.ResponsiveDeploymentMixin"));
        }
    }

    @Test void upstreamProjectionHasOneOwnerAndLegacyOptOutStillWorks() {
        var settings = only(Feature.SSRD_DH_PROJECTION);
        var current = FeatureSelection.select(settings, Map.of("ssrd", "2.1.1-beta", "distanthorizons", "3.4.1"), true);
        assertFalse(current.enabled(Feature.SSRD_DH_PROJECTION));
        assertEquals(FeatureSelection.InactiveKind.EXTERNAL, current.reasons().get(Feature.SSRD_DH_PROJECTION).kind());
        assertFalse(current.mixins(true).contains("dh.SsrdProjectionMixin"));
        assertFalse(FeatureSelection.select(only(), Map.of("ssrd", "2.1.1-beta"), true).enabled(Feature.SSRD_DH_PROJECTION));
        assertFalse(FeatureSelection.select(settings, Map.of("ssrd", "2.1.1-beta"), false).enabled(Feature.SSRD_DH_PROJECTION));
    }

    @Test void stableAttemptsPreserveGameSuffixAndQualifierBoundaries() {
        for (var tuple : new String[][]{{"colorwheel", "1.3.2+mc1.21.1", "1.3.99+mc1.21.1", "1.4.0+mc1.21.1"},
                {"lambdynlights", "4.8.11+1.21.1", "4.8.99+1.21.1", "4.9.0+1.21.1"},
                {"ponder", "1.0.87+mc1.21.1", "1.0.99+mc1.21.1", "1.1.0+mc1.21.1"}}) {
            var contract = DependencyVersions.contract(tuple[0], tuple[1]);
            assertTrue(contract.accepts(tuple[2]));
            assertFalse(contract.accepts(tuple[3]));
            assertFalse(contract.accepts(tuple[2].replace("1.21.1", "1.21.2")));
            assertFalse(contract.accepts(tuple[2].replace("+", "-beta+")));
            assertFalse(contract.accepts(null));
        }
    }

    @Test void nativeFarWriterYieldsOnlyToActiveClientDistanceOwner() {
        var versions = new java.util.HashMap<>(FeatureSelection.dependencies(Feature.CONSTRUCT_DISTANCE));
        var on = only(Feature.CONSTRUCT_DISTANCE);
        assertTrue(FeatureSelection.select(on, versions, true).mixins(true).contains("client.SsrdShaderFarMixin"));
        assertFalse(FeatureSelection.select(on, versions, false).mixins(false).contains("client.SsrdShaderFarMixin"));
        assertFalse(FeatureSelection.select(only(), versions, true).mixins(true).contains("client.SsrdShaderFarMixin"));
        versions.put("ssrd", "1.8.8");
        assertFalse(FeatureSelection.select(on, versions, true).mixins(true).contains("client.SsrdShaderFarMixin"));
    }

    @Test void optionalFutureRefusalPreservesChoiceAndSelectsNoHook() {
        for (var feature : new Feature[]{Feature.SSRD_DH_PROJECTION, Feature.COLORWHEEL_SAMPLERS,
                Feature.LIGHTING_LIFECYCLE, Feature.FTB_CREATIVE_RETURN}) {
            var providers = new java.util.HashMap<>(FeatureSelection.dependencies(feature));
            String provider = switch (feature) {
                case SSRD_DH_PROJECTION -> "ssrd";
                case COLORWHEEL_SAMPLERS -> "colorwheel";
                case LIGHTING_LIFECYCLE -> "lambdynlights";
                default -> "ftblibrary";
            };
            providers.put(provider, "future");
            var requested = only(feature);
            var selection = FeatureSelection.select(requested, providers, true);
            assertTrue(requested.enabled(feature));
            assertFalse(selection.enabled(feature));
            assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, selection.reasons().get(feature).kind());
            assertTrue(selection.mixins(true).isEmpty());
            assertEquals(FeatureSelection.InactiveKind.DISABLED,
                    FeatureSelection.select(only(), providers, true).reasons().get(feature).kind());
        }
    }
}
