package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DependencyVersionsTest {
    @Test void selectedAnimationSuccessorsKeepIndependentSideAndOptOutGuards() {
        for (var feature : List.of(Feature.MOVES_OVERLAY_BONES, Feature.MOVES_KEY_MODIFIERS,
                Feature.MOVES_TOUCH_MOTION, Feature.MOVES_CAPE_ATTACHMENTS, Feature.BOW_MODEL_HANDOFF,
                Feature.HELD_MATERIALS, Feature.LANTERN_GRIP)) {
            var requested = new java.util.ArrayList<Feature>();requested.add(feature);
            for (var prerequisite = FeatureSelection.prerequisite(feature); prerequisite != null;
                    prerequisite = FeatureSelection.prerequisite(prerequisite)) requested.add(prerequisite);
            if (feature == Feature.LANTERN_GRIP) requested.add(Feature.ITEM_DEFINITIONS);
            var mods = new HashMap<String, String>();
            for (var target : requested) mods.putAll(FeatureSelection.dependencies(target));
            mods.replace("punchy_moves", "1.1");mods.replace("punchy", "3.2c");
            var config = settings(requested.toArray(Feature[]::new));
            assertTrue(FeatureSelection.select(config, mods, true).enabled(feature), feature.key);
            assertFalse(FeatureSelection.select(config, mods, false).enabled(feature), feature.key);
            assertFalse(FeatureSelection.select(settings(), mods, true).enabled(feature), feature.key);
            for (String provider : List.of("punchy_moves", "punchy")) if (mods.containsKey(provider)) {
                var absent = new HashMap<>(mods);absent.remove(provider);
                assertFalse(FeatureSelection.select(config, absent, true).enabled(feature), feature.key);
                var unsupported = new HashMap<>(mods);unsupported.put(provider, "future");
                assertUnavailable(() -> FeatureSelection.select(config, unsupported, true), feature.key);
            }
        }
        assertFalse(DependencyVersions.contract("punchy_moves", "1.0.9b").accepts("1.2"));
        assertFalse(DependencyVersions.contract("punchy", "3.2b").accepts("3.2d"));
    }

    @Test void recordingBridgeSuccessorAdmissionDoesNotWidenOtherBaselines() {
        var bridge=FeatureSelection.dependencyContract(Feature.FLASHBACK_SOUND_RECORDING, "flashback_neoforge_fixed", "1.0.19");
        assertEquals("1.0.19", bridge.developedAgainst());
        assertEquals(java.util.Set.of("1.0.19", "1.0.21", "1.0.24"), bridge.exactVersions());
        for (String unsupported : List.of("1.0.20", "1.0.22", "1.0.21-dev", "future")) assertFalse(bridge.accepts(unsupported));
        assertEquals(bridge.exactVersions(), FeatureSelection.dependencyContract(Feature.FLASHBACK_RECORDING_ACTIONS, "flashback_neoforge_fixed", "1.0.19").exactVersions());
        assertFalse(DependencyVersions.contract("flashback_neoforge_fixed", "1.0.21").accepts("1.0.19"));
        assertFalse(DependencyVersions.contract("flashback_neoforge_fixed", "1.0.19").accepts("1.0.21"));
        for (var feature : Feature.values()) if (feature != Feature.FLASHBACK_SOUND_RECORDING && feature != Feature.FLASHBACK_RECORDING_ACTIONS)
            assertFalse(FeatureSelection.dependencyContract(feature, "flashback_neoforge_fixed", "1.0.19").accepts("1.0.21"), feature.key);
    }

    @Test void selectedRendererSuccessorsKeepExactBoundariesAndTheirOriginalBaseline() {
        var veil = DependencyVersions.contract("veil", "4.3.2");
        var sodium = DependencyVersions.contract("sodium", "0.8.13+mc1.21.1");
        assertEquals("4.3.2", veil.developedAgainst());
        assertEquals("0.8.13+mc1.21.1", sodium.developedAgainst());
        assertEquals(java.util.Set.of("4.3.2", "4.4.0", "4.5.2"), veil.exactVersions());
        assertEquals(java.util.Set.of("0.8.13+mc1.21.1", "0.8.14-beta.3+mc1.21.1", "0.8.14+mc1.21.1"), sodium.exactVersions());
        for (String version : List.of("4.3.3", "4.4.1", "4.5.1", "4.5.3", "4.4.0-dev")) assertFalse(veil.accepts(version));
        for (String version : List.of("0.8.14-beta.2+mc1.21.1", "0.8.15+mc1.21.1", "0.8.16+mc1.21.1"))
            assertFalse(sodium.accepts(version));
        assertFalse(DependencyVersions.contract("veil", "4.4.0").accepts("4.3.2"));
        assertFalse(DependencyVersions.contract("sodium", "0.8.14-beta.3+mc1.21.1").accepts("0.8.13+mc1.21.1"));
    }

    @Test void existingRendererHookSelectionRetainsIndependentOptOutsForTheSelectedSuccessors() {
        for (var feature : List.of(Feature.FRAMEBUFFER, Feature.MATERIAL_IDS, Feature.SINGLE_BLOCK_PASSES,
                Feature.GRASSRISE_SHADERS, Feature.SODIUM_LIGHTING)) {
            var selected = feature == Feature.GRASSRISE_SHADERS
                    ? settings(feature, Feature.GRASSRISE_SODIUM_BACKEND) : settings(feature);
            var mods = new HashMap<String, String>();
            selected.values().forEach((key, value) -> { if (value) mods.putAll(FeatureSelection.dependencies(key)); });
            if (mods.containsKey("veil")) mods.put("veil", "4.4.0");
            if (mods.containsKey("sodium")) mods.put("sodium", "0.8.14-beta.3+mc1.21.1");
            assertTrue(FeatureSelection.select(selected, mods, true).enabled(feature), feature.key);
            assertFalse(FeatureSelection.select(settings(), mods, true).enabled(feature), feature.key);
            assertFalse(FeatureSelection.select(selected, mods, false).enabled(feature), feature.key);
        }
    }

    @Test void selectedReleaseAdmissionIsScopedAndRetainsOptOutAndMissingProviderBehavior() {
        var updates = Map.of(Feature.ACCESSORIES_SODIUM_PREVIEW, Map.of("sodium", "0.8.14+mc1.21.1"),
                Feature.VEIL_SODIUM_NORMALS, Map.of("sodium", "0.8.14+mc1.21.1", "veil", "4.5.2"),
                Feature.FUSION_BACKFACES, Map.of("fusion", "1.3.17"),
                Feature.LINKAGE_JADE, Map.of("jade", "15.11.0+neoforge"),
                Feature.LINEAR_JADE, Map.of("jade", "15.11.0+neoforge"));
        for (var update : updates.entrySet()) {
            var feature = update.getKey();var prerequisite = FeatureSelection.prerequisite(feature);
            var selected = prerequisite == null ? settings(feature) : settings(feature, prerequisite);
            var mods = new HashMap<String, String>();
            selected.values().forEach((key, value) -> { if (value) mods.putAll(FeatureSelection.dependencies(key)); });
            mods.putAll(update.getValue());
            assertTrue(FeatureSelection.select(selected, mods, true).enabled(feature), feature.key);
            assertFalse(FeatureSelection.select(settings(), mods, true).enabled(feature));
            for (String id : update.getValue().keySet()) {
                var missing = new HashMap<>(mods);missing.remove(id);
                assertFalse(FeatureSelection.select(selected, missing, true).enabled(feature));
                var future = new HashMap<>(mods);future.put(id, id.equals("sodium") ? "0.8.15+mc1.21.1" : "future");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(selected, future, true));
                assertTrue(FeatureSelection.select(settings(), future, true).active().isEmpty());
            }
        }
        assertFalse(DependencyVersions.contract("fusion", "1.3.16").accepts("1.3.17"));
        assertFalse(DependencyVersions.contract("jade", "15.10.6+neoforge").accepts("15.11.0+neoforge"));
    }

    @Test void veilSuccessorKeepsEditorFramebufferAndOptionalRopeContracts() {
        for (var feature : List.of(Feature.VEIL_KEY_MODIFIERS, Feature.FRAMEBUFFER, Feature.PARACHUTIST_EQUIPMENT)) {
            var mods = new HashMap<>(FeatureSelection.dependencies(feature));
            if (feature == Feature.PARACHUTIST_EQUIPMENT) {
                mods.putAll(Map.of("simulated", "1.3.3", "sable", "2.0.6", "create", "6.0.10"));
            }
            mods.put("veil", "4.5.2");
            assertTrue(FeatureSelection.select(settings(feature), mods, true).enabled(feature), feature.key);
            mods.put("veil", "4.5.3");
            if (feature == Feature.VEIL_KEY_MODIFIERS)
                assertUnavailable(() -> FeatureSelection.select(settings(feature), mods, true));
            else assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings(feature), mods, true));
            assertTrue(FeatureSelection.select(settings(), mods, true).active().isEmpty());
        }
    }

    @Test void loaderRangeParsesAndAdmitsBothTheCandidateAndStableFamily() throws Exception {
        String metadata;
        try (var input = getClass().getResourceAsStream("/META-INF/neoforge.mods.toml")) {
            metadata = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        var declaration = java.util.regex.Pattern.compile("modId=\"reform\"[\\s\\S]*?versionRange=\"([^\"]+)\"").matcher(metadata);
        assertTrue(declaration.find());
        var range = org.apache.maven.artifact.versioning.VersionRange.createFromVersionSpec(declaration.group(1));
        for (var version : List.of(DependencyVersions.base().get("reform").developedAgainst(), "0.8.0", "0.8.99"))
            assertTrue(range.containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion(version)), version);
        for (var version : List.of("0.3.99", "0.4.0", "0.4.2", "0.4.99", "0.5.0", "0.5.99", "0.6.0", "0.6.99", "0.7.0", "0.7.99", "0.9.0"))
            assertFalse(range.containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion(version)), version);
        assertFalse(range.containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion("0.8.0-rc.2")), "An unselected RC remains below the stable family");
        assertTrue(range.containsVersion(new org.apache.maven.artifact.versioning.DefaultArtifactVersion("0.8.0-dev.3")),
                "Maven admits this qualifier; the early guard must narrow it before adapters");
        assertFalse(DependencyVersions.base().get("reform").accepts("0.6.0-dev.2"));
        assertTrue(DependencyVersions.base().get("reform").accepts(DependencyVersions.base().get("reform").developedAgainst()));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.6.0-dev.1"), "Known-negative predecessor is not the selected recovery candidate");
        assertFalse(DependencyVersions.base().get("reform").accepts("0.6.0-dev.3"), "The prior private tuple keeps its separate frozen consumer");
        assertFalse(DependencyVersions.base().get("reform").accepts("0.6.0-dev.4"), "Private footer candidates retain their separately frozen consumers");
        assertFalse(DependencyVersions.base().get("reform").accepts("0.6.0-dev.5"));
        assertEquals(java.util.Set.of(), DependencyVersions.base().get("reform").exactVersions(), "Public builds admit no private provider");
        assertFalse(DependencyVersions.base().get("reform").accepts("0.8.0-dev.3"));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.8.0-dev.4"));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.8.0-dev.5"));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.8.0-dev.6"));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.8.0-dev.7"));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.7.0-dev.33"));
        assertFalse(DependencyVersions.base().get("reform").accepts("0.7.0-dev.35"));
        for (var priorOrFuture : List.of("0.7.0-dev.34", "0.7.0-dev.40", "0.7.0-dev.41", "0.7.0-dev.42"))
            assertFalse(DependencyVersions.base().get("reform").accepts(priorOrFuture), priorOrFuture);
    }

    @Test void baseApiFamiliesAdmitStablePatchesAndRejectOtherGamesFamiliesAndPrereleases() {
        var installed = new HashMap<String, String>();
        DependencyVersions.base().forEach((id, contract) -> installed.put(id, contract.developedAgainst()));
        assertDoesNotThrow(() -> DependencyVersions.requireBase(installed));
        installed.put("reform", "0.8.0");
        assertDoesNotThrow(() -> DependencyVersions.requireBase(installed));
        installed.put("reform", "0.8.7");
        installed.put("neoforge", "21.1.999");
        installed.put("javafml", "4.0.99");
        assertDoesNotThrow(() -> DependencyVersions.requireBase(installed));
        for (var entry : Map.of(
                "reform", List.of("0.1.99", "0.2.0", "0.2.99", "0.3.0", "0.3.99", "0.3.0-dev.8", "0.3.0-dev.10", "0.4.0", "0.4.1", "0.4.2", "0.4.99", "0.4.2-dev.2", "0.5.0", "0.5.99", "0.6.0", "0.6.99", "0.6.0-dev.2", "0.7.0", "0.7.99", "0.9.0", "0.8.0-rc.1", "0.8.0-rc.2", "0.8.0-dev.5", "0.8.0-dev.6", "0.8.0-dev.7", "0.8.7-SNAPSHOT", "0.8.7+dev", "0.7.0-rc.1", "0.7.7-SNAPSHOT", "0.7.7+dev", "0.6.0-rc.1", "0.6.7-SNAPSHOT", "0.6.7+dev", "0.5.0-rc.1", "0.5.7-SNAPSHOT", "0.5.7+dev", "0.4.0-rc.1", "0.4.7-SNAPSHOT", "0.4.7+dev", "0.4.0-dev.unselected",
                        DependencyVersions.base().get("reform").developedAgainst() + ".unselected"),
                "neoforge", List.of("21.1.264", "21.2.0", "21.2.0-beta.1", "22.1.1"),
                "javafml", List.of("3.0.99", "5.0.0", "5.0.0-rc.1"),
                "minecraft", List.of("1.21", "1.21.2", "26.3")).entrySet()) {
            for (var unsupported : entry.getValue()) {
                var invalid = new HashMap<>(installed);
                invalid.put(entry.getKey(), unsupported);
                var failure = assertThrows(IllegalStateException.class, () -> DependencyVersions.requireBase(invalid));
                assertTrue(failure.getMessage().contains(entry.getKey()));
                assertTrue(failure.getMessage().contains("installed " + unsupported));
                assertTrue(failure.getMessage().contains("developed against " + DependencyVersions.base().get(entry.getKey()).developedAgainst()));
            }
            var missing = new HashMap<>(installed);
            missing.remove(entry.getKey());
            assertThrows(IllegalStateException.class, () -> DependencyVersions.requireBase(missing));
        }
    }

    @Test void architecturyApiFamilyIsBoundedAndMalformedPrivateMetadataIsAnExactValue() {
        var contract = DependencyVersions.contract("architectury", "13.0.12");
        assertTrue(contract.accepts("13.0.12"));
        assertTrue(contract.accepts("13.1.0"));
        for (var unsupported : List.of("13.", "13.0.11", "14.0.0", "14.0.0-beta.1", "13.0.99-SNAPSHOT"))
            assertFalse(contract.accepts(unsupported), unsupported);
        var confectionery = DependencyVersions.contract("create_confectionery", "1.1.3.");
        assertTrue(confectionery.accepts("1.1.3."));
        assertFalse(confectionery.accepts("1.1.3.future"));
    }

    @Test void reviewedAliasesDoNotPretendToBeTheDevelopmentBaseline() {
        var questlog = DependencyVersions.contract("questlog", FeatureSelection.dependencies(Feature.QUESTLOG_INTERFACE).get("questlog"));
        assertEquals("3.6.0", questlog.developedAgainst());
        for (var version : List.of("3.5.4", "3.5.5", "3.6.0")) assertTrue(questlog.accepts(version));
        for (var version : List.of("3.5.0", "3.5.1", "3.5.3", "3.6.1")) assertFalse(questlog.accepts(version));
        assertTrue(DependencyVersions.contract("surveyor", "1.2.4_1.21").accepts("1.2.4+1.21"));
        assertFalse(DependencyVersions.contract("surveyor", "1.2.4_1.21").accepts("1.2.5+1.21"));
    }

    @Test void everyDhAndIrisPrivateAdapterRefusesUnreviewedUpdatesBeforeSelectingHooks() {
        for (var feature : Feature.values()) {
            var baseline = FeatureSelection.dependencies(feature);
            for (var owner : List.of("distanthorizons", "iris")) {
                if (!baseline.containsKey(owner)) continue;
                var enabled = settings(feature);
                var versions = new HashMap<String, String>();
                for (var active : enabled.values().entrySet())
                    if (active.getValue()) versions.putAll(FeatureSelection.dependencies(active.getKey()));
                var baselineSelection = FeatureSelection.select(enabled, versions, true);
                if (feature == Feature.SSRD_DH_PROJECTION)
                    assertEquals(FeatureSelection.InactiveKind.EXTERNAL, baselineSelection.reasons().get(feature).kind());
                else assertTrue(baselineSelection.enabled(feature), feature.key);
                var unsupported = owner.equals("iris") ? "1.8.14+mc1.21.1" : "3.3.4";
                versions.put(owner, unsupported);
                String diagnostic;
                if (OptionalAdapterPolicy.earlyInactive(feature)) {
                    var unavailable = assertUnavailable(() -> FeatureSelection.select(enabled, versions, true), feature.key);
                    diagnostic = unavailable.describe(feature);
                } else {
                    var failure = assertThrows(IllegalStateException.class, () -> FeatureSelection.select(enabled, versions, true), feature.key);
                    diagnostic = failure.getMessage();
                }
                assertTrue(diagnostic.contains("developed against " + baseline.get(owner)));
                assertTrue(diagnostic.contains("installed " + unsupported));
                assertTrue(diagnostic.contains(feature.key));
                assertTrue(FeatureSelection.select(settings(), versions, true).mixins(true).isEmpty());
                if (FeatureSelection.clientOnly(feature))
                    assertFalse(FeatureSelection.select(enabled, versions, false).enabled(feature));
            }
        }
    }

    @Test void diagnosticSnapshotIsImmutableAndKeepsActualInstalledSpellings() {
        var mods = new HashMap<>(Map.of("questlog", "3.5.4"));
        var selected = FeatureSelection.select(settings(Feature.QUESTLOG_INTERFACE), mods, true);
        mods.put("questlog", "future");
        assertEquals("3.5.4", selected.installed().get("questlog"));
        assertThrows(UnsupportedOperationException.class, () -> selected.installed().clear());
        var diagnostic = selected.describe(Feature.QUESTLOG_INTERFACE);
        assertTrue(diagnostic.contains("developed against 3.6.0"));
        assertTrue(diagnostic.contains("installed 3.5.4"));
        assertTrue(diagnostic.contains("accepts 3.5.4, 3.5.5, 3.6.0"));
    }

    private static FeatureSettings settings(Feature... features) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        for (var feature : features)
            for (var active = feature; active != null; active = FeatureSelection.prerequisite(active)) values.put(active, true);
        return new FeatureSettings(values);
    }
}
