package design.inherent.skyweavecompat;

import static design.inherent.skyweavecompat.AdmissionAssertions.assertUnavailable;
import design.inherent.skyweavecompat.configuration.SettingsCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class FeatureSelectionTest {
    @Test void onlyRegisterListenersWithThePairedStartupStack() {
        var feature = Feature.REGISTRATE_LISTENERS;
        var pair = FeatureSelection.dependencies(feature);
        for (boolean client : List.of(false, true)) {
            assertEquals(List.of("startup.RegistrateListenerMixin"),
                    FeatureSelection.select(only(feature), pair, client).mixins(client));
            assertTrue(FeatureSelection.select(only(), pair, client).mixins(client).isEmpty());
            for (String id : List.of("create", "azimuth")) {
                var other = new HashMap<>(pair);
                other.remove(id);
                assertTrue(FeatureSelection.select(only(feature), other, client).mixins(client).isEmpty());
                other.put(id, "999.0.0");
                assertTrue(FeatureSelection.select(only(feature), other, client).mixins(client).isEmpty());
            }
        }
    }

    @Test void subElevatorControlsAreOptionalAndCommonWithoutForeignLoaderRequirements() {
        var feature = Feature.SUBELEVATOR_LOADED_CONTROLS;
        for (boolean client : List.of(false, true)) {
            var mods = new HashMap<>(FeatureSelection.dependencies(feature));
            assertTrue(FeatureSelection.select(only(feature), mods, client).enabled(feature));
            assertEquals(List.of("construction.SubElevatorControlsMixin"),
                    FeatureSelection.select(only(feature), mods, client).mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            for (String version : List.of("0.9.0", "1.0.1", "1.1.0", "1.0.0-beta.1", "future")) {
                mods.put("subelevators", version);
                assertFalse(FeatureSelection.select(only(feature), mods, client).enabled(feature));
                assertTrue(FeatureSelection.select(only(), mods, client).mixins(client).isEmpty());
            }
        }
    }

    @Test void propulsionMixerPolicyIsCommonAndRefusesUnknownProvidersBeforeHooks() {
        var feature = Feature.PROPULSION_MIXER_HEAT;
        for (boolean client : List.of(false, true)) {
            var mods = new HashMap<>(FeatureSelection.dependencies(feature));
            assertTrue(FeatureSelection.select(only(feature), mods, client).enabled(feature));
            assertEquals(List.of("construction.PropulsionMixerHeatMixin"), FeatureSelection.select(only(feature), mods, client).mixins(client));
            for (String missing : List.of("createpropulsion", "create")) {
                var absent = new HashMap<>(mods); absent.remove(missing);
                assertFalse(FeatureSelection.select(only(feature), absent, client).enabled(feature));
            }
            for (String version : List.of("2.0", "2.2", "future")) {
                mods.put("createpropulsion", version);
                assertFalse(FeatureSelection.select(only(feature), mods, client).enabled(feature));
                assertTrue(FeatureSelection.select(only(), mods, client).mixins(client).isEmpty());
            }
        }
    }

    @Test void blueMapInactivityDescribesThisProcessRatherThanASeparateServer() {
        var mods = FeatureSelection.dependencies(Feature.BLUEMAP);
        var client = FeatureSelection.select(only(Feature.BLUEMAP), mods, true);
        assertFalse(client.enabled(Feature.BLUEMAP));
        assertEquals(FeatureSelection.InactiveKind.WRONG_SIDE, client.reasons().get(Feature.BLUEMAP).kind());
        assertTrue(FeatureSelection.select(only(Feature.BLUEMAP), mods, false).enabled(Feature.BLUEMAP));
        assertFalse(FeatureSelection.select(only(), mods, false).enabled(Feature.BLUEMAP));
        var missing = new HashMap<>(mods);
        missing.remove("bluemap");
        assertFalse(FeatureSelection.select(only(Feature.BLUEMAP), missing, false).enabled(Feature.BLUEMAP));
    }

    @Test void prisonCarryGuardIsIndependentAndRefusesUnreviewedProvidersBeforeLinking() {
        var feature=Feature.PRISON_CARRYON_TRAVELLERS;
        for(boolean client:List.of(false,true)) {
            var mods=new HashMap<>(FeatureSelection.dependencies(feature));
            for(String version:List.of("2.2.6","2.2.7","2.2.99")) {
                mods.put("carryon",version);assertTrue(FeatureSelection.select(only(feature),mods,client).enabled(feature));
            }
            for(String version:List.of("2.2.5","2.3.0","2.2.7-beta.1","future")) {
                mods.put("carryon",version);assertFalse(FeatureSelection.select(only(feature),mods,client).enabled(feature));
                assertTrue(FeatureSelection.select(only(),mods,client).active().isEmpty());
            }
            for(String absent:List.of("carryon","skyweave_prison","minecraft")) {
                var partial=new HashMap<>(FeatureSelection.dependencies(feature));partial.remove(absent);
                assertFalse(FeatureSelection.select(only(feature),partial,client).enabled(feature));
            }
            assertEquals(List.of("prison.CarryOnPrisonProtectionMixin"),FeatureSelection.select(only(feature),FeatureSelection.dependencies(feature),client).mixins(client));
        }
    }
    @Test void bundledPrisonModuleIsAdmittedByAllRequiredProtections() {
        String bundled=System.getProperty("skyweave.test.prisonVersion");
        assertNotNull(bundled,"The build must identify its actual bundled Prison module");
        for(var feature:List.of(Feature.PRISON_CARRYON_TRAVELLERS,Feature.PRISON_CREATE_PROTECTION,Feature.PRISON_SABLE_PROTECTION)) {
            for(boolean client:List.of(false,true)) {
                var installed=new HashMap<>(FeatureSelection.dependencies(feature));installed.put("skyweave_prison",bundled);
                assertTrue(FeatureSelection.select(only(feature),installed,client).enabled(feature),feature+" must admit bundled "+bundled);
                assertFalse(FeatureSelection.select(only(),installed,client).enabled(feature));
                installed.remove("skyweave_prison");
                assertFalse(FeatureSelection.select(only(feature),installed,client).enabled(feature));
            }
        }
    }
    @Test void prisonSpatialCleanupKeepsReviewedModulesAndRefusesUnknownDevelopmentSuccessors() {
        for(var feature:List.of(Feature.PRISON_CARRYON_TRAVELLERS,Feature.PRISON_CREATE_PROTECTION,Feature.PRISON_SABLE_PROTECTION)) {
            for(boolean client:List.of(false,true)) {
                var mods=new HashMap<>(FeatureSelection.dependencies(feature));
                for(String version:List.of("0.1.0-dev.2","0.1.0-dev.3","0.1.0-dev.4","0.1.0-dev.5","0.1.0-dev.6","0.1.0-dev.7","0.1.0-dev.8","0.1.0-dev.9","0.1.0-dev.10","0.1.0-dev.11","0.1.0-dev.12","0.1.0-dev.13","0.1.0-dev.14","0.1.0-dev.15","0.1.0-dev.16","0.1.0-dev.17","0.1.0-dev.18","0.1.0-dev.19","0.1.0-spatial-dev.20","0.1.0","0.1.1","0.2.0","0.2.1")) {
                    mods.put("skyweave_prison",version);
                    assertTrue(FeatureSelection.select(only(feature),mods,client).enabled(feature),feature+" / "+version);
                }
                for(String version:List.of("0.1.0-dev.20","0.1.0-spatial-dev.21","0.2.2","0.2.0-dev.1","unknown")) {
                    mods.put("skyweave_prison",version);
                    assertFalse(FeatureSelection.select(only(feature),mods,client).enabled(feature));
                    assertTrue(FeatureSelection.select(only(),mods,client).active().isEmpty());
                }
            }
        }
    }
    @Test void airUsesOnlyTheInspectedTerrainAndFogPair() {
        var enabled = only(Feature.DH_GENERIC_RENDERING);
        var mods = new HashMap<>(FeatureSelection.dependencies(Feature.DH_GENERIC_RENDERING));
        for (String version : List.of("3.4.1", "3.5.0")) {
            mods.put("distanthorizons",version);
            mods.remove("skyweave");
            assertFalse(FeatureSelection.select(enabled, mods, true).mixins(true).contains("dh.AirSourceMixin"));
            mods.put("skyweave","0.1.0");
            var active = FeatureSelection.select(enabled, mods, true).mixins(true);
            assertEquals(version.equals("3.5.0"), active.contains("dh.AirSourceMixin"));
            assertEquals(version.equals("3.5.0"), active.contains("dh.AirUniformMixin"));
        }
    }

    @Test void coverageStorageHookFollowsMetadataAndQuestlogKeepsReviewedPredecessors() {
        var mods = new HashMap<>(FeatureSelection.dependencies(Feature.CONSTRUCT_COVERAGE));
        for (String version : List.of("3.4.0", "3.4.0.0", "3.4.1", "3.4.2", "3.5.0")) {
            mods.put("distanthorizons", version);
            var selected = FeatureSelection.select(only(Feature.CONSTRUCT_COVERAGE), mods, true);
            assertEquals(version.equals("3.5.0"), selected.mixins(true).contains("dh.CoverageParentMixin"));
            assertEquals(java.util.Set.of("3.4.1", "3.4.2", "3.5.0").contains(version),
                    selected.mixins(true).contains("dh.CoverageWindowAccess"));
            assertTrue(selected.mixins(true).contains("dh.CoverageTransformMixin"));
            assertTrue(FeatureSelection.select(only(), mods, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(Feature.CONSTRUCT_COVERAGE), mods, false).mixins(false).isEmpty());
        }
        for (var feature : new Feature[]{Feature.QUESTLOG_INTERFACE, Feature.QUESTLOG_NOTIFICATIONS, Feature.QUESTLOG_REWARD_VALIDATION}) {
            for (String version : List.of("3.6.0", "3.5.5", "3.5.4"))
                assertTrue(FeatureSelection.select(only(feature), Map.of("questlog", version), true).enabled(feature));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("questlog", "3.6.1"), true));
            assertTrue(FeatureSelection.select(only(), Map.of("questlog", "3.6.1"), true).mixins(true).isEmpty());
        }
    }
    @Test void fishingUpdateAdmitsOnlyReviewedNativeVersionsAndRetainsIndependentOptOutAndSides() {
        for (var feature : new Feature[]{Feature.FISHING_SPECIES, Feature.FISHING_POPULATIONS,
                Feature.FISHING_TIDE_VOID, Feature.FISHING_MEASUREMENTS}) {
            for (boolean client : new boolean[]{false, true}) {
                var versions = new HashMap<>(FeatureSelection.dependencies(feature));
                assertEquals("1.1.3", versions.get("handson_fishing"));
                assertTrue(FeatureSelection.select(only(feature), versions, client).enabled(feature));
                versions.put("handson_fishing", "1.1.1");
                assertTrue(FeatureSelection.select(only(feature), versions, client).enabled(feature));
                for (String unreviewed : List.of("1.1.2", "1.1.5", "future")) {
                    versions.put("handson_fishing", unreviewed);
                    assertUnavailable(() -> FeatureSelection.select(only(feature), versions, client));
                    assertTrue(FeatureSelection.select(only(), versions, client).mixins(client).isEmpty());
                }
                versions.remove("handson_fishing");
                assertTrue(FeatureSelection.select(only(feature), versions, client).mixins(client).isEmpty());
                if (!client) {
                    versions.put("handson_fishing", "1.1.3");
                    assertTrue(FeatureSelection.select(only(feature), versions, false).mixins(false)
                            .stream().noneMatch(name -> name.startsWith("client.")));
                }
            }
        }
    }
    @Test void chalkCommitIsCommonOptionalAndRejectsUnreviewedHandlers() {
        var feature = Feature.CHALK_SYMBOL_COMMIT;
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[] {false, true}) {
            var selected = FeatureSelection.select(only(feature), Map.of("chalk", "2.0.4"), client);
            assertTrue(selected.enabled(feature));
            assertEquals(List.of("construction.ChalkSymbolCommitMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("chalk", "future"), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("chalk", "future"), client));
        }
        assertEquals(SettingsCatalog.Group.CONSTRUCTION, SettingsCatalog.group(feature));
    }
    @Test void dndDecoBridgeRequiresBothProvidersAndCreateOnBothPhysicalSides() {
        var feature = Feature.DND_DECO_CATWALKS;
        var tuple = Map.of("createdeco", "2.1.3", "dndecor", "2.2b", "create", "6.0.10");
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : List.of(false, true)) {
            assertTrue(FeatureSelection.select(only(feature), tuple, client).enabled(feature));
            assertEquals(List.of("inventory.RefurbishedItemUseMixin", "inventory.RefurbishedPlacementMixin"),
                    FeatureSelection.select(only(feature), tuple, client).mixins(client));
            for (String provider : tuple.keySet()) {
                var missing = new HashMap<>(tuple); missing.remove(provider);
                assertFalse(FeatureSelection.select(only(feature), missing, client).enabled(feature));
                var unsupported = new HashMap<>(tuple); unsupported.put(provider, "future");
                assertFalse(FeatureSelection.select(only(feature), unsupported, client).enabled(feature));
                assertTrue(FeatureSelection.select(only(), unsupported, client).mixins(client).isEmpty());
            }
            assertFalse(FeatureSelection.select(only(), tuple, client).enabled(feature));
        }
        assertEquals(SettingsCatalog.Group.CONSTRUCTION, SettingsCatalog.group(feature));
    }
    @Test void batchPlacementContextIsCommonAndDoesNotRequireAdditionalPlacements() {
        var feature = Feature.EFFORTLESS_PLACEMENT_CONTEXT;
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[] {false, true}) {
            var selected = FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "4.2"), client);
            assertTrue(selected.enabled(feature));
            assertEquals(List.of("construction.EffortlessPlacementContextMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            var future = FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "future"), client);
            assertFalse(future.enabled(feature));
            assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, future.reasons().get(feature).kind());
            assertTrue(FeatureSelection.select(only(), Map.of("effortlessbuilding", "future"), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "4.2", "additionalplacements", "future"), client).enabled(feature));
            for (String version : List.of("4.1", "4.3", "4.2-beta.1")) {
                var unsupported = Map.of("effortlessbuilding", version);
                assertFalse(FeatureSelection.select(only(feature), unsupported, client).enabled(feature));
                assertTrue(FeatureSelection.select(only(), unsupported, client).mixins(client).isEmpty());
            }
        }
        assertEquals(SettingsCatalog.Group.CONSTRUCTION, SettingsCatalog.group(feature));
    }
    @Test void buildingHistoryIsCommonOptionalAndChecksOnlyPresentProviders() {
        var feature = Feature.EFFORTLESS_HISTORY_CUSTODY;
        for (boolean client : new boolean[] {false, true}) {
            var selected = FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "4.2"), client);
            assertTrue(selected.enabled(feature));
            assertEquals(List.of("construction.EffortlessHistoryAccess", "construction.EffortlessHistoryEntryAccess",
                    "construction.EffortlessHistoryChangeAccess", "construction.EffortlessHistoryCustodyMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "future"), client));
            var both = FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "4.2", "offgrid", "1.0.7+1.21.1"), client);
            assertTrue(both.enabled(feature));
            assertTrue(both.describe(feature).contains("offgrid"));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "4.2", "offgrid", "future"), client));
            assertTrue(FeatureSelection.select(only(), Map.of("effortlessbuilding", "future", "offgrid", "future"), client).mixins(client).isEmpty());
        }
        assertEquals(SettingsCatalog.Group.CONSTRUCTION, SettingsCatalog.group(feature));
    }
    @Test void cnmInputIsClientOnlyOptionalAndAdmitsOnlyReviewedPublicSearchApi() {
        var feature = Feature.CNM_KEY_MODIFIERS;
        var cnm = Map.of("clutternomore", "3.1.5+1.21.1");
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(List.of("client.input.CnmShapeInputMixin"), FeatureSelection.select(only(feature), cnm, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), cnm, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("clutternomore", "future", "emi", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("clutternomore", "3.1.6"), true));
        assertTrue(FeatureSelection.select(only(feature), Map.of("clutternomore", "3.1.5+1.21.1", "emi", "1.1.24+1.21.1+neoforge"), true).enabled(feature));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("clutternomore", "3.1.5+1.21.1", "emi", "future"), true));
        assertEquals(SettingsCatalog.Group.CONSTRUCTION, SettingsCatalog.group(feature));
    }
    @Test void copycatOptOutKeepsOnlyTheNeededSourceBoundaryForWrappedMaterials() {
        var mods = Map.of("fusion", "1.3.17", "create", "6.0.10", "copycats", "3.0.11+mc.1.21.1-neoforge");
        var selection = FeatureSelection.select(only(Feature.FUSION_BACKFACES), mods, true);
        assertFalse(selection.enabled(Feature.COPYCATS_BACKFACES));
        assertTrue(selection.mixins(true).contains("client.CopycatsBackfaceMixin"));
        assertTrue(selection.mixins(true).contains("client.CopycatsRenderSessionMixin"));
        assertFalse(FeatureSelection.select(only(), mods, true).mixins(true).contains("client.CopycatsBackfaceMixin"));
        assertFalse(FeatureSelection.select(only(Feature.FUSION_BACKFACES), Map.of("fusion", "1.3.17"), true)
                .mixins(true).contains("client.CopycatsBackfaceMixin"));
        assertFalse(FeatureSelection.select(only(Feature.FUSION_BACKFACES), Map.of("fusion", "1.3.17", "create", "6.0.10", "copycats", "future"), true)
                .mixins(true).contains("client.CopycatsBackfaceMixin"));
        assertTrue(FeatureSelection.select(only(Feature.FUSION_BACKFACES), mods, false).mixins(false).isEmpty());
    }
    @Test void lazyFusionLookupIsOptionalAndDoesNotRequireSodium() {
        var feature = Feature.OFFGRID_FUSION_CONNECTIONS;
        var mods = Map.of("offgrid", "1.0.7+1.21.1", "fusion", "1.3.17");
        assertEquals(List.of("construction.OffgridFusionNeighborCacheMixin"), FeatureSelection.select(only(feature), mods, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("offgrid", "1.0.7+1.21.1"), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("fusion", "1.3.17"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("offgrid", "1.0.7+1.21.1", "fusion", "1.3.19"), true));
        assertTrue(FeatureSelection.select(only(), Map.of("offgrid", "future", "fusion", "future"), true).mixins(true).isEmpty());
    }

    @Test void loggedConnectorViewIsClientOnlyAndIndependentlyOptional() {
        var feature = Feature.OFFGRID_SODIUM_CONNECTIONS;
        var providers = Map.of("offgrid", "1.0.7+1.21.1", "sodium", "0.8.14+mc1.21.1");
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(List.of("construction.OffgridSodiumModelDataMixin", "construction.OffgridSodiumConnectionViewMixin", "construction.OffgridSodiumFaceViewMixin"),
                FeatureSelection.select(only(feature), providers, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), providers, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("offgrid", "1.0.7+1.21.1"), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("sodium", "0.8.14+mc1.21.1"), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("offgrid", "future", "sodium", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                Map.of("offgrid", "1.0.7+1.21.1", "sodium", "0.8.16+mc1.21.1"), true));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                Map.of("offgrid", "1.0.8+1.21.1", "sodium", "0.8.14+mc1.21.1"), true));
    }

    @Test void capturedDropsRemainOptionalAndCommonWithoutRequiringCnm() {
        var feature = Feature.OFFGRID_CAPTURED_DROPS;
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(only(feature), Map.of("offgrid", "1.0.7+1.21.1"), client);
            assertTrue(selected.enabled(feature));
            assertEquals(List.of("construction.OffgridCapturedDropsMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("offgrid", "1.0.8+1.21.1"), client));
            assertTrue(FeatureSelection.select(only(), Map.of("offgrid", "future"), client).mixins(client).isEmpty());
        }
        assertEquals(SettingsCatalog.Group.OFFGRID, SettingsCatalog.group(feature));
    }
    @Test void constructionUnitsRequireBothProvidersAndKeepExplicitOptOut() {
        var feature = Feature.RECHISELED_CONSTRUCTION_UNITS;
        var providers = Map.of("clutternomore", "3.1.5+1.21.1", "rechiseled", "1.2.6");
        for (boolean client : new boolean[] {false, true}) {
            var selected = FeatureSelection.select(only(feature), providers, client);
            assertTrue(selected.enabled(feature));
            assertTrue(selected.mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of("rechiseled", "1.2.6"), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of("clutternomore", "3.1.5+1.21.1"), client).mixins(client).isEmpty());
            for (String rejected : List.of("3.1.5", "3.1.6+1.21.1", "3.1.5+1.21.4"))
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                        Map.of("clutternomore", rejected, "rechiseled", "1.2.6"), client));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                    Map.of("clutternomore", "future", "rechiseled", "1.2.6"), client));
            assertTrue(FeatureSelection.select(only(), Map.of("clutternomore", "future", "rechiseled", "future"), client).mixins(client).isEmpty());
        }
        assertEquals(SettingsCatalog.Group.CONSTRUCTION, SettingsCatalog.group(feature));
    }
    @Test void tideVoidBoundaryDoesNotRequireStarcatcherOrPopulationSelection() {
        var feature = Feature.FISHING_TIDE_VOID;
        var mods = Map.of("handson_fishing", "1.1.1", "tide", "2.1.1");
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[] {false, true}) {
            var selected = FeatureSelection.select(only(feature), mods, client);
            assertTrue(selected.enabled(feature));
            assertFalse(selected.enabled(Feature.FISHING_POPULATIONS));
            assertEquals(List.of("fishing.TideVoidBoundaryMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertUnavailable(() -> FeatureSelection.select(only(feature),
                    Map.of("handson_fishing", "1.1.1", "tide", "future"), client));
            assertTrue(FeatureSelection.select(only(), Map.of("handson_fishing", "1.1.1", "tide", "future"), client).mixins(client).isEmpty());
        }
        assertEquals(SettingsCatalog.Group.FISHING, SettingsCatalog.group(feature));
    }
    @Test void seafoodRecognitionIsIndependentOfTideAndPopulationSelection() {
        var feature = Feature.FISHING_SPECIES;
        var mods = Map.of("handson_fishing", "1.1.1", "starcatcher", "4.4-NEOFORGE-1.21.1");
        var selected = FeatureSelection.select(only(feature), mods, false);
        assertTrue(selected.enabled(feature));
        assertEquals(List.of("fishing.StarcatcherSpeciesMixin", "fishing.HofCatchSpeciesMixin", "fishing.StarcatcherLiveBindingMixin"), selected.mixins(false));
        assertEquals(selected.mixins(false), FeatureSelection.select(only(feature), mods, true).mixins(true));
        assertFalse(selected.enabled(Feature.FISHING_POPULATIONS));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("handson_fishing", "future"), true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature),
                Map.of("handson_fishing", "future", "starcatcher", "4.4-NEOFORGE-1.21.1"), true));
    }
    @Test void fishingPoolsKeepExactPrivateHooksAndIndependentAbsenceAndOptOut() {
        var feature = Feature.FISHING_POPULATIONS;
        var mods = Map.of("handson_fishing", "1.1.1", "starcatcher", "4.4-NEOFORGE-1.21.1", "tide", "2.1.1");
        for (boolean client : new boolean[] {false, true}) {
            var selected = FeatureSelection.select(only(feature), mods, client);
            assertTrue(selected.enabled(feature));
            assertEquals(6, selected.mixins(client).size());
            assertTrue(FeatureSelection.select(only(feature), Map.of("handson_fishing", "future"), client).mixins(client).isEmpty());
            assertUnavailable(() -> FeatureSelection.select(only(feature),
                    Map.of("handson_fishing", "future", "starcatcher", "4.4-NEOFORGE-1.21.1", "tide", "2.1.1"), client));
            assertTrue(FeatureSelection.select(only(), Map.of("handson_fishing", "future"), client).mixins(client).isEmpty());
        }
        assertEquals(SettingsCatalog.Group.FISHING, SettingsCatalog.group(feature));
    }
    @Test void graveRestorationUsesServerAuthorityAndOptionalExactClientKeeper() {
        var feature = Feature.GRAVE_INVENTORY_SYNC;
        var server = FeatureSelection.select(only(feature), Map.of("yigd", "2.0.13"), false);
        assertTrue(server.enabled(feature));
        assertEquals(2, server.mixins(false).size());
        assertFalse(server.mixins(false).stream().anyMatch(name -> name.startsWith("client.")));
        var client = Map.of("yigd", "2.0.13", "inventoryprofilesnext", "2.2.5", "libipn", "6.6.3");
        assertTrue(FeatureSelection.select(only(feature), client, true).enabled(feature));
        assertTrue(FeatureSelection.select(only(feature), Map.of("yigd", "2.0.13"), true).enabled(feature));
        assertFalse(FeatureSelection.select(only(feature), Map.of(), true).enabled(feature));
        var future = Map.of("yigd", "2.0.13", "inventoryprofilesnext", "future", "libipn", "6.6.3");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, true));
        assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
        assertEquals(SettingsCatalog.Group.GRAVES, SettingsCatalog.group(feature));
    }
    @Test void onboardingSuppressionHasIndependentOptionalAndPhysicalSideBoundaries() {
        for (var feature : List.of(Feature.AXIOM_HIDE_ONBOARDING, Feature.EFFORTLESS_HIDE_WELCOME)) {
            var providers = FeatureSelection.dependencies(feature);
            assertTrue(new FeatureSettings(Map.of()).enabled(feature));
            for (boolean client : List.of(false, true)) {
                boolean eligible = client || feature == Feature.EFFORTLESS_HIDE_WELCOME;
                var selected = FeatureSelection.select(only(feature), providers, client);
                assertEquals(eligible, selected.enabled(feature));
                assertEquals(eligible ? (feature == Feature.AXIOM_HIDE_ONBOARDING ? 4 : 1) : 0, selected.mixins(client).size());
                if (!client) assertFalse(selected.mixins(false).stream().anyMatch(m -> m.startsWith("client.")));
                assertTrue(FeatureSelection.select(only(), providers, client).mixins(client).isEmpty());
                for (String provider : providers.keySet()) {
                    var missing = new HashMap<>(providers); missing.remove(provider);
                    assertTrue(FeatureSelection.select(only(feature), missing, client).mixins(client).isEmpty());
                    var changed = new HashMap<>(providers); changed.put(provider, "future");
                    assertTrue(FeatureSelection.select(only(feature), changed, client).mixins(client).isEmpty());
                    assertTrue(FeatureSelection.select(only(), changed, client).mixins(client).isEmpty());
                }
            }
        }
        assertEquals(SettingsCatalog.Group.AXIOM_INPUT, SettingsCatalog.group(Feature.AXIOM_HIDE_ONBOARDING));
        assertEquals(SettingsCatalog.Group.EFFORTLESS_INPUT, SettingsCatalog.group(Feature.EFFORTLESS_HIDE_WELCOME));
        assertFalse(FeatureSelection.select(only(Feature.AXIOM_HIDE_ONBOARDING), FeatureSelection.dependencies(Feature.AXIOM_HIDE_ONBOARDING), true)
                .enabled(Feature.AXIOM_MODIFIER_TAP));
    }

    @Test void axiomSoloModifierTapRequiresItsInspectedClientHooks() {
        var feature = Feature.AXIOM_MODIFIER_TAP;
        var mods = FeatureSelection.dependencies(feature);
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        var selected = FeatureSelection.select(only(feature), mods, true);
        assertTrue(selected.enabled(feature));
        assertEquals(List.of("client.input.AxiomEditorTapMixin", "client.input.AxiomEditorConflictMixin",
                "client.input.AxiomTapKeyboardMixin", "client.input.AxiomTapMouseMixin",
                "client.input.AxiomTapLifetimeMixin", "client.input.AxiomTapReleaseMixin"), selected.mixins(true));
        assertEquals(SettingsCatalog.Group.AXIOM_INPUT, SettingsCatalog.group(feature));
        assertEquals(SettingsCatalog.Task.CONTROLS, SettingsCatalog.task(SettingsCatalog.group(feature)));
        assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        for (var provider : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(provider);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
            var future = new HashMap<>(mods); future.put(provider, "future");
            assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), future, false).mixins(false).isEmpty());
        }
        for (String version : List.of("6.2.0", "6.2.2", "6.3.0", "6.2.1-beta.1", "future")) {
            var changed = new HashMap<>(mods); changed.put("axiom", version);
            var inactive = FeatureSelection.select(only(feature), changed, true);
            assertFalse(inactive.enabled(feature));
            assertEquals(FeatureSelection.InactiveKind.INCOMPATIBLE, inactive.reasons().get(feature).kind());
            assertTrue(inactive.mixins(true).isEmpty());
        }
    }

    @Test void createToolboxPriorityRequiresItsExactClientProvider() {
        var feature = Feature.CREATE_TOOLBOX_INPUT;
        var mods = FeatureSelection.dependencies(feature);
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(List.of("client.input.CreateKeysAccess", "client.input.CreateToolboxInputMixin"),
                FeatureSelection.select(only(feature), mods, true).mixins(true));
        assertEquals(SettingsCatalog.Task.CONTROLS, SettingsCatalog.task(SettingsCatalog.group(feature)));
        assertTrue(FeatureSelection.select(only(), mods, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        for (String provider : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(provider);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
            var changed = new HashMap<>(mods); changed.put(provider, "future");
            assertTrue(FeatureSelection.select(only(feature), changed, true).mixins(true).isEmpty());
        }
    }

    @Test void axiomHistoryIsIndependentExactProviderAndClientOnly() {
        var feature = Feature.AXIOM_EDITOR_HISTORY;
        var mods = FeatureSelection.dependencies(feature);
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        var selected = FeatureSelection.select(only(feature), mods, true);
        assertEquals(List.of("client.input.AxiomEditorActiveAccess", "client.input.AxiomHistoryMixin"), selected.mixins(true));
        assertEquals(SettingsCatalog.Group.AXIOM_INPUT, SettingsCatalog.group(feature));
        assertFalse(selected.enabled(Feature.AXIOM_MODIFIER_TAP));
        assertTrue(FeatureSelection.select(only(), mods, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        for (var provider : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(provider);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
            var future = new HashMap<>(mods); future.put(provider, "future");
            assertTrue(FeatureSelection.select(only(feature), future, true).mixins(true).isEmpty());
        }
        var changed = new HashMap<>(mods); changed.put("axiom", "6.2.2");
        assertTrue(FeatureSelection.select(only(feature), changed, true).mixins(true).isEmpty());
    }

    @Test void veilEditorModifiersAreOptionalClientOnlyAndDefaultOn() {
        var feature = Feature.VEIL_KEY_MODIFIERS;
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (String version : List.of("4.3.2", "4.4.0")) {
            var mods = Map.of("veil", version);
            assertEquals(List.of("client.input.VeilEditorInputMixin"), FeatureSelection.select(only(feature), mods, true).mixins(true));
            assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        }
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("veil", "future"), true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), Map.of("veil", "4.4.1"), true));
    }

    @Test void jukeboxReadinessIsIndependentAndRequiresOnlyExactClientPresentationProviders() {
        var feature = Feature.FWA_JUKEBOXES;
        var versions = new HashMap<>(FeatureSelection.dependencies(feature));
        assertFalse(new FeatureSettings(Map.of()).enabled(feature));
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.FWA, SettingsCatalog.group(feature));
        var active = FeatureSelection.select(only(feature), versions, true);
        assertTrue(active.enabled(feature));
        assertEquals(7, active.mixins(true).size());
        assertTrue(active.mixins(true).contains("client.fwa.JukeboxDataMixin"));
        assertFalse(active.enabled(Feature.FWA_CAULDRONS));
        assertTrue(active.mixins(true).stream().noneMatch(name -> name.contains("Cauldron")));
        assertTrue(FeatureSelection.select(only(feature), versions, false).mixins(false).isEmpty());
        for (var provider : versions.keySet()) {
            var absent = new HashMap<>(versions); absent.remove(provider);
            assertTrue(FeatureSelection.select(only(feature), absent, true).mixins(true).isEmpty());
            var future = new HashMap<>(versions); future.put(provider, "future");
            assertUnavailable(() -> FeatureSelection.select(only(feature), future, true));
            assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), future, false).mixins(false).isEmpty());
        }
    }
    @Test void nativeUnloadOwnershipIsIndependentAndRefusesOtherChunkEngines() {
        var feature = Feature.CHUNK_UNLOAD_OWNER;
        var versions = Map.of("minecraft", "1.21.1", "neoforge", "21.1.265");
        assertFalse(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : List.of(false, true)) {
            var selection = FeatureSelection.select(only(feature), versions, client);
            assertTrue(selection.enabled(feature));
            assertEquals(List.of("runtime.ChunkUnloadOwnerMixin"), selection.mixins(client));
            assertNull(FeatureSelection.prerequisite(feature));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                    Map.of("minecraft", "1.21.1", "neoforge", "future"), client));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                    Map.of("minecraft", "future", "neoforge", "21.1.265"), client));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                    Map.of("minecraft", "1.21.1", "neoforge", "21.1.265", "c2me", "future"), client));
            assertTrue(FeatureSelection.select(only(),
                    Map.of("minecraft", "future", "neoforge", "future", "c2me", "future"), client).mixins(client).isEmpty());
        }
    }

    @Test void veilBetaAdapterKeepsStableNativePathAndIndependentBoundaries() {
        var feature = Feature.VEIL_SODIUM_NORMALS;
        var mods = new HashMap<>(FeatureSelection.dependencies(feature));
        assertTrue(feature.defaultEnabled);
        assertTrue(FeatureSelection.select(only(feature), mods, true).enabled(feature));
        assertEquals(SettingsCatalog.Group.VEIL, SettingsCatalog.group(feature));
        for (var provider : mods.keySet()) {
            var absent = new HashMap<>(mods); absent.remove(provider);
            assertFalse(FeatureSelection.select(only(feature), absent, true).enabled(feature));
            var future = new HashMap<>(mods); future.put(provider, "future");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, true));
            assertFalse(FeatureSelection.select(only(), future, true).enabled(feature));
            assertFalse(FeatureSelection.select(only(feature), future, false).enabled(feature));
        }
        var stable = Map.of("veil", "4.3.2", "sodium", "0.8.13+mc1.21.1");
        var nativePath = FeatureSelection.select(only(feature), stable, true);
        assertFalse(nativePath.enabled(feature));
        assertEquals(FeatureSelection.InactiveKind.EXTERNAL, nativePath.reasons().get(feature).kind());
    }





    @Test void invMoveSneakReleaseIsIndependentOptionalAndClientOnly() {
        var feature = Feature.INVMOVE_SNEAK_RELEASE;
        assertTrue(feature.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.INVMOVE_INPUT, SettingsCatalog.group(feature));
        assertEquals(List.of("client.input.InvMoveScreenExitMixin"),
                FeatureSelection.select(only(feature), Map.of("invmove", "0.9.3"), true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("invmove", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("invmove", "future"), true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), Map.of("invmove", "future"), true));
    }

    @Test void migratedSnowProviderKeepsClimateAndOptOutBoundaries() {
        for (boolean client : new boolean[]{false, true}) {
            var settings = only(Feature.TERRAIN, Feature.CLIMATE, Feature.SNOW_REAL_MAGIC_CLIMATE);
            var mods = new HashMap<String,String>(Map.of("sky_archipelago", "1.4", "snowrealmagic", "12.2.8+neoforge"));
            assertTrue(FeatureSelection.select(settings, mods, client).enabled(Feature.SNOW_REAL_MAGIC_CLIMATE));
            for (var version : List.of("12.2.7+neoforge", "future")) {
                mods.put("snowrealmagic", version);
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, mods, client));
                var disabled = FeatureSelection.select(only(Feature.TERRAIN, Feature.CLIMATE), mods, client);
                assertFalse(disabled.enabled(Feature.SNOW_REAL_MAGIC_CLIMATE));
                assertTrue(disabled.mixins(client).stream().noneMatch(name -> name.startsWith("snow.")));
            }
        }
    }

    @Test void enhancedTouchContactsHaveIndependentExactClientAdmission() {
        var feature = Feature.TOUCH_CAULDRONS;
        var versions = new HashMap<>(FeatureSelection.dependencies(feature));
        assertFalse(feature.defaultEnabled);
        assertEquals(SettingsCatalog.Group.TOUCH, SettingsCatalog.group(feature));
        assertFalse(versions.containsKey("fwa"));
        var active = FeatureSelection.select(only(feature), versions, true);
        assertTrue(active.enabled(feature));
        assertEquals(List.of("client.touch.TouchCauldronHeightAccess", "client.touch.TouchCauldronStateAccess",
                "client.touch.TouchBlockUseStatesAccess", "client.touch.TouchCauldronMixin",
                "client.touch.TouchCauldronHandMixin", "client.touch.TouchCauldronReachMixin"), active.mixins(true));
        assertTrue(FeatureSelection.select(only(feature), versions, false).mixins(false).isEmpty());
        for (String provider : versions.keySet()) {
            var absent = new HashMap<>(versions); absent.remove(provider);
            assertFalse(FeatureSelection.select(only(feature), absent, true).enabled(feature));
            var future = new HashMap<>(versions); future.put(provider, "future");
            assertUnavailable(() -> FeatureSelection.select(only(feature), future, true));
            assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), future, false).mixins(false).isEmpty());
        }
    }
    @Test void cauldronBridgeRequiresExactClientProvidersAndHonorsOptOutBeforeVersionChecks() {
        var feature = Feature.FWA_CAULDRONS;
        var versions = new HashMap<>(FeatureSelection.dependencies(feature));
        assertFalse(feature.defaultEnabled, "Private experimental adapter is not enabled by omission");
        assertEquals(SettingsCatalog.Group.FWA, SettingsCatalog.group(feature));
        var clientMixins = FeatureSelection.select(only(feature), versions, true).mixins(true);
        assertEquals(6, clientMixins.size());
        assertTrue(clientMixins.contains("client.fwa.CauldronChunkMixin"));
        assertTrue(FeatureSelection.select(only(feature), versions, false).mixins(false).isEmpty());
        for (var provider : versions.keySet()) {
            var missing = new HashMap<>(versions); missing.remove(provider);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
            var unsupported = new HashMap<>(versions); unsupported.put(provider, "future");
            assertUnavailable(() -> FeatureSelection.select(only(feature), unsupported, true));
            assertTrue(FeatureSelection.select(only(), unsupported, true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), unsupported, false).mixins(false).isEmpty());
        }
    }
    @Test void particleOriginNeedsItsOwnOptInAndCauldronPrerequisite() {
        var feature = Feature.SUBTLE_CAULDRON_PARTICLES;
        var mods = new HashMap<>(FeatureSelection.dependencies(feature));
        assertFalse(feature.defaultEnabled);
        assertFalse(FeatureSelection.select(only(feature), mods, true).enabled(feature));
        var both = only(feature, Feature.FWA_CAULDRONS);
        var active = FeatureSelection.select(both, mods, true);
        assertTrue(active.enabled(feature));
        assertTrue(active.mixins(true).contains("client.fwa.SubtleCauldronParticleMixin"));
        for (var hook : List.of("client.fwa.SubtleCauldronDripMixin", "client.fwa.SubtleCauldronRippleProviderMixin",
                "client.fwa.SubtleCauldronRippleMixin", "client.fwa.CauldronFrameAccess")) {
            assertTrue(active.mixins(true).contains(hook));
            assertFalse(FeatureSelection.select(only(Feature.FWA_CAULDRONS), mods, true).mixins(true).contains(hook));
        }
        assertFalse(FeatureSelection.select(only(Feature.FWA_CAULDRONS), mods, true).mixins(true)
                .contains("client.fwa.SubtleCauldronParticleMixin"));
        assertTrue(FeatureSelection.select(both, mods, false).mixins(false).isEmpty());
        for (String provider : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(provider);
            assertFalse(FeatureSelection.select(both, missing, true).enabled(feature));
            var future = new HashMap<>(mods); future.put(provider, "future");
            assertUnavailable(() -> FeatureSelection.select(both, future, true));
            assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
        }
    }
    @Test void snowConsumersRequireTheirActualProviderAndClimate() {
        for (var feature : List.of(Feature.SNOW_REAL_MAGIC_CLIMATE, Feature.SNOW_UNDER_TREES_CLIMATE)) {
            var mods = new HashMap<String,String>(FeatureSelection.dependencies(feature)); mods.put("sky_archipelago", "1.4");
            var settings = only(Feature.TERRAIN, Feature.CLIMATE, feature);
            assertTrue(FeatureSelection.select(settings, mods, false).enabled(feature));
            assertFalse(FeatureSelection.select(only(feature), mods, false).enabled(feature));
            String provider = FeatureSelection.dependencies(feature).keySet().iterator().next();
            mods.put(provider, "future");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, mods, false));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.CLIMATE), mods, false).enabled(feature));
            mods.remove(provider);
            assertFalse(FeatureSelection.select(settings, mods, false).enabled(feature));
        }
    }


    @Test void grassriseRecipesAreExactOptionalAndClientOnly() {
        var feature=Feature.GRASSRISE_SHADERS;
        var versions=Map.of("grassrise_better_lighting","2.0.0","iris","1.8.14-beta.1+mc1.21.1","sodium","0.8.13+mc1.21.1");
        assertTrue(FeatureSelection.select(only(feature),versions,true).enabled(feature));
        assertEquals(SettingsCatalog.Group.GRASSRISE,SettingsCatalog.group(feature));
        assertTrue(FeatureSelection.select(only(feature),versions,false).mixins(false).isEmpty());
        for(var mod:versions.keySet()) {
            var partial=new HashMap<>(versions);partial.remove(mod);
            assertTrue(FeatureSelection.select(only(feature),partial,true).mixins(true).isEmpty());
            var changed=new HashMap<>(versions);changed.put(mod,"future");
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(feature),changed,true));
            assertTrue(FeatureSelection.select(only(),changed,true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature),changed,false).mixins(false).isEmpty());
        }
    }

    @Test void initialClientLightingIsIndependentAndExactlyClientGated() {
        var feature=Feature.C2ME_CLIENT_LIGHT;
        assertTrue(feature.defaultEnabled);assertNull(FeatureSelection.prerequisite(feature));
        assertEquals(SettingsCatalog.Group.C2ME,SettingsCatalog.group(feature));
        var versions=Map.of("c2me","0.4.0-alpha.0.124+1.21.1","c2me_notickvd","0.4.0-alpha.0.124+1.21.1");
        assertEquals(List.of("client.InitialLightPacketMixin","client.InitialLightChunkMixin","client.InitialLightEngineMixin","client.InitialLightLevelMixin","client.InitialLightWorldMixin"),
                FeatureSelection.select(only(feature),versions,true).mixins(true));
        assertFalse(FeatureSelection.select(only(feature),versions,false).enabled(feature));
        assertTrue(FeatureSelection.select(only(feature),Map.of(),true).mixins(true).isEmpty());
        for(String mod:versions.keySet()) {
            var missing=new HashMap<>(versions);missing.remove(mod);
            assertTrue(FeatureSelection.select(only(feature),missing,true).mixins(true).isEmpty());
            var future=new HashMap<>(versions);future.put(mod,"future");
            assertTrue(FeatureSelection.select(only(),future,true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature),future,false).mixins(false).isEmpty());
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(feature),future,true));
        }
    }

    @Test void dhClientCompletionCannotResolveOnDedicatedServerOrWhenAbsentDisabled() {
        var feature = Feature.DH_CLIENT_COMPLETION;
        assertEquals(List.of("dh.ClientCompletionWaitMixin", "dh.ClientWorldCompletionMixin"), FeatureSelection.select(only(feature), Map.of("distanthorizons", "3.4.0"), true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("distanthorizons", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), true));
        assertEquals(SettingsCatalog.Group.DH_CLIENT, SettingsCatalog.group(feature));
    }

    @Test void dhUpdateQueueKeepsCommonOptionalExactAdmission() {
        for (boolean client : List.of(false, true)) {
            var feature = Feature.DH_UPDATE_QUEUE;
            var selected = FeatureSelection.select(only(feature), Map.of("distanthorizons", "3.4.0"), client);
            assertEquals(List.of("dh.UpdateQueueProgressMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("distanthorizons", "future"), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), client));
        }
        assertEquals(SettingsCatalog.Group.DH, SettingsCatalog.group(Feature.DH_UPDATE_QUEUE));
    }

    @Test void parentMaterialUpdatesAreIndependentlyOptionalOnBothPhysicalSides() {
        var feature=Feature.DH_PARENT_MATERIAL;
        for(boolean client:List.of(false,true)) {
            assertEquals(List.of("dh.ParentMaterialChangeMixin"),FeatureSelection.select(only(feature),Map.of("distanthorizons","3.4.1"),client).mixins(client));
            assertTrue(FeatureSelection.select(only(feature),Map.of(),client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(),Map.of("distanthorizons","future"),client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(feature),Map.of("distanthorizons","3.3.3"),client));
        }
        assertEquals(SettingsCatalog.Group.DH,SettingsCatalog.group(feature));
    }

    @Test void dhNetworkRetirementIsOptionalClientOnlyAndExact() {
        var feature = Feature.DH_NETWORK_REQUESTS;
        assertEquals(List.of("dh.NetworkRequestLifecycleMixin"), FeatureSelection.select(only(feature), Map.of("distanthorizons", "3.4.0"), true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("distanthorizons", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), true));
        assertEquals(SettingsCatalog.Group.DH_CLIENT, SettingsCatalog.group(feature));
    }

    @Test void dhExecutorLifecycleRemainsIndependentlyOptionalOnBothSides() {
        var feature = Feature.DH_EXECUTOR_LIFECYCLE;
        for (boolean client : List.of(false, true)) {
            assertEquals(List.of("dh.ExecutorLifecycleMixin", "dh.TaskPickerLifecycleMixin"), FeatureSelection.select(only(feature), Map.of("distanthorizons", "3.4.0"), client).mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("distanthorizons", "future"), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), client));
        }
        assertEquals(SettingsCatalog.Group.DH, SettingsCatalog.group(feature));
    }

    @Test void irisFogNeedsBothPinnedProvidersAndClient() {
        var feature = Feature.DH_IRIS_FOG;
        var mods = FeatureSelection.dependencies(feature);
        for (String version : List.of("3.4.1", "3.5.0")) {
            var pair = new HashMap<>(mods);
            pair.put("distanthorizons", version);
            assertEquals(List.of("dh.IrisFogMixin"), FeatureSelection.select(only(feature), pair, true).mixins(true));
            assertTrue(FeatureSelection.select(only(feature), pair, false).mixins(false).isEmpty());
        }
        assertEquals(List.of("dh.IrisFogMixin"), FeatureSelection.select(only(feature), mods, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), mods, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), mods, true).mixins(true).isEmpty());
        for (String name : mods.keySet()) {
            var changed = new HashMap<>(mods);
            changed.remove(name);
            assertTrue(FeatureSelection.select(only(feature), changed, true).mixins(true).isEmpty());
            changed.put(name, "future");
            assertTrue(assertUnavailable(() -> FeatureSelection.select(only(feature), changed, true)).mixins(true).isEmpty());
        }
        assertEquals(SettingsCatalog.Group.DH_CLIENT, SettingsCatalog.group(feature));
    }

    @Test void dhRenderLoansRemainOptionalClientOnlyAndExact() {
        var feature = Feature.DH_RENDER_RESOURCES;
        assertEquals(List.of("dh.RenderBufferWorkerMixin", "dh.RenderBufferSetupMixin", "dh.RenderBufferPoolMixin"),
                FeatureSelection.select(only(feature), Map.of("distanthorizons", "3.4.0"), true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("distanthorizons", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("distanthorizons", "future"), true));
        assertEquals(SettingsCatalog.Group.DH_CLIENT, SettingsCatalog.group(feature));
    }

    @Test void connector051RetainsOnlyReviewedRangeAdmission() {
        var feature = Feature.ROPE_CONNECTOR_RANGES;
        var supported = Map.of("create_aeronautics_throwable_rope_connector", "0.5.1", "simulated", "1.3.3");
        for (boolean client : List.of(false, true)) {
            assertTrue(FeatureSelection.select(only(feature), supported, client).enabled(feature));
            assertEquals(List.of("RopeConnectorRangeMixin"), FeatureSelection.select(only(feature), supported, client).mixins(client));
            assertTrue(FeatureSelection.select(only(), supported, client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of("simulated", "1.3.3"), client).mixins(client).isEmpty());
            for (String unreviewed : List.of("0.5.0", "0.5.2", "future")) {
                var invalid = Map.of("create_aeronautics_throwable_rope_connector", unreviewed, "simulated", "1.3.3");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), invalid, client));
            }
            var wrongSimulated = Map.of("create_aeronautics_throwable_rope_connector", "0.5.1", "simulated", "future");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), wrongSimulated, client));
        }
    }
    @Test void connectorRangesRemainOptionalAndQualifiedBeforeCommonTargetsResolve() {
        var feature = Feature.ROPE_CONNECTOR_RANGES;
        var versions = Map.of("create_aeronautics_throwable_rope_connector", "0.4.3", "simulated", "1.3.3");
        for (boolean client : List.of(false, true)) {
            var admitted = FeatureSelection.select(only(feature), versions, client);
            assertTrue(admitted.enabled(feature));
            assertEquals(List.of("RopeConnectorRangeMixin"), admitted.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of("create_aeronautics_throwable_rope_connector", "0.4.3"), client).mixins(client).isEmpty());
            var future = Map.of("create_aeronautics_throwable_rope_connector", "future", "simulated", "future");
            assertTrue(FeatureSelection.select(only(), future, client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, client));
        }
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(SettingsCatalog.Category.SHIPS, SettingsCatalog.group(feature).category);
    }
    @Test void cookeryInsertionIsOptionalCommonAndExactVersionGated() {
        var feature = Feature.COOKERY_MILLSTONE;
        for (boolean client : List.of(false, true)) {
            var admitted = FeatureSelection.select(only(feature), Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1"), client);
            assertTrue(admitted.enabled(feature));
            assertEquals(List.of("inventory.CookeryMillstoneInputMixin"), admitted.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("kaleidoscope_cookery", "future"), client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("kaleidoscope_cookery", "future"), client));
        }
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(SettingsCatalog.Category.MACHINES, SettingsCatalog.group(feature).category);
    }
    @Test void lunchBagCopiesAreIndependentCommonAndExactVersionGated() {
        var feature = Feature.COOKERY_LUNCH_BAG_COPIES;
        var versions = Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1");
        for (boolean client : List.of(false, true)) {
            var selected = FeatureSelection.select(only(feature), versions, client);
            assertTrue(selected.enabled(feature));
            assertEquals(List.of("inventory.CookeryLunchBagStackMixin", "inventory.CookeryLunchBagValueMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(), versions, client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            var future = Map.of("kaleidoscope_cookery", "future");
            assertTrue(FeatureSelection.select(only(), future, client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, client));
            assertNull(FeatureSelection.prerequisite(feature));
        }
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(SettingsCatalog.Group.COOKERY, SettingsCatalog.group(feature));
    }
    @Test void steamerContentsAreIndependentCommonAndExactVersionGated() {
        var feature = Feature.COOKERY_STEAMER_CONTENTS;
        var versions = Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1");
        for (boolean client : List.of(false, true)) {
            assertEquals(List.of("inventory.CookerySteamerItemMixin", "inventory.CookerySteamerPlacementSyncMixin"),
                    FeatureSelection.select(only(feature), versions, client).mixins(client));
            assertTrue(FeatureSelection.select(only(), versions, client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            for (String unsupported : List.of("1.6.0-neoforge+mc1.21.1", "future")) {
                var other = Map.of("kaleidoscope_cookery", unsupported);
                assertTrue(FeatureSelection.select(only(), other, client).mixins(client).isEmpty());
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), other, client));
            }
            assertNull(FeatureSelection.prerequisite(feature));
        }
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(SettingsCatalog.Group.COOKERY, SettingsCatalog.group(feature));
    }
    @Test void flexibleFlourKeepsCoupledOptionalMetadataAndIndependentOptOut() {
        var feature = Feature.COOKERY_FLEXIBLE_FLOUR;
        var exact = Map.of("kaleidoscope_cookery", "1.7.0-neoforge+mc1.21.1", "create", "6.0.10");
        for (boolean client : List.of(false, true)) {
            var admitted = FeatureSelection.select(only(feature), exact, client);
            assertTrue(admitted.enabled(feature));
            assertEquals(List.of("inventory.CookeryFlexibleFlourMixin"), admitted.mixins(client));
            assertTrue(FeatureSelection.select(only(feature), Map.of(), client).mixins(client).isEmpty());
            for (String provider : exact.keySet()) {
                assertTrue(FeatureSelection.select(only(feature), Map.of(provider, exact.get(provider)), client).mixins(client).isEmpty());
                var future = new java.util.HashMap<>(exact); future.put(provider, "future");
                assertTrue(FeatureSelection.select(only(), future, client).mixins(client).isEmpty());
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, client));
            }
        }
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        assertEquals(SettingsCatalog.Category.MACHINES, SettingsCatalog.group(feature).category);
    }
    @Test void powerGridInputRepairKeepsOptionalClientAdmissionAndIndependentOptOut() {
        var feature = Feature.POWER_GRID_KEY_MODIFIERS;
        var selected = FeatureSelection.select(only(feature), Map.of("powergrid", "0.6.2"), true);
        assertTrue(selected.enabled(feature)); assertEquals(7, selected.mixins(true).size());
        assertEquals(SettingsCatalog.Category.INTERFACE, SettingsCatalog.group(feature).category);
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("powergrid", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("powergrid", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("powergrid", "future"), true));
    }
    @Test void effortlessModifierRepairUsesActualRuntimeVersionAndNoClientTargetsOnOptOutOrServer() {
        var feature = Feature.EFFORTLESS_KEY_MODIFIERS;
        var selected = FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "4.2"), true);
        assertTrue(selected.enabled(feature)); assertEquals(7, selected.mixins(true).size());
        assertEquals(SettingsCatalog.Category.INTERFACE, SettingsCatalog.group(feature).category);
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("effortlessbuilding", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("effortlessbuilding", "future"), true));
    }

    @Test void ipnTextProtectionRequiresExactClientPairAndKeepsOptOutAndOptionalSearchProvider() {
        var feature = Feature.IPN_TEXT_INPUT;
        var versions = Map.of("inventoryprofilesnext", "2.2.5", "libipn", "6.6.3");
        assertTrue(FeatureSelection.select(only(feature), versions, true).enabled(feature));
        assertEquals(6, FeatureSelection.select(only(feature), versions, true).mixins(true).size());
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("inventoryprofilesnext", "2.2.5"), true).mixins(true).isEmpty());
        var unsupported = Map.of("inventoryprofilesnext", "future", "libipn", "future", "emi", "future");
        assertTrue(FeatureSelection.select(only(), unsupported, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), unsupported, false).mixins(false).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), unsupported, true));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                Map.of("inventoryprofilesnext", "2.2.5", "libipn", "6.6.3", "emi", "future"), true));
        assertTrue(FeatureSelection.select(only(feature), Map.of("inventoryprofilesnext", "2.2.5", "libipn", "6.6.3",
                "emi", "1.1.24+1.21.1+neoforge"), true).enabled(feature));
        assertEquals(SettingsCatalog.Category.INVENTORY, SettingsCatalog.group(feature).category);
    }
    @Test void typedDefinitionsRequireOnlyThePinnedClientOwnerAndRespectOptOut() {
        var feature = Feature.ITEM_DEFINITIONS;
        var selected = FeatureSelection.select(only(feature), Map.of("modefite", "1.0.1+1.21.1"), true);
        assertTrue(selected.enabled(feature));
        assertEquals(6, selected.mixins(true).size());
        assertTrue(selected.mixins(true).contains("client.definitions.DefinitionRenderingMixin"));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("modefite", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("modefite", "future"), true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), Map.of("modefite", "future"), true));
    }
    @Test void modernModelRotationsAreClientOnlyAndRespectOptionalVersionAndOptOut() {
        var feature = Feature.MODEL_ROTATIONS;
        assertEquals(List.of("client.MultiAxisModelMixin"), FeatureSelection.select(only(feature), Map.of("modefite", "1.0.1+1.21.1"), true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("modefite", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("modefite", "future"), true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), Map.of("modefite", "future"), true));
    }
    @Test void trialAliasInteropRequiresOnlyTheTwoPinnedOwners() {
        var versions=Map.of("variantsandventures","1.0.30","lithostitched","1.8.1");
        for(boolean client:List.of(false,true)) {
            var selected=FeatureSelection.select(only(Feature.VARIANT_TRIAL_ALIASES),versions,client);
            assertTrue(selected.enabled(Feature.VARIANT_TRIAL_ALIASES));
            assertEquals(List.of("encounters.VariantsTrialAliasesMixin"),selected.mixins(client));
            assertTrue(FeatureSelection.select(only(Feature.VARIANT_TRIAL_ALIASES),Map.of("variantsandventures","1.0.30"),client).mixins(client).isEmpty());
            assertDoesNotThrow(()->FeatureSelection.select(only(),Map.of("variantsandventures","future","lithostitched","future"),client));
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(Feature.VARIANT_TRIAL_ALIASES),Map.of("variantsandventures","1.0.30","lithostitched","future"),client));
        }
    }

    @Test void encountersKeepTheirIndependentMetadataAndHostBoundaries() {
        for(boolean client:List.of(false,true)) {
            var patrol=FeatureSelection.select(only(Feature.PATROL_CHANCE),Map.of(),client);
            assertEquals(java.util.Set.of(Feature.PATROL_CHANCE),patrol.active());
            assertEquals(List.of("encounters.PatrolChanceMixin"),patrol.mixins(client));
            var variants=Map.of("variantsandventures","1.0.30");
            assertTrue(FeatureSelection.select(only(Feature.VARIANT_SPAWNERS),variants,client).enabled(Feature.VARIANT_SPAWNERS));
            assertTrue(FeatureSelection.select(only(Feature.VARIANT_SPAWNERS),Map.of(),client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(Feature.MURK_WATER),variants,client).mixins(client).isEmpty());
            var host=Map.of("variantsandventures","1.0.30","sky_archipelago","1.4");
            assertTrue(FeatureSelection.select(only(Feature.TERRAIN,Feature.MURK_WATER),host,client).enabled(Feature.MURK_WATER));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN,Feature.MURK_WATER),Map.of("sky_archipelago","1.4"),client).enabled(Feature.MURK_WATER));
            assertDoesNotThrow(()->FeatureSelection.select(only(),Map.of("variantsandventures","future"),client));
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(Feature.VARIANT_SPAWNERS),Map.of("variantsandventures","future"),client));
        }
    }

    @Test void constructCoverageIsIndependentOfIrisAndSelectsNoServerOrAbsentTargets() {
        var feature = Feature.CONSTRUCT_COVERAGE;
        var mods = Map.of("ssrd", "1.8.8", "sable", "2.0.6", "distanthorizons", "3.4.0");
        var selected = FeatureSelection.select(only(feature), mods, true);
        assertTrue(selected.enabled(feature));
        assertTrue(selected.mixins(true).contains("dh.CoverageTransformMixin"));
        assertTrue(selected.mixins(true).contains("client.ConstructCoverageDrawMixin"));
        for (String absent : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(absent);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
        }
        var future = Map.of("ssrd", "future", "sable", "future", "distanthorizons", "future");
        assertTrue(FeatureSelection.select(only(feature), future, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, true));
    }



    @Test void irisHandEffectsRetainIndependentClientAdmission() {
        var feature = Feature.HAND_EFFECTS;
        var mods = Map.of("iris", "1.8.14-beta.1+mc1.21.1", "hmioutline", "2.4.0+mc1.21.1");
        assertTrue(FeatureSelection.select(only(feature), mods, true).enabled(feature));
        for (String absent : mods.keySet()) {
            var missing = new HashMap<>(mods); missing.remove(absent);
            assertTrue(FeatureSelection.select(only(feature), missing, true).mixins(true).isEmpty());
        }
        var future = Map.of("iris", "future", "hmioutline", "future");
        assertTrue(FeatureSelection.select(only(feature), future, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), future, true));
    }



    @Test void mainMenuIdentityIsOptionalAndPhysicalClientOnlyWithoutContentMods() {
        var settings = only(Feature.MAIN_MENU_IDENTITY);
        assertTrue(Feature.MAIN_MENU_IDENTITY.defaultEnabled);
        assertEquals(List.of("client.MainMenuBrandingMixin", "client.MainMenuLayoutMixin"), FeatureSelection.select(settings, Map.of(), true).mixins(true));
        assertTrue(FeatureSelection.select(settings, Map.of(), false).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, Map.of(), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of(), true).mixins(true).isEmpty());
    }
    @Test void floeWaterLayersRequireBothOptionalOwnersWithoutRequiringTemperature() {
        var mods=Map.of("sky_archipelago","1.4","dynamicwaters","13.1.0");
        var settings=only(Feature.TERRAIN,Feature.DYNAMIC_WATERS,Feature.WATER_SPAWNS);
        for(boolean client:List.of(false,true)) {
            assertTrue(FeatureSelection.select(settings,mods,client).mixins(client).contains("water.FloeWaterLevelMixin"));
            assertFalse(FeatureSelection.select(settings,Map.of("sky_archipelago","1.4"),client).mixins(client).contains("water.FloeWaterLevelMixin"));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN,Feature.DYNAMIC_WATERS),mods,client).mixins(client).contains("water.FloeWaterLevelMixin"));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN,Feature.WATER_SPAWNS),mods,client).mixins(client).contains("water.FloeWaterLevelMixin"));
        }
    }
    @Test void sableTemperatureCoordinatesAreIndependentOfDynamicWaters() {
        var mods=Map.of("sky_archipelago","1.4","sable","2.0.6");
        for(boolean client:List.of(false,true)) {
            var settings=only(Feature.TERRAIN,Feature.CLIMATE,Feature.SABLE_CLIMATE);
            var selected=FeatureSelection.select(settings,mods,client);
            assertTrue(selected.enabled(Feature.SABLE_CLIMATE));
            assertTrue(selected.mixins(client).contains("SableClimateMixin"));
            assertFalse(selected.enabled(Feature.DYNAMIC_WATERS));
            assertFalse(FeatureSelection.select(settings,Map.of("sky_archipelago","1.4"),client).mixins(client).contains("SableClimateMixin"));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN,Feature.SABLE_CLIMATE),mods,client).enabled(Feature.SABLE_CLIMATE));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN,Feature.CLIMATE),mods,client).mixins(client).contains("SableClimateMixin"));
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(settings,Map.of("sky_archipelago","1.4","sable","future"),client));
        }
    }

    @Test void wayfinderAdmitsOnlyTheInspectedOptionalSableFrameApi() {
        for (boolean client : List.of(false,true)) {
            assertTrue(FeatureSelection.select(only(Feature.WAYFINDER),Map.of(),client).enabled(Feature.WAYFINDER));
            assertTrue(FeatureSelection.select(only(Feature.WAYFINDER),Map.of("sable","2.0.6"),client).enabled(Feature.WAYFINDER));
            assertThrows(IllegalStateException.class,() -> FeatureSelection.select(only(Feature.WAYFINDER),Map.of("sable","future"),client));
            assertDoesNotThrow(() -> FeatureSelection.select(only(),Map.of("sable","future"),client));
        }
    }
    @Test void ftbAlternativesUseOnlyTheOptionalCommonApi() {
        var feature = Feature.FTB_ITEM_FILTERS;
        for (boolean client : List.of(false, true)) {
            var selected = FeatureSelection.select(only(feature), Map.of("ftbquests", "2101.1.38"), client);
            assertEquals(java.util.Set.of(feature), selected.active());
            assertTrue(selected.mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(only(feature), Map.of(), client).enabled(feature));
            assertFalse(FeatureSelection.select(only(), Map.of("ftbquests", "future"), client).enabled(feature));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("ftbquests", "future"), client));
        }
    }

    @Test void regionalLocateGuidanceRequiresBothAWorldProviderAndBoundedSearch() {
        var mods = Map.of("skyweave", "0.1.0-SNAPSHOT");
        var both = only(Feature.STRUCTURE_LOCATION, Feature.STRUCTURE_COMMAND);
        for (boolean client : List.of(false, true)) {
            var eligible = FeatureSelection.select(both, mods, client);
            assertTrue(eligible.enabled(Feature.STRUCTURE_COMMAND));
            assertEquals(Feature.STRUCTURE_LOCATION, eligible.activePrerequisite(Feature.STRUCTURE_COMMAND));
            assertTrue(eligible.mixins(client).contains("StructureCommandMixin"));
            assertFalse(eligible.mixins(client).contains("GeneratorProfileMixin"));
            assertFalse(FeatureSelection.select(both, Map.of(), client).enabled(Feature.STRUCTURE_COMMAND));
            var noSearch = FeatureSelection.select(only(Feature.STRUCTURE_COMMAND), mods, client);
            assertEquals(List.of("terrain.structure_location"), noSearch.reasons().get(Feature.STRUCTURE_COMMAND).details());
            for (Feature single : List.of(Feature.STRUCTURE_LOCATION, Feature.STRUCTURE_COMMAND)) {
                assertFalse(FeatureSelection.select(only(single), mods, client).mixins(client).contains("StructureCommandMixin"));
            }
        }
    }

    @Test void regionalStartsUseTheNativeSearchInventoryWithoutArchipelagoRelocation() {
        var mods = Map.of("skyweave", "0.1.0-SNAPSHOT", "c2me_rewrites_chunkio", "0.4.0-alpha.0.124+1.21.1");
        for (boolean client : List.of(false, true)) {
            var scan = only(Feature.STRUCTURE_LOCATION, Feature.C2ME_SEARCH);
            assertTrue(FeatureSelection.select(scan, Map.of(), client).mixins(client).isEmpty());
            var selected = FeatureSelection.select(scan, mods, client);
            var hooks = selected.mixins(client);
            assertTrue(hooks.containsAll(List.of("C2meSearchWorkerMixin", "C2meSearchStorageMixin", "PlacementSaltAccessor",
                    "StructureSearchChunksAccess", "StructureSearchStorageMixin", "StructureRegionStorageAccess",
                    "TemplatePoolSearchAccess", "JigsawSearchAccess", "StructureSearchCacheAccess")));
            assertEquals(hooks.size(), hooks.stream().distinct().count());
            assertFalse(hooks.contains("StructureLocateCheckMixin"));
            assertFalse(hooks.contains("GeneratorProfileMixin"));
            assertFalse(FeatureSelection.select(only(Feature.C2ME_SEARCH), mods, client).enabled(Feature.C2ME_SEARCH));
        }
    }

    @Test void c2meStorageHooksRequireTheExactOptionalBackendAndTerrain() {
        var feature = Feature.C2ME_SEARCH;
        var mods = Map.of("sky_archipelago", "1.4", "c2me_rewrites_chunkio", "0.4.0-alpha.0.124+1.21.1");
        for (boolean client : List.of(false, true)) {
            var selected = FeatureSelection.select(only(Feature.TERRAIN, feature), mods, client);
            assertTrue(selected.enabled(feature));
            assertTrue(selected.mixins(client).containsAll(List.of("C2meSearchWorkerMixin", "C2meSearchStorageMixin")));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN), mods, client).mixins(client).contains("C2meSearchWorkerMixin"));
            assertFalse(FeatureSelection.select(only(feature), mods, client).enabled(feature));
            assertFalse(FeatureSelection.select(only(Feature.TERRAIN, feature), Map.of("sky_archipelago", "1.4"), client).enabled(feature));
        }
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(Feature.TERRAIN, feature),
                Map.of("sky_archipelago", "1.4", "c2me_rewrites_chunkio", "future"), false));
        assertDoesNotThrow(() -> FeatureSelection.select(only(Feature.TERRAIN),
                Map.of("sky_archipelago", "1.4", "c2me_rewrites_chunkio", "future"), false));
    }
    @Test void hoofprintZoomIsPhysicalClientOnlyAndIndependentOfTerrain() {
        var feature = Feature.HOOFPRINT_ZOOM;
        var versions = Map.of("hoofprint", "1.3.0_1.21", "surveyor", "1.2.4_1.21", "connector", "2.0.0-beta.17+1.21.1");
        assertEquals(java.util.Set.of(feature), FeatureSelection.select(only(feature), versions, true).active());
        assertEquals(List.of("client.HoofprintZoomMixin"), FeatureSelection.select(only(feature), versions, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), versions, false).active().isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).active().isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("hoofprint", "future"), true).active().isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature),
                Map.of("hoofprint", "future", "surveyor", "1.2.4_1.21", "connector", "2.0.0-beta.17+1.21.1"), true));
    }
    @Test void accessAndCommandPolicyRequireTerrainOnBothLogicalServerHosts() {
        var settings = only(Feature.TERRAIN, Feature.NETHER_ACCESS, Feature.STRUCTURE_COMMAND);
        for (boolean client : new boolean[]{false,true}) {
            var selected = FeatureSelection.select(settings, Map.of("sky_archipelago","1.4"), client);
            assertTrue(selected.enabled(Feature.NETHER_ACCESS));
            assertTrue(selected.enabled(Feature.STRUCTURE_COMMAND));
            assertTrue(selected.mixins(client).contains("ClosedDimensionLoginMixin"));
            assertFalse(FeatureSelection.select(only(Feature.NETHER_ACCESS, Feature.STRUCTURE_COMMAND),
                    Map.of("sky_archipelago","1.4"), client).enabled(Feature.NETHER_ACCESS));
        }
    }

    @Test void ftbCreativeReturnIsClientOnlyAndDoesNotRequireQuestOrInventoryMods() {
        var feature = Feature.FTB_CREATIVE_RETURN;
        var versions = Map.of("ftblibrary", "2101.1.39");
        assertEquals(java.util.Set.of(feature), FeatureSelection.select(only(feature), versions, true).active());
        assertEquals(java.util.List.of("client.FtbCreativeReturnMixin"), FeatureSelection.select(only(feature), versions, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).active().isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("ftblibrary", "future"), false).active().isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("ftblibrary", "future"), true).active().isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), Map.of("ftblibrary", "future"), true));
    }

    @Test void hutSupportHookRequiresTheQualifiedOptionalMod() {
        var settings = only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.YUNG_STRUCTURES, Feature.YUNG_WITCH_HUTS);
        var base = Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9");
        assertFalse(FeatureSelection.select(settings, base, false).mixins(false).contains("YungHutSupportMixin"));
        var mods = new HashMap<>(base); mods.put("betterwitchhuts", "1.21.1-NeoForge-4.1.1");
        assertTrue(FeatureSelection.select(settings, mods, false).mixins(false).contains("YungHutSupportMixin"));
        assertTrue(FeatureSelection.select(settings, mods, true).mixins(true).contains("YungHutSupportMixin"));
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.YUNG_STRUCTURES), mods, false)
                .mixins(false).contains("YungHutSupportMixin"));
    }
    @Test void mineshaftBridgeRequiresItsNativeOwnerAndGeneralYungPolicy() {
        var mods = Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9", "bettermineshafts", "1.21.1-NeoForge-5.1.1");
        var enabled = only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.YUNG_STRUCTURES, Feature.YUNG_MINESHAFTS);
        assertTrue(FeatureSelection.select(enabled, mods, false).mixins(false).contains("YungMineshaftEntranceMixin"));
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.YUNG_MINESHAFTS), mods, false)
                .enabled(Feature.YUNG_MINESHAFTS));
        assertFalse(FeatureSelection.select(enabled, Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9"), false)
                .mixins(false).contains("YungMineshaftEntranceMixin"));
    }
    @Test void yungBridgeUsesOnlyQualifiedOptionalTargets() {
        var enabled = only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.YUNG_STRUCTURES);
        assertFalse(FeatureSelection.select(enabled, Map.of("sky_archipelago", "1.4"), false).enabled(Feature.YUNG_STRUCTURES));
        var mods = Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.1.9");
        assertTrue(FeatureSelection.select(enabled, mods, false).mixins(false).contains("YungStructureMixin"));
        assertTrue(FeatureSelection.select(enabled, mods, false).mixins(false).contains("StructureLocateCheckMixin"));
        assertEquals(1, FeatureSelection.select(only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.YUNG_STRUCTURES,
                Feature.STRUCTURE_LOCATION), mods, false).mixins(false).stream().filter("StructureLocateCheckMixin"::equals).count());
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.YUNG_STRUCTURES), mods, false).enabled(Feature.YUNG_STRUCTURES));
        var future = Map.of("sky_archipelago", "1.4", "yungsapi", "1.21.1-NeoForge-5.2.0");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(enabled, future, false));
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION), future, false)
                .mixins(false).contains("YungStructureMixin"));
        var optionalFuture = new HashMap<>(mods); optionalFuture.put("betterdeserttemples", "1.21.1-NeoForge-4.2.0");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(enabled, optionalFuture, false));
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION), optionalFuture, false)
                .mixins(false).contains("YungReplacementMixin"));
    }
    @Test void lithostitchedBridgeRequiresTheOwnedPolicyAndExactOptionalLibrary() {
        var settings = only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION, Feature.LITHOSTITCHED_STRUCTURES);
        assertFalse(FeatureSelection.select(settings, Map.of("sky_archipelago", "1.4"), false).enabled(Feature.LITHOSTITCHED_STRUCTURES));
        var selected = FeatureSelection.select(settings, Map.of("sky_archipelago", "1.4", "lithostitched", "1.8.1"), false);
        assertTrue(selected.enabled(Feature.LITHOSTITCHED_STRUCTURES));
        assertTrue(selected.mixins(false).contains("LithostitchedStructureMixin"));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings,
                Map.of("sky_archipelago", "1.4", "lithostitched", "1.8.2"), false));
        var disabled = only(Feature.TERRAIN, Feature.STRUCTURE_DISTRIBUTION);
        assertFalse(FeatureSelection.select(disabled, Map.of("sky_archipelago", "1.4", "lithostitched", "1.8.2"), false)
                .mixins(false).contains("LithostitchedStructureMixin"));
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN, Feature.LITHOSTITCHED_STRUCTURES),
                Map.of("sky_archipelago", "1.4", "lithostitched", "1.8.1"), false).enabled(Feature.LITHOSTITCHED_STRUCTURES));
    }
    @Test void structureDistributionNeedsOnlyTheOwnedTerrainAndSkyArchipelago() {
        var feature = Feature.STRUCTURE_DISTRIBUTION;
        assertTrue(feature.defaultEnabled);
        var enabled = FeatureSelection.select(only(Feature.TERRAIN, feature), Map.of("sky_archipelago", "1.4"), false);
        assertTrue(enabled.enabled(feature));
        assertTrue(enabled.mixins(false).contains("StructurePolicyPortalHeightMixin"));
        assertTrue(FeatureSelection.select(only(Feature.TERRAIN, feature), Map.of(), false).active().isEmpty());
        assertFalse(FeatureSelection.select(only(feature), Map.of("sky_archipelago", "1.4"), false).enabled(feature));
        assertTrue(FeatureSelection.select(only(), Map.of("sky_archipelago", "future"), false).mixins(false).isEmpty());
    }

    @Test void uiShadowPoliciesNeedOnlyIrisAndCanBeSelectedIndependently() {
        for (Feature feature : java.util.List.of(Feature.TEXT_DISPLAY_SHADOW, Feature.NAMETAG_SHADOW)) {
            assertTrue(feature.defaultEnabled);
            var versions = FeatureSelection.dependencies(feature);
            assertEquals(java.util.Set.of("iris"), versions.keySet());
            var selected = FeatureSelection.select(only(feature), versions, true);
            assertEquals(java.util.Set.of(feature), selected.active());
            assertEquals(1, selected.mixins(true).size());
            assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of("iris", "future"), false).mixins(false).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("iris", "future"), true).mixins(true).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("iris", "future"), true));
        }
    }
    @Test void textLightingHasIndependentEmittersAndOneSharedClientBackend() {
        var iris = Map.of("iris", "1.8.14-beta.1+mc1.21.1");
        for (var feature : java.util.List.of(Feature.TEXT_DISPLAY_LIGHTING, Feature.NAMETAG_LIGHTING)) {
            var selected = FeatureSelection.select(only(feature), iris, true);
            assertEquals(java.util.Set.of(feature), selected.active());
            assertEquals(3, selected.mixins(true).size());
            assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
            assertTrue(FeatureSelection.select(only(feature), iris, false).mixins(false).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("iris", "future"), true).mixins(true).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), Map.of("iris", "future"), true));
        }
        var both = FeatureSelection.select(only(Feature.TEXT_DISPLAY_LIGHTING, Feature.NAMETAG_LIGHTING), iris, true);
        assertEquals(4, both.mixins(true).size());
        assertEquals(1, both.mixins(true).stream().filter(m -> m.equals("client.WorldTextPipelineMixin")).count());
        assertEquals(1, both.mixins(true).stream().filter(m -> m.equals("client.WorldTextShaderMixin")).count());
        assertFalse(both.enabled(Feature.TEXT_DISPLAY_SHADOW));
        assertFalse(both.enabled(Feature.NAMETAG_SHADOW));
    }

    @Test void linearCopiedMaterialsHaveIndependentBoundedClientAdmission() {
        var feature=Feature.LINEAR_COPYCAT_MATERIALS;assertTrue(feature.defaultEnabled);
        var versions=new HashMap<>(FeatureSelection.dependencies(feature));
        for(var linear:java.util.List.of("1.3.5","1.3.6"))for(var create:java.util.List.of("6.0.10","6.0.11")){
            versions.put("linearbearing",linear);versions.put("create",create);
            var selected=FeatureSelection.select(only(feature),versions,true);
            assertEquals(java.util.List.of("client.LinearCopycatMaterialsMixin"),selected.mixins(true));
            assertTrue(FeatureSelection.select(only(feature),versions,false).active().isEmpty());
        }
        for(var entry:java.util.Map.of("linearbearing","1.4.0","create","6.1.0","minecraft","1.21.2").entrySet()){
            var unsupported=new HashMap<>(FeatureSelection.dependencies(feature));unsupported.put(entry.getKey(),entry.getValue());
            assertTrue(FeatureSelection.select(only(feature),unsupported,true).active().isEmpty());
            assertTrue(FeatureSelection.select(only(),unsupported,true).mixins(true).isEmpty());
            unsupported.remove(entry.getKey());assertTrue(FeatureSelection.select(only(feature),unsupported,true).mixins(true).isEmpty());
        }
        versions.put("linearbearing","1.3.6-beta.1");assertTrue(FeatureSelection.select(only(feature),versions,true).active().isEmpty());
    }

    @Test void glassBackfacesAreIndependentDefaultOnClientAdapters() {
        for (var feature : java.util.List.of(Feature.CREATE_BACKFACES, Feature.FUSION_BACKFACES,
                Feature.CREATE_COPYCAT_BACKFACES, Feature.COPYCATS_BACKFACES,
                Feature.CONFECTIONERY_BACKFACES, Feature.BUBBLE_GUM_BACKFACES,
                Feature.ORNATE_GRATE_BACKFACES, Feature.INDUSTRIAL_GRATING_BACKFACES)) {
            assertTrue(feature.defaultEnabled);
            var supported = FeatureSelection.dependencies(feature);
            assertTrue(FeatureSelection.select(only(feature), supported, true).enabled(feature));
            assertTrue(FeatureSelection.select(only(feature), supported, false).active().isEmpty());
            assertTrue(FeatureSelection.select(only(feature), Map.of(), true).active().isEmpty());
            var future = new HashMap<>(supported);
            future.replaceAll((key, value) -> "future");
            assertTrue(FeatureSelection.select(only(), future, true).active().isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, true));
        }
    }

    @Test void hangingLanternDefaultsOnAndNeedsOnlyMacawOnEitherSide() {
        assertTrue(Feature.MACAW_LANTERN.defaultEnabled);
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(only(Feature.MACAW_LANTERN), Map.of("mcwbridges", "3.1.2"), client);
            assertTrue(selected.enabled(Feature.MACAW_LANTERN));
            assertEquals(java.util.List.of("macaw.BridgeLanternShapeMixin", "macaw.ClipModeAccessor", "macaw.LanternRayMixin"), selected.mixins(client));
            assertTrue(FeatureSelection.select(only(Feature.MACAW_LANTERN), Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("mcwbridges", "future"), client).active().isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(Feature.MACAW_LANTERN),
                    Map.of("mcwbridges", "future"), client));
        }
    }

    @Test void constructLanternPickingReplacesOnlyTheQualifiedGlobalHook() {
        var settings = only(Feature.MACAW_LANTERN, Feature.MACAW_LANTERN_SABLE);
        var supported = Map.of("mcwbridges", "3.1.2", "sable", "2.0.6");
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(settings, supported, client);
            assertTrue(selected.enabled(Feature.MACAW_LANTERN_SABLE));
            assertTrue(selected.mixins(client).contains("macaw.SableLanternRayMixin"));
            assertFalse(selected.mixins(client).contains("macaw.LanternRayMixin"));
            var absent = FeatureSelection.select(settings, Map.of("mcwbridges", "3.1.2"), client);
            assertFalse(absent.enabled(Feature.MACAW_LANTERN_SABLE));
            assertTrue(absent.mixins(client).contains("macaw.LanternRayMixin"));
            assertFalse(FeatureSelection.select(only(Feature.MACAW_LANTERN_SABLE), supported, client)
                    .enabled(Feature.MACAW_LANTERN_SABLE));
            var future = Map.of("mcwbridges", "3.1.2", "sable", "future");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, future, client));
            assertFalse(FeatureSelection.select(only(Feature.MACAW_LANTERN), future, client)
                    .mixins(client).contains("macaw.SableLanternRayMixin"));
        }
    }

    @Test void propertyWriterRequiresBothExactOptionalDependenciesOnEitherSide() {
        var policy = only(Feature.BETTER_VILLAGE_CONFIG);
        for (boolean client : new boolean[]{false, true}) {
            assertTrue(FeatureSelection.select(policy, Map.of(), client).mixins(client).isEmpty());
            assertTrue(FeatureSelection.select(policy, Map.of("libraryferret", "future"), client).mixins(client).isEmpty());
            assertEquals(java.util.List.of("BetterVillageConfigMixin"), FeatureSelection.select(policy,
                    Map.of("libraryferret", "4.0.0", "bettervillage", "3.3.1"), client).mixins(client));
            var future = Map.of("libraryferret", "future", "bettervillage", "3.3.1");
            assertTrue(FeatureSelection.select(only(), future, client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(policy, future, client));
        }
    }

    @Test void prerequisitesPrecedeTheirDependents() {
        for (var feature : Feature.values()) {
            var prerequisite = FeatureSelection.prerequisite(feature);
            if (prerequisite != null) assertTrue(prerequisite.ordinal() < feature.ordinal(), feature.key);
        }
    }

    @Test void rotatedGlassNeedsOnlyRechiseledAndOnlyOnClients() {
        var settings = only(Feature.RECHISELED_GLASS);
        var selected = FeatureSelection.select(settings, Map.of("rechiseled", "1.2.6"), true);
        assertEquals(java.util.List.of("client.RechiseledGlassCullingMixin"), selected.mixins(true));
        assertTrue(FeatureSelection.select(settings, Map.of("create", "6.0.10", "fusion", "1.3.16"), true).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, Map.of("rechiseled", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("rechiseled", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, Map.of("rechiseled", "future"), true));
    }
    @Test void windowCullingIsCreateOnlyAndPhysicalClientOnly() {
        var settings = only(Feature.CREATE_WINDOWS);
        var selected = FeatureSelection.select(settings, Map.of("create", "6.0.10"), true);
        assertTrue(selected.enabled(Feature.CREATE_WINDOWS));
        assertEquals(java.util.List.of("client.CreateWindowCullingMixin"), selected.mixins(true));
        assertTrue(FeatureSelection.select(settings, Map.of("create", "6.0.10", "fusion", "future",
                "rechiseled", "future", "rechiseledcreate", "future"), true).enabled(Feature.CREATE_WINDOWS));
        for (var absent : java.util.List.of(Map.<String, String>of(),
                Map.of("fusion", "1.3.16", "rechiseled", "1.2.6", "rechiseledcreate", "1.1.1")))
            assertTrue(FeatureSelection.select(settings, absent, true).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, Map.of("create", "future"), false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("create", "future"), true).mixins(true).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, Map.of("create", "future"), true));
    }
    @Test void overviewNamesEveryConfigurableFeature() throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/skyweave_compat/lang/en_us.json")) {
            assertNotNull(stream);
            var labels = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream,
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (var feature : Feature.values()) {
                var key = "skyweave_compat.configuration.feature." + feature.key;
                assertTrue(labels.has(key) && !labels.get(key).getAsString().isBlank(), key);
            }
        }
    }
    @Test void constructRecoveryRequiresBothTargetsAndSupportsIntegratedServers() {
        var settings = only(Feature.SABLE_GRAVES);
        for (boolean client : new boolean[]{true, false}) {
            assertTrue(FeatureSelection.select(settings, Map.of("sable", "2.0.6", "yigd", "2.0.13"), client)
                    .enabled(Feature.SABLE_GRAVES));
            assertTrue(FeatureSelection.select(settings, Map.of("sable", "2.0.6"), client).active().isEmpty());
            assertTrue(FeatureSelection.select(settings, Map.of("yigd", "2.0.13"), client).active().isEmpty());
            assertTrue(FeatureSelection.select(only(), Map.of("sable", "future", "yigd", "future"), client).active().isEmpty());
        }
    }
    @Test void radioTimelineNeedsOnlyTheAudioPairOnPhysicalClients() {
        var settings = only(Feature.AUDIO_TIMELINE);
        var versions = Map.of("analogaudio", "0.1.6", "analoglib", "0.1.1");
        assertTrue(FeatureSelection.select(settings, versions, true).enabled(Feature.AUDIO_TIMELINE));
        assertTrue(FeatureSelection.select(settings, versions, false).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, Map.of("analogaudio", "0.1.6"), true).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, Map.of("analoglib", "0.1.1"), true).active().isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("analoglib", "future", "analogaudio", "future"), true).active().isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings,
                Map.of("analoglib", "future", "analogaudio", "0.1.6"), true));
    }
    @Test void audioAdaptersRefuseWithdrawnVersionsUnlessDisabled() {
        var withdrawn = Map.of("analogaudio", "0.1.5-hotfix.1", "analoglib", "0.1.0", "create", "6.0.10");
        for (var feature : List.of(Feature.AUDIO_TIMELINE, Feature.ANALOG_AUDIO)) {
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), withdrawn, true));
            assertTrue(FeatureSelection.select(only(), withdrawn, true).active().isEmpty());
        }
        assertTrue(FeatureSelection.select(only(Feature.AUDIO_TIMELINE), withdrawn, false).active().isEmpty());
    }
    @Test void hydraulicBodyBindingIsIndependentOfInteractionPolicyAndForeignClasses() {
        var feature = Feature.LINKAGE_JOINT_BODIES;
        var versions = Map.of("aeronautics_utility_objects", "0.2.9", "sable", "2.0.6");
        for (boolean client : List.of(false, true)) {
            assertEquals(List.of("linkage.HydraulicJointBodiesMixin"),
                    FeatureSelection.select(only(feature), versions, client).mixins(client));
            for (var dependency : versions.keySet()) {
                var partial = new HashMap<>(versions); partial.remove(dependency);
                assertTrue(FeatureSelection.select(only(feature), partial, client).mixins(client).isEmpty());
                var future = new HashMap<>(versions); future.put(dependency, "future");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, client));
                assertTrue(FeatureSelection.select(only(), future, client).mixins(client).isEmpty());
            }
        }
        assertEquals(SettingsCatalog.Group.LINKAGE, SettingsCatalog.group(feature));
    }
    @Test void linkageRequiresItsCompletePairAndKeepsJadeIndependent() {
        var settings = only(Feature.LINKAGE_INTERACTIONS, Feature.LINKAGE_JADE);
        var versions = new HashMap<>(Map.of("aeronautics_utility_objects", "0.2.9", "create", "6.0.10",
                "sable", "2.0.6", "simulated", "1.3.3", "jade", "15.10.6+neoforge"));
        for (boolean client : new boolean[]{false, true}) {
            var selection = FeatureSelection.select(settings, versions, client);
            assertTrue(selection.enabled(Feature.LINKAGE_INTERACTIONS));
            assertTrue(selection.enabled(Feature.LINKAGE_JADE));
            assertEquals(client, selection.mixins(client).contains("client.LinkageRodInputMixin"));
        }
        versions.remove("jade");
        assertFalse(FeatureSelection.select(settings, versions, false).enabled(Feature.LINKAGE_JADE));
        assertTrue(FeatureSelection.select(settings, versions, false).enabled(Feature.LINKAGE_INTERACTIONS));
        versions.remove("simulated");
        assertTrue(FeatureSelection.select(settings, versions, false).active().isEmpty());
        versions.put("simulated", "future");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, false));
        assertTrue(FeatureSelection.select(only(), versions, false).active().isEmpty());
        versions.remove("aeronautics_utility_objects");
        assertTrue(FeatureSelection.select(settings, versions, false).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, Map.of(), true).active().isEmpty());
    }
    @Test void linearGuidanceRequiresItsApisAndAnActiveCarriageAdapter() {
        var versions = new HashMap<>(Map.of("linearbearing", "1.3.5", "create", "6.0.10",
                "sable", "2.0.6", "simulated", "1.3.3", "ponder", "1.0.87+mc1.21.1", "jade", "15.10.6+neoforge"));
        var settings = only(Feature.LINEAR_CARRIAGE, Feature.LINEAR_PONDER, Feature.LINEAR_JADE);
        assertTrue(FeatureSelection.select(settings, versions, true).enabled(Feature.LINEAR_PONDER));
        assertTrue(FeatureSelection.select(settings, versions, false).enabled(Feature.LINEAR_JADE));
        assertFalse(FeatureSelection.select(settings, versions, false).enabled(Feature.LINEAR_PONDER));
        assertTrue(FeatureSelection.select(only(Feature.LINEAR_PONDER, Feature.LINEAR_JADE), versions, true).active().isEmpty());
        versions.remove("jade");
        assertFalse(FeatureSelection.select(settings, versions, true).enabled(Feature.LINEAR_JADE));
        versions.put("jade", "future");
        assertFalse(FeatureSelection.select(only(Feature.LINEAR_CARRIAGE, Feature.LINEAR_PONDER), versions, true).enabled(Feature.LINEAR_JADE));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, true));
        versions.remove("ponder");
        assertFalse(FeatureSelection.select(only(Feature.LINEAR_CARRIAGE, Feature.LINEAR_PONDER), versions, true).enabled(Feature.LINEAR_PONDER));
    }
    @Test void linearMachineryNeedsItsOwnApisAndSurvivesStandaloneFixCoexistence() {
        var settings = only(Feature.LINEAR_BOOTSTRAP, Feature.LINEAR_CARRIAGE, Feature.LINEAR_TRANSMISSION, Feature.LINEAR_GYRO);
        var versions = new HashMap<>(Map.of("linearbearing", "1.3.5", "linearbearingsfix", "1.0.3",
                "create", "6.0.10", "sable", "2.0.6", "simulated", "1.3.3"));
        for (boolean client : new boolean[]{false, true}) {
            var selection = FeatureSelection.select(settings, versions, client);
            assertEquals(java.util.Set.of(Feature.LINEAR_CARRIAGE, Feature.LINEAR_TRANSMISSION, Feature.LINEAR_GYRO), selection.active());
            assertEquals(8, selection.mixins(client).size());
        }
        versions.remove("simulated");
        var noSpringApi = FeatureSelection.select(settings, versions, false);
        assertFalse(noSpringApi.enabled(Feature.LINEAR_TRANSMISSION));
        assertFalse(noSpringApi.enabled(Feature.LINEAR_CARRIAGE));
        assertTrue(noSpringApi.enabled(Feature.LINEAR_GYRO));
        versions.remove("sable");
        assertTrue(FeatureSelection.select(settings, versions, false).active().isEmpty());
        versions.replaceAll((id, version) -> "future");
        assertTrue(FeatureSelection.select(only(), versions, false).active().isEmpty());
    }
    @Test void linearBootstrapIsOptionalAndDefersOnlyItsOverlappingRepairs() {
        var settings = only(Feature.LINEAR_BOOTSTRAP);
        var versions = new HashMap<>(Map.of("linearbearing", "1.3.5"));
        assertEquals(java.util.List.of("linear.LinearBootstrapMixin"),
                FeatureSelection.select(settings, versions, false).mixins(false));
        var client = FeatureSelection.select(settings, versions, true);
        assertTrue(client.enabled(Feature.LINEAR_BOOTSTRAP), "client still needs the gated loot pack");
        assertTrue(client.mixins(true).isEmpty(), "client initialization must remain unchanged");
        assertTrue(FeatureSelection.select(settings, Map.of(), false).active().isEmpty());
        versions.put("linearbearingsfix", "1.0.3");
        var coexist = FeatureSelection.select(settings, versions, false);
        assertTrue(coexist.active().isEmpty());
        assertEquals("provided by Linear Bearings Fix 1.0.3", coexist.inactive().get(Feature.LINEAR_BOOTSTRAP));
        versions.put("linearbearingsfix", "future");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, false));
        versions.put("linearbearing", "future");
        assertTrue(FeatureSelection.select(only(), versions, false).active().isEmpty());
        versions.remove("linearbearingsfix");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, false));
    }
    @Test void constructAdaptersRespectIndependentDependenciesDisableAndPhysicalSide() {
        var both = only(Feature.CONSTRUCT_DISTANCE, Feature.CONSTRUCT_OCCLUSION);
        var versions = new HashMap<>(SUPPORTED);
        assertEquals(2, FeatureSelection.select(both, versions, true).active().size());
        versions.remove("distanthorizons");
        var noDh = FeatureSelection.select(both, versions, true);
        assertTrue(noDh.enabled(Feature.CONSTRUCT_DISTANCE));
        assertFalse(noDh.enabled(Feature.CONSTRUCT_OCCLUSION));
        assertFalse(noDh.mixins(true).contains("client.ConstructShaderMixin"));
        for (String id : java.util.List.of("ssrd", "sable", "iris")) {
            var absent = new HashMap<>(SUPPORTED); absent.remove(id);
            assertTrue(FeatureSelection.select(both, absent, true).active().isEmpty());
        }
        versions.put("ssrd", "future");
        assertTrue(FeatureSelection.select(only(), versions, true).active().isEmpty());
        assertTrue(FeatureSelection.select(both, versions, false).mixins(false).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(both, versions, true));
        assertTrue(FeatureSelection.select(only(Feature.CONSTRUCT_OCCLUSION), SUPPORTED, true)
                .enabled(Feature.CONSTRUCT_OCCLUSION));
    }

    @Test void constructDistanceAdmitsItsOptionalColorwheelDrawPathIndependently() {
        var settings = only(Feature.CONSTRUCT_DISTANCE);
        var selected = FeatureSelection.select(settings, SUPPORTED, true);
        assertTrue(selected.mixins(true).contains("client.ConstructColorwheelDrawMixin"));
        assertTrue(selected.mixins(true).contains("client.ConstructColorwheelProgramMixin"));
        assertTrue(selected.mixins(true).contains("client.ConstructEmbeddingOwnerMixin"));
        assertFalse(selected.enabled(Feature.COLORWHEEL_MATERIALS));
        assertTrue(selected.describe(Feature.CONSTRUCT_DISTANCE).contains("colorwheel"));
        var versions = new HashMap<>(SUPPORTED);
        versions.remove("distanthorizons");
        var withoutDh = FeatureSelection.select(settings, versions, true);
        assertTrue(withoutDh.enabled(Feature.CONSTRUCT_DISTANCE));
        assertTrue(withoutDh.mixins(true).contains("client.ConstructEmbeddingOwnerMixin"));
        assertFalse(withoutDh.enabled(Feature.CONSTRUCT_COVERAGE));
        versions.remove("colorwheel"); versions.remove("flywheel");
        var ordinary = FeatureSelection.select(settings, versions, true);
        assertTrue(ordinary.enabled(Feature.CONSTRUCT_DISTANCE));
        assertFalse(ordinary.mixins(true).contains("client.ConstructColorwheelDrawMixin"));
        assertFalse(ordinary.mixins(true).contains("client.ConstructEmbeddingOwnerMixin"));
        assertFalse(ordinary.describe(Feature.CONSTRUCT_DISTANCE).contains("colorwheel"));
        versions.put("colorwheel", "future"); versions.put("flywheel", "future");
        assertTrue(FeatureSelection.select(only(), versions, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(settings, versions, false).mixins(false).isEmpty());
        assertFalse(FeatureSelection.select(only(Feature.CONSTRUCT_OCCLUSION), versions, true)
                .mixins(true).contains("client.ConstructColorwheelDrawMixin"));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, true));
        versions.put("colorwheel", SUPPORTED.get("colorwheel"));
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, true));
        versions.remove("flywheel");
        assertFalse(FeatureSelection.select(settings, versions, true).enabled(Feature.CONSTRUCT_DISTANCE));
    }

    @Test void auxiliaryCoverageOwnsItsHooksWithoutDistanceOrMaterialAdapters() {
        var settings = only(Feature.CONSTRUCT_COVERAGE);
        var selected = FeatureSelection.select(settings, SUPPORTED, true);
        assertTrue(selected.enabled(Feature.CONSTRUCT_COVERAGE));
        assertTrue(selected.mixins(true).contains("client.ConstructColorwheelDrawMixin"));
        assertTrue(selected.mixins(true).contains("client.ConstructEmbeddingOwnerMixin"));
        assertFalse(selected.mixins(true).contains("client.ConstructColorwheelProgramMixin"));
        assertFalse(selected.enabled(Feature.CONSTRUCT_DISTANCE));
        var versions = new HashMap<>(SUPPORTED); versions.remove("iris");
        assertFalse(FeatureSelection.select(settings, versions, true).enabled(Feature.CONSTRUCT_COVERAGE));
        versions.remove("colorwheel"); versions.remove("flywheel");
        var vanilla = FeatureSelection.select(settings, versions, true);
        assertTrue(vanilla.enabled(Feature.CONSTRUCT_COVERAGE));
        assertFalse(vanilla.mixins(true).contains("client.ConstructEmbeddingOwnerMixin"));
        versions.put("colorwheel", "future"); versions.put("flywheel", "future"); versions.put("iris", "future");
        assertTrue(FeatureSelection.select(only(), versions, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(settings, versions, false).mixins(false).isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, versions, true));
    }

    @Test void mosaicGlassNeedsOnlyItsOptionalClientTarget() {
        var selected = only(Feature.MACAW_GLASS);
        assertTrue(FeatureSelection.select(selected, Map.of("mcwwindows", "2.4.2"), true).enabled(Feature.MACAW_GLASS));
        assertTrue(FeatureSelection.select(selected, Map.of(), true).active().isEmpty());
        assertTrue(FeatureSelection.select(selected, Map.of("mcwwindows", "future"), false).active().isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("mcwwindows", "future"), true).active().isEmpty());
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(selected, Map.of("mcwwindows", "future"), true));
    }

    private static final Map<String, String> SUPPORTED = Map.ofEntries(
            Map.entry("sky_archipelago", "1.4"), Map.entry("skyvillages", "1.0.6"),
            Map.entry("architectury", "13.0.12"), Map.entry("sable", "2.0.6"),
            Map.entry("aeronautics_delivery_quests", "1.1.1"), Map.entry("distanthorizons", "3.4.0"),
            Map.entry("bluemap", "5.7"), Map.entry("surveyor", "1.2.4_1.21"), Map.entry("analogaudio", "0.1.6"),
            Map.entry("create", "6.0.10"), Map.entry("veil", "4.3.2"),
            Map.entry("create_confectionery", "1.1.3."), Map.entry("dndecor", "2.2b"), Map.entry("bits_n_bobs", "2.3.5"),
            Map.entry("mcwwindows", "2.4.2"), Map.entry("ssrd", "1.8.8"), Map.entry("iris", "1.8.14-beta.1+mc1.21.1"), Map.entry("sodium", "0.8.13+mc1.21.1"),
            Map.entry("sabledynlights", "2.0.1"), Map.entry("lambdynlights", "4.8.11+1.21.1"),
            Map.entry("flywheel", "1.0.6"), Map.entry("colorwheel", "1.3.2+mc1.21.1"),
            Map.entry("aeronautics", "1.3.3"), Map.entry("questlog", "3.5.5"));

    @Test void constructMaterialReloadSharesItsOwnerAndOptionalBoundary() {
        var settings = only(Feature.MATERIAL_IDS);
        assertEquals(java.util.Set.of("client.ConstructMaterialMixin", "client.ConstructMaterialReloadMixin",
                "client.ConstructMaterialSectionAccess"), java.util.Set.copyOf(FeatureSelection.select(settings, SUPPORTED, true).mixins(true)));
        for (var dependency : java.util.List.of("sable", "iris", "sodium")) {
            var missing = new HashMap<>(SUPPORTED); missing.remove(dependency);
            assertTrue(FeatureSelection.select(settings, missing, true).mixins(true).isEmpty());
        }
        var future = new HashMap<>(SUPPORTED); future.put("sable", "future"); future.put("iris", "future");
        assertTrue(FeatureSelection.select(only(), future, true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(settings, future, false).mixins(false).isEmpty());
    }

    @Test void colorwheelBridgeRequiresItsOwnerAndRespectsAbsenceDisableAndSide() {
        var settings = only(Feature.MATERIAL_IDS, Feature.COLORWHEEL_MATERIALS);
        assertTrue(FeatureSelection.select(settings, SUPPORTED, true).enabled(Feature.COLORWHEEL_MATERIALS));
        assertFalse(FeatureSelection.select(only(Feature.COLORWHEEL_MATERIALS), SUPPORTED, true)
                .enabled(Feature.COLORWHEEL_MATERIALS));
        var versions = new HashMap<>(SUPPORTED);
        versions.remove("colorwheel");
        var missing = FeatureSelection.select(settings, versions, true);
        assertTrue(missing.enabled(Feature.MATERIAL_IDS));
        assertFalse(missing.enabled(Feature.COLORWHEEL_MATERIALS));
        versions.put("colorwheel", "future");
        assertFalse(FeatureSelection.select(only(Feature.MATERIAL_IDS), versions, true)
                .enabled(Feature.COLORWHEEL_MATERIALS));
        assertFalse(FeatureSelection.select(settings, versions, false).enabled(Feature.COLORWHEEL_MATERIALS));
        assertUnavailable(() -> FeatureSelection.select(settings, versions, true));
    }

    @Test void journalFeaturesNeedOnlyQuestlogAndRespectPhysicalSides() {
        var settings = only(Feature.QUESTLOG_INTERFACE, Feature.QUESTLOG_NOTIFICATIONS, Feature.QUESTLOG_REWARD_VALIDATION);
        var versions = Map.of("questlog", "3.5.4");
        assertEquals(3, FeatureSelection.select(settings, Map.of("questlog", "3.5.5"), true).active().size());
        for (var old : java.util.List.of("3.5.0", "3.5.3")) {
            for (boolean client : new boolean[]{false, true}) {
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(settings, Map.of("questlog", old), client));
                assertTrue(FeatureSelection.select(only(), Map.of("questlog", old), client).active().isEmpty());
            }
        }
        assertEquals(3, FeatureSelection.select(settings, versions, true).active().size());
        var server = FeatureSelection.select(settings, versions, false);
        assertEquals(java.util.Set.of(Feature.QUESTLOG_REWARD_VALIDATION), server.active());
        assertEquals(java.util.List.of("questlog.RewardClaimMixin"), server.mixins(false));
        assertTrue(FeatureSelection.select(settings, Map.of(), true).active().isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("questlog", "future"), true).active().isEmpty());
        assertThrows(IllegalStateException.class,
                () -> FeatureSelection.select(settings, Map.of("questlog", "future"), true));
        assertTrue(FeatureSelection.select(only(Feature.QUESTLOG_INTERFACE, Feature.QUESTLOG_NOTIFICATIONS),
                Map.of("questlog", "future"), false).active().isEmpty());
    }

    @Test void lightCleanupNeedsNeitherSableNorSodium() {
        var versions = Map.of("sabledynlights", "2.0.1", "lambdynlights", "4.8.11+1.21.1", "create", "6.0.10");
        assertEquals(8, FeatureSelection.select(only(Feature.LIGHTING_LIFECYCLE), versions, true).mixins(true).size());
        assertTrue(FeatureSelection.select(only(Feature.LIGHTING_LIFECYCLE), versions, false).active().isEmpty());
    }

    @Test void colorwheelSamplerRepairNeedsNeitherSableNorTerrain() {
        var settings = only(Feature.COLORWHEEL_SAMPLERS);
        var versions = new HashMap<>(Map.of("colorwheel", "1.3.2+mc1.21.1",
                "iris", "1.8.14-beta.1+mc1.21.1", "flywheel", "1.0.6"));
        assertEquals(java.util.List.of("client.ColorwheelSamplerMixin"),
                FeatureSelection.select(settings, versions, true).mixins(true));
        for (var missing : java.util.List.copyOf(versions.keySet())) {
            var incomplete = new HashMap<>(versions); incomplete.remove(missing);
            incomplete.replaceAll((id, version) -> "unsupported");
            assertTrue(FeatureSelection.select(settings, incomplete, true).active().isEmpty());
        }
        versions.replaceAll((id, version) -> "unsupported");
        assertTrue(FeatureSelection.select(only(), versions, true).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, versions, false).active().isEmpty());
        assertUnavailable(() -> FeatureSelection.select(settings, versions, true));
    }

    @Test void sodiumLightingNeedsEveryBridgeButNotSableOrShaders() {
        var versions = new HashMap<>(Map.of("sabledynlights", "2.0.1", "lambdynlights", "4.8.11+1.21.1",
                "sodium", "0.8.13+mc1.21.1", "create", "6.0.10"));
        var settings = only(Feature.SODIUM_LIGHTING);
        assertEquals(java.util.List.of("client.SodiumLightingMixin"),
                FeatureSelection.select(settings, versions, true).mixins(true));
        for (var missing : java.util.List.copyOf(versions.keySet())) {
            var incomplete = new HashMap<>(versions); incomplete.remove(missing);
            incomplete.replaceAll((id, version) -> "unsupported");
            assertTrue(FeatureSelection.select(settings, incomplete, true).active().isEmpty());
        }
        versions.replaceAll((id, version) -> "unsupported");
        assertTrue(FeatureSelection.select(only(), versions, true).active().isEmpty());
        assertTrue(FeatureSelection.select(settings, versions, false).active().isEmpty());
        assertUnavailable(() -> FeatureSelection.select(settings, versions, true));
    }

    private static FeatureSettings only(Feature... features) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        for (var feature : features) values.put(feature, true);
        return new FeatureSettings(values);
    }

    @Test void surveyorRejectsNoOptionalVersionsUntilItsWholePairIsEnabled() {
        var feature = Feature.SURVEYOR_STRUCTURES;
        var pair = FeatureSelection.dependencies(feature);
        for (boolean client : new boolean[]{false,true}) {
            assertEquals(java.util.Set.of(feature),FeatureSelection.select(only(feature),pair,client).active());
            assertEquals(List.of("SurveyorStructureMixin", "SurveyorLayoutMixin", "SurveyorPieceAccess"),
                    FeatureSelection.select(only(feature),pair,client).mixins(client));
            for (String missing : pair.keySet()) {
                var incomplete = new HashMap<>(pair);
                incomplete.remove(missing); incomplete.replaceAll((id,version)->"unsupported");
                assertTrue(FeatureSelection.select(only(feature),incomplete,client).mixins(client).isEmpty());
            }
            var future = new HashMap<>(pair); future.put("surveyor","future");
            assertTrue(FeatureSelection.select(only(),future,client).mixins(client).isEmpty());
            assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(feature),future,client));
        }
    }

    @Test void pinnedFabricVersionsAcceptOnlyTheTwoObservedLoaderSpellings() {
        for(var feature:List.of(Feature.SURVEYOR_STRUCTURES,Feature.HOOFPRINT_ZOOM)) {
            var versions=new HashMap<>(FeatureSelection.dependencies(feature));
            versions.computeIfPresent("surveyor",(id,version)->"1.2.4+1.21");
            versions.computeIfPresent("hoofprint",(id,version)->"1.3.0+1.21");
            assertTrue(FeatureSelection.select(only(feature),versions,true).enabled(feature));
            if(feature==Feature.SURVEYOR_STRUCTURES)
                assertTrue(FeatureSelection.select(only(feature),versions,false).enabled(feature));
            for(String unsupported:List.of("1.2.5+1.21","1.2.4+1.21.1","1.2.4_extra")) {
                var changed=new HashMap<>(versions);changed.put("surveyor",unsupported);
                assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(feature),changed,true));
            }
            if(feature==Feature.HOOFPRINT_ZOOM) {
                versions.put("hoofprint","1.3.1+1.21");
                assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(feature),versions,true));
            }
        }
    }

    @Test void noOptionalDependenciesSelectsOnlyNativeFeaturesForThePhysicalSide() {
        for (boolean client : new boolean[]{true, false}) {
            var selection = FeatureSelection.select(new FeatureSettings(Map.of()), Map.of(), client);
            assertEquals(client ? java.util.Set.of(Feature.WAYFINDER, Feature.MAIN_MENU_IDENTITY, Feature.PATROL_CHANCE)
                    : java.util.Set.of(Feature.WAYFINDER, Feature.PATROL_CHANCE), selection.active());
            assertEquals(client ? List.of("client.MainMenuBrandingMixin", "client.MainMenuLayoutMixin", "encounters.PatrolChanceMixin")
                    : List.of("encounters.PatrolChanceMixin"), selection.mixins(client));
        }
    }

    @Test void wayfinderDhRequiresClientAndExplicitlyEnabledNativeFeature() {
        var bad = Map.of("distanthorizons","unsupported");
        assertEquals(java.util.Set.of(Feature.WAYFINDER),
                FeatureSelection.select(only(Feature.WAYFINDER,Feature.WAYFINDER_DH),bad,false).active());
        assertEquals(java.util.Set.of(Feature.WAYFINDER),
                FeatureSelection.select(only(Feature.WAYFINDER),bad,true).active());
        assertThrows(IllegalStateException.class,()->FeatureSelection.select(only(Feature.WAYFINDER,Feature.WAYFINDER_DH),bad,true));
        assertEquals(java.util.Set.of(Feature.WAYFINDER,Feature.WAYFINDER_DH),FeatureSelection.select(
                only(Feature.WAYFINDER,Feature.WAYFINDER_DH),Map.of("distanthorizons","3.4.0"),true).active());
    }

    @Test void allDisabledIgnoresInstalledVersionsAndLegacyPatches() {
        var versions = new HashMap<String, String>();
        SUPPORTED.keySet().forEach(id -> versions.put(id, "unsupported"));
        versions.put("veil_iris_fix", "0.1.0");
        versions.put("sky_village_neighbors", "1.0");
        var selection = FeatureSelection.select(only(), versions, true);
        assertTrue(selection.active().isEmpty());
        assertTrue(selection.mixins(true).isEmpty());
    }

    @Test void independentFixesDoNotNeedTerrainOrItsClasses() {
        var selection = FeatureSelection.select(only(Feature.ANALOG_AUDIO, Feature.DH_HANDOFF, Feature.FRAMEBUFFER),
                Map.of("analogaudio", "0.1.6", "create", "6.0.10", "distanthorizons", "3.4.0",
                        "veil", "4.3.2", "iris", "1.8.14-beta.1+mc1.21.1"), true);
        assertEquals(3, selection.active().size());
        assertEquals(3, selection.mixins(true).size());
        assertFalse(selection.enabled(Feature.TERRAIN));
    }

    @Test void serverNeverSelectsClientAdaptersOrValidatesTheirVersions() {
        var versions = new HashMap<>(SUPPORTED);
        versions.put("iris", "unsupported");
        var selection = FeatureSelection.select(new FeatureSettings(Map.of()), versions, false);
        assertFalse(selection.enabled(Feature.FRAMEBUFFER));
        assertFalse(selection.enabled(Feature.MATERIAL_IDS));
        assertFalse(selection.enabled(Feature.MODEL_DATA));
        assertFalse(selection.enabled(Feature.SINGLE_BLOCK_PASSES));
        assertTrue(selection.mixins(false).stream().noneMatch(name -> name.startsWith("client.")));
        assertTrue(selection.enabled(Feature.BLUEMAP));
    }

    @Test void singleBlockPassesAreIndependentAndNeedTheirRendererStack() {
        var selection = FeatureSelection.select(only(Feature.SINGLE_BLOCK_PASSES), SUPPORTED, true);
        assertEquals(java.util.List.of("client.SingleBlockPassMixin"), selection.mixins(true));
        for (String dependency : java.util.List.of("sable", "iris", "sodium")) {
            var absent = new HashMap<>(SUPPORTED); absent.remove(dependency);
            assertFalse(FeatureSelection.select(only(Feature.SINGLE_BLOCK_PASSES), absent, true)
                    .mixins(true).contains("client.SingleBlockPassMixin"));
        }
        assertFalse(FeatureSelection.select(new FeatureSettings(Map.of(Feature.SINGLE_BLOCK_PASSES, false)), SUPPORTED, true)
                .mixins(true).contains("client.SingleBlockPassMixin"));
        assertFalse(FeatureSelection.select(only(Feature.SINGLE_BLOCK_PASSES), SUPPORTED, false)
                .mixins(false).contains("client.SingleBlockPassMixin"));
        var missing = new HashMap<>(SUPPORTED);
        missing.remove("iris");
        assertTrue(FeatureSelection.select(only(Feature.SINGLE_BLOCK_PASSES), missing, true).active().isEmpty());
        missing.put("iris", "unsupported");
        assertTrue(FeatureSelection.select(only(), missing, true).active().isEmpty());
    }

    @Test void activeAdaptersRejectUnsupportedVersionsWithConfigurationRemedy() {
        var versions = new HashMap<>(SUPPORTED);
        versions.put("iris", "unsupported");
        var failure = assertThrows(IllegalStateException.class,
                () -> FeatureSelection.select(only(Feature.FRAMEBUFFER), versions, true));
        assertTrue(failure.getMessage().contains(Feature.FRAMEBUFFER.key));
        assertTrue(failure.getMessage().contains(FeatureSettings.FILE));
    }

    @Test void disabledPrerequisitesAreNotSilentlyEnabled() {
        var selection = FeatureSelection.select(only(Feature.PRESSURE, Feature.DELIVERY_CHUNKS), SUPPORTED, false);
        assertTrue(selection.active().isEmpty());
        assertTrue(selection.inactive().get(Feature.PRESSURE).contains(Feature.TERRAIN.key));
    }

    @Test void missingCounterpartDoesNotValidateAnInactiveAdapter() {
        var selection = FeatureSelection.select(only(Feature.ANALOG_AUDIO), Map.of("analogaudio", "future"), false);
        assertTrue(selection.active().isEmpty());
        assertEquals("missing create", selection.inactive().get(Feature.ANALOG_AUDIO));
    }

    @Test void oldFramebufferPatchConflictsOnlyWhenReplacementActive() {
        var versions = new HashMap<>(SUPPORTED);
        versions.put("veil_iris_fix", "0.1.0");
        assertThrows(IllegalStateException.class,
                () -> FeatureSelection.select(only(Feature.FRAMEBUFFER), versions, true));
        assertTrue(FeatureSelection.select(only(), versions, true).active().isEmpty());
    }

    @Test void deliverySwitchesSelectSeparateHooks() {
        for (var feature : new Feature[]{Feature.DELIVERY_DISTANCE, Feature.DELIVERY_CHUNKS, Feature.DELIVERY_LANDING}) {
            var selection = FeatureSelection.select(only(Feature.TERRAIN, feature), SUPPORTED, false);
            assertEquals(1, selection.mixins(false).stream().filter(name -> name.startsWith("Delivery")).count());
        }
    }

    @Test void deliverySearchUsesItsExactOptionalProviderAndEndpointCustody() throws Exception {
        var defaults=FeatureSettings.read(new StringReader(""));
        assertTrue(FeatureSelection.select(defaults,SUPPORTED,false).enabled(Feature.DELIVERY_STRUCTURE_SEARCH));
        var optedOut=FeatureSettings.read(new StringReader("delivery.structure_search=false\n"));
        assertFalse(FeatureSelection.select(optedOut,SUPPORTED,false).enabled(Feature.DELIVERY_STRUCTURE_SEARCH));
        var enabled=only(Feature.TERRAIN,Feature.DELIVERY_CHUNKS,Feature.DELIVERY_STRUCTURE_SEARCH);
        var selected=FeatureSelection.select(enabled,SUPPORTED,false);
        assertTrue(selected.enabled(Feature.DELIVERY_STRUCTURE_SEARCH));
        assertTrue(selected.mixins(false).containsAll(List.of("DeliverySearchMixin","DeliverySearchCacheMixin","DeliverySearchAccess","DeliverySearchConfigAccess")));
        assertFalse(FeatureSelection.select(only(Feature.TERRAIN,Feature.DELIVERY_STRUCTURE_SEARCH),SUPPORTED,false).enabled(Feature.DELIVERY_STRUCTURE_SEARCH));
        var absent=new HashMap<>(SUPPORTED);absent.remove("aeronautics_delivery_quests");
        assertFalse(FeatureSelection.select(enabled,absent,false).enabled(Feature.DELIVERY_STRUCTURE_SEARCH));
        var future=new HashMap<>(SUPPORTED);future.put("aeronautics_delivery_quests","future");
        assertTrue(FeatureSelection.select(only(),future,false).active().isEmpty());
        assertThrows(IllegalStateException.class,()->FeatureSelection.select(enabled,future,false));
    }

    @Test void settingsRejectMistakesAndKeepOperatorValues(@TempDir Path directory) throws Exception {
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new StringReader("terrain.preset=maybe")));
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new StringReader("terrain.presett=false")));
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new StringReader("terrain.preset=true\nterrain.preset=false")));
        var defaults = FeatureSettings.load(directory);
        assertTrue(defaults.enabled(Feature.TERRAIN));
        var optIn = java.util.EnumSet.of(Feature.AMENDMENTS_CAULDRON_MODELS, Feature.AMENDMENTS_DYE_HEAT, Feature.FWA_JUKEBOXES, Feature.FWA_CAULDRONS, Feature.SUBTLE_CAULDRON_PARTICLES, Feature.TOUCH_CAULDRONS, Feature.CHUNK_UNLOAD_OWNER, Feature.SKYBOUND_SHARED_USE, Feature.DH_SQLITE_PATHS, Feature.DH_INITIALIZATION, Feature.FLASHBACK_DH_LEVELS, Feature.FLASHBACK_RECORDING_ACTIONS,
                Feature.BEYOND_FLUID_SAMPLING, Feature.BEYOND_FLUID_BOUNDS);
        for (Feature feature : Feature.values()) assertEquals(!optIn.contains(feature), defaults.enabled(feature), feature.key);
        Files.writeString(directory.resolve(FeatureSettings.FILE), "terrain.preset=false\n");
        assertFalse(FeatureSettings.load(directory).enabled(Feature.TERRAIN));
        assertEquals("terrain.preset=false\n", Files.readString(directory.resolve(FeatureSettings.FILE)));
    }

    @Test void firstStartupRetainsVillageOptOutWithoutKeepingTwoAuthorities(@TempDir Path directory) throws Exception {
        var legacy = directory.resolve("skyweave_compat-common.toml");
        Files.writeString(legacy, "enabled = false # operator choice\n");
        assertFalse(FeatureSettings.load(directory).enabled(Feature.VILLAGE_CLEARANCE));
        Files.writeString(legacy, "enabled = true\n");
        assertFalse(FeatureSettings.load(directory).enabled(Feature.VILLAGE_CLEARANCE));
    }

    @Test void curiosBindingsDefaultOnForTheExactOptionalSet() {
        var supported = Map.of("curios", "9.6.1+1.21.1", "accessories", "1.1.0-beta.54+1.21.1", "accessories_compat_layer", "0.1.13");
        var feature = Feature.ACCESSORIES_CURIOS_BINDINGS;
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[]{false, true}) {
            assertEquals(java.util.Set.of(feature), FeatureSelection.select(only(feature), supported, client).active());
            assertTrue(FeatureSelection.select(only(), supported, client).mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(only(feature), Map.of("curios", "9.6.1+1.21.1"), client).enabled(feature));
        }
        var changed = new java.util.HashMap<>(supported);
        changed.put("accessories_compat_layer", "0.1.14");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), changed, false));
    }

    @Test void curiosBreakRepairIsIndependentAndOptionalOnBothSides() {
        var feature = Feature.ACCESSORIES_CURIO_BREAK;
        var supported = Map.of("curios", "9.6.1+1.21.1", "accessories", "1.1.0-beta.54+1.21.1", "accessories_compat_layer", "0.1.13");
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        for (boolean client : new boolean[]{false, true}) {
            assertEquals(java.util.Set.of(feature), FeatureSelection.select(only(feature), supported, client).active());
            for (String missing : supported.keySet()) {
                var partial = new java.util.HashMap<>(supported); partial.remove(missing);
                assertFalse(FeatureSelection.select(only(feature), partial, client).enabled(feature));
            }
            for (String changed : supported.keySet()) {
                var future = new java.util.HashMap<>(supported); future.put(changed, "future");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature), future, client));
                assertTrue(FeatureSelection.select(only(), future, client).active().isEmpty());
            }
            assertFalse(FeatureSelection.select(only(feature), Map.of(), client).enabled(feature));
        }
    }

    @Test void exposureInputUsesIndependentExactClientAdmissionAndNativeSettings() {
        var feature = Feature.EXPOSURE_KEY_MODIFIERS;
        assertTrue(new FeatureSettings(Map.of()).enabled(feature));
        var versions = Map.of("exposure", "1.9.21");
        var mixins = List.of("client.input.ExposureMappedKeysMixin", "client.input.ExposureViewfinderInputMixin");
        assertEquals(mixins, FeatureSelection.select(only(feature), versions, true).mixins(true));
        assertTrue(FeatureSelection.select(only(feature), versions, false).mixins(false).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of(), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(), Map.of("exposure", "future"), true).mixins(true).isEmpty());
        assertTrue(FeatureSelection.select(only(feature), Map.of("exposure", "future"), false).mixins(false).isEmpty());
        assertUnavailable(() -> FeatureSelection.select(only(feature), Map.of("exposure", "future"), true));
        assertEquals(SettingsCatalog.Group.EXPOSURE_INPUT, SettingsCatalog.group(feature));
    }


}
