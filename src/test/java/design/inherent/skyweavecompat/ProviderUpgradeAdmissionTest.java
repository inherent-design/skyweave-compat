package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProviderUpgradeAdmissionTest {
    private static FeatureSettings on(Feature... features) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        for (var feature : features) values.put(feature, true);
        return new FeatureSettings(values);
    }

    @Test void selectedSablePreservesPressureWithoutAcceptingUnknownPatches() {
        var requested = on(Feature.PRESSURE);
        for (var version : java.util.List.of("2.0.6", "2.0.7"))
            assertTrue(FeatureSelection.select(requested, Map.of("sable", version, "skyweave", "0.1.0-SNAPSHOT"), false).enabled(Feature.PRESSURE));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(requested, Map.of("sable", "2.0.8", "skyweave", "0.1.0-SNAPSHOT"), false));
    }

    @Test void nativeFluidOwnerKeepsTheCompleteFramebufferLifetimeRepair() {
        var requested = on(Feature.FRAMEBUFFER, Feature.VEIL_SODIUM_NORMALS, Feature.VEIL_KEY_MODIFIERS);
        var mods = Map.of("veil", "4.6.0", "sodium", "0.8.15+mc1.21.1", "iris", "1.8.14-beta.1+mc1.21.1",
                "accessories_compat_layer", "0.1.13");
        var selected = FeatureSelection.select(requested, mods, true);
        assertTrue(selected.enabled(Feature.FRAMEBUFFER));
        assertFalse(selected.enabled(Feature.VEIL_SODIUM_NORMALS));
        assertEquals(FeatureSelection.InactiveKind.EXTERNAL, selected.reasons().get(Feature.VEIL_SODIUM_NORMALS).kind());
        assertTrue(requested.enabled(Feature.VEIL_SODIUM_NORMALS), "retain the saved request");
        assertTrue(selected.enabled(Feature.VEIL_KEY_MODIFIERS));
        assertTrue(selected.mixins(true).contains("client.ShaderWrapperMixin"));
        assertTrue(selected.mixins(true).contains("client.input.VeilEditorInputMixin"));
        assertTrue(FeatureSelection.select(requested, mods, false).active().isEmpty());
        assertTrue(FeatureSelection.select(on(), mods, true).active().isEmpty());
        var successor = new HashMap<>(mods);
        successor.put("veil", "4.6.1");
        var current = FeatureSelection.select(requested, successor, true);
        assertEquals(selected.active(), current.active());
        assertEquals(FeatureSelection.InactiveKind.EXTERNAL, current.reasons().get(Feature.VEIL_SODIUM_NORMALS).kind());
        var unknown = new HashMap<>(mods); unknown.put("veil", "4.6.2");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(requested, unknown, true));
    }

    @Test void hotfixSodiumKeepsAccessoriesAndEarlyGrassriseRepairs() {
        var requested = on(Feature.ACCESSORIES_SODIUM_PREVIEW, Feature.GRASSRISE_SODIUM_BACKEND, Feature.GRASSRISE_SHADERS);
        var mods = Map.of("minecraft", "1.21.1", "neoforge", "21.1.265", "sodium", "0.8.15+mc1.21.1",
                "accessories", "1.1.0-beta.54+1.21.1", "grassrise_better_lighting", "2.0.0",
                "iris", "1.8.14-beta.1+mc1.21.1");
        var selected = FeatureSelection.select(requested, mods, true);
        assertEquals(java.util.Set.of(Feature.ACCESSORIES_SODIUM_PREVIEW, Feature.GRASSRISE_SODIUM_BACKEND,
                Feature.GRASSRISE_SHADERS), selected.active());
        assertEquals(design.inherent.skyweavecompat.bootstrap.GrassriseBackend.Mode.BETA,
                design.inherent.skyweavecompat.bootstrap.GrassriseBackend.select(true, true, mods));
        assertTrue(FeatureSelection.select(requested, mods, false).active().isEmpty());
        assertTrue(FeatureSelection.select(on(), mods, true).active().isEmpty());
    }

    @Test void currentPrivateContractsKeepRepairsAndRejectUnreviewedNeighbors() {
        var successors = Map.of(
                Feature.CHALK_SYMBOL_COMMIT, Map.entry("chalk", "2.0.6"),
                Feature.FUSION_BACKFACES, Map.entry("fusion", "1.3.18"),
                Feature.SNOW_REAL_MAGIC_CLIMATE, Map.entry("snowrealmagic", "12.2.11+neoforge"),
                Feature.DIEGESIS_EMF_SCAN, Map.entry("diegesis", "1.0.0-beta.28"),
                Feature.VARIANT_SPAWNERS, Map.entry("variantsandventures", "1.0.31"),
                Feature.PARACHUTIST_BACKPACK, Map.entry("travelersbackpack", "10.1.43"));
        for (var entry : successors.entrySet()) {
            var feature = entry.getKey(); var required = new java.util.ArrayList<Feature>(); required.add(feature);
            for (var p = FeatureSelection.prerequisite(feature); p != null; p = FeatureSelection.prerequisite(p)) required.add(p);
            var mods = new HashMap<String, String>();
            for (var p : required) mods.putAll(FeatureSelection.dependencies(p));
            mods.put(entry.getValue().getKey(), entry.getValue().getValue());
            var request = on(required.toArray(Feature[]::new));
            assertTrue(FeatureSelection.select(request, mods, true).enabled(feature), feature.key);
            var changed = new HashMap<>(mods); changed.put(entry.getValue().getKey(), "unreviewed");
            var disabled = on();
            assertTrue(FeatureSelection.select(disabled, changed, true).active().isEmpty());
            try {
                assertFalse(FeatureSelection.select(request, changed, true).enabled(feature), feature.key);
            } catch (IllegalStateException refusal) {
                assertTrue(refusal.getMessage().contains(feature.key));
            }
        }
    }

    @Test void everyAdapterForAnUpdatedProviderUsesTheSuccessorContract() {
        var current = Map.ofEntries(
                Map.entry("sodium", "0.8.15+mc1.21.1"), Map.entry("veil", "4.6.0"),
                Map.entry("amendments", "1.21-2.3.7"), Map.entry("moonlight", "1.21.1-3.9.6"),
                Map.entry("fwa", "1.3.17"), Map.entry("chalk", "2.0.6"), Map.entry("fusion", "1.3.18"),
                Map.entry("snowrealmagic", "12.2.11+neoforge"), Map.entry("diegesis", "1.0.0-beta.28"),
                Map.entry("variantsandventures", "1.0.31"), Map.entry("travelersbackpack", "10.1.43"),
                Map.entry("createredstonelinkgui", "1.21.1-1.9.3"));
        for (var feature : Feature.values()) {
            for (var dependency : FeatureSelection.dependencies(feature).entrySet()) {
                var successor = current.get(dependency.getKey());
                if (successor != null) assertTrue(FeatureSelection.dependencyContract(feature, dependency.getKey(), dependency.getValue()).accepts(successor),
                        feature.key + " rejects current " + dependency.getKey());
            }
        }
        assertFalse(DependencyVersions.contract("sodium", "0.8.14+mc1.21.1").accepts("0.8.16+mc1.21.1"));
    }

    @Test void changedFwaCreationContractDoesNotClaimThePreviousArtifact() {
        var mods = new HashMap<>(FeatureSelection.dependencies(Feature.FWA_SABLE_FRAMES));
        assertEquals("1.3.17", mods.get("fwa"));
        assertTrue(FeatureSelection.select(on(Feature.FWA_SABLE_FRAMES), mods, true).enabled(Feature.FWA_SABLE_FRAMES));
        mods.put("fwa", "1.3.10-patch.1");
        var legacy = FeatureSelection.select(on(Feature.FWA_SABLE_FRAMES), mods, true);
        assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, legacy.reasons().get(Feature.FWA_SABLE_FRAMES).kind());
        assertTrue(legacy.mixins(true).isEmpty());
    }
}
