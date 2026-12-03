package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParachutistFeatureSelectionTest {
    @Test void basinCraftingHasIndependentProviderAdmissionAndOptOutOnBothSides() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        for (var feature : java.util.List.of(Feature.PARACHUTIST_EQUIPMENT, Feature.PARACHUTIST_BACKPACK, Feature.PARACHUTIST_CREATE_BASIN)) values.put(feature, true);
        var providers = new java.util.HashMap<>(Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1", "travelersbackpack", "10.1.42", "create", "6.0.10"));
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(new FeatureSettings(values), providers, client);
            assertTrue(selected.enabled(Feature.PARACHUTIST_CREATE_BASIN));
            assertTrue(selected.mixins(client).contains("parachutist.CanopyBasinRecipeMixin"));
            providers.put("create", "future");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), providers, client));
            values.put(Feature.PARACHUTIST_CREATE_BASIN, false);
            var disabled = FeatureSelection.select(new FeatureSettings(values), providers, client);
            assertTrue(disabled.enabled(Feature.PARACHUTIST_BACKPACK));
            assertFalse(disabled.mixins(client).contains("parachutist.CanopyBasinRecipeMixin"));
            values.put(Feature.PARACHUTIST_CREATE_BASIN, true); providers.remove("create");
            var absent = FeatureSelection.select(new FeatureSettings(values), providers, client);
            assertEquals(FeatureSelection.InactiveKind.MISSING, absent.reasons().get(Feature.PARACHUTIST_CREATE_BASIN).kind());
            assertTrue(absent.enabled(Feature.PARACHUTIST_BACKPACK));
            providers.put("create", "6.0.10"); values.put(Feature.PARACHUTIST_BACKPACK, false);
            assertEquals(FeatureSelection.InactiveKind.PREREQUISITE, FeatureSelection.select(new FeatureSettings(values), providers, client).reasons().get(Feature.PARACHUTIST_CREATE_BASIN).kind());
            values.put(Feature.PARACHUTIST_BACKPACK, true);
        }
    }

    @Test void migratedEquipmentRejectsTheOldAbiOnlyWhileEnabled() {
        var supported = Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1", "travelersbackpack", "10.1.42",
                "accessories", "1.1.0-beta.54+1.21.1", "accessories_compat_layer", "0.1.13");
        for (var feature : java.util.List.of(Feature.PARACHUTIST_EQUIPMENT, Feature.PARACHUTIST_BACKPACK,
                Feature.ACCESSORIES_CURIOS_BINDINGS, Feature.ACCESSORIES_CURIO_BREAK)) {
            var values = new EnumMap<Feature, Boolean>(Feature.class);
            for (var candidate : Feature.values()) values.put(candidate, false);
            values.put(feature, true);
            if (feature == Feature.PARACHUTIST_BACKPACK) values.put(Feature.PARACHUTIST_EQUIPMENT, true);
            for (boolean client : new boolean[]{false, true}) {
                assertTrue(FeatureSelection.select(new FeatureSettings(values), supported, client).enabled(feature));
                var old = new java.util.HashMap<>(supported); old.put("curios", "9.6.0+1.21.1");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), old, client));
                assertTrue(FeatureSelection.select(only(feature, false), old, client).active().isEmpty());
                if (feature == Feature.PARACHUTIST_BACKPACK) {
                    old.put("curios", supported.get("curios")); old.put("travelersbackpack", "10.1.41");
                    assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), old, client));
                    assertTrue(FeatureSelection.select(only(feature, false), old, client).active().isEmpty());
                }
            }
        }
    }

    @Test void recipePresentationIsOptionalClientOnlyAndPreservesItsIndependentOptOut() {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(Feature.PARACHUTIST_EQUIPMENT, true);
        values.put(Feature.PARACHUTIST_BACKPACK, true);
        values.put(Feature.PARACHUTIST_RECIPES, true);
        var versions = new java.util.HashMap<>(Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1",
                "travelersbackpack", "10.1.42", "emi", "1.1.24+1.21.1+neoforge"));
        assertTrue(FeatureSelection.clientOnly(Feature.PARACHUTIST_RECIPES));
        assertEquals(Feature.PARACHUTIST_BACKPACK, FeatureSelection.prerequisite(Feature.PARACHUTIST_RECIPES));
        assertTrue(Feature.PARACHUTIST_RECIPES.defaultEnabled);
        assertTrue(FeatureSelection.select(new FeatureSettings(values), versions, true).enabled(Feature.PARACHUTIST_RECIPES));
        versions.remove("emi");
        assertEquals(FeatureSelection.InactiveKind.MISSING,
                FeatureSelection.select(new FeatureSettings(values), versions, true).reasons().get(Feature.PARACHUTIST_RECIPES).kind());
        versions.put("emi", "999");
        assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), versions, true));
        assertEquals(FeatureSelection.InactiveKind.WRONG_SIDE,
                FeatureSelection.select(new FeatureSettings(values), versions, false).reasons().get(Feature.PARACHUTIST_RECIPES).kind());
        values.put(Feature.PARACHUTIST_RECIPES, false);
        var disabled = FeatureSelection.select(new FeatureSettings(values), versions, true);
        assertFalse(disabled.enabled(Feature.PARACHUTIST_RECIPES));
        assertTrue(disabled.enabled(Feature.PARACHUTIST_BACKPACK));
        values.put(Feature.PARACHUTIST_RECIPES, true); values.put(Feature.PARACHUTIST_BACKPACK, false);
        assertEquals(FeatureSelection.InactiveKind.PREREQUISITE,
                FeatureSelection.select(new FeatureSettings(values), versions, true).reasons().get(Feature.PARACHUTIST_RECIPES).kind());
    }

    @Test void omittedEquipmentAndBindingKeysActivateTogetherButExplicitFalseStillWins() throws Exception {
        var defaults = FeatureSettings.read(new java.io.StringReader(""));
        var providers = Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1",
                "accessories", "1.1.0-beta.54+1.21.1", "accessories_compat_layer", "0.1.13",
                "travelersbackpack", "10.1.42");
        var promoted = java.util.List.of(Feature.PARACHUTIST_RED_BULL, Feature.PARACHUTIST_EQUIPMENT,
                Feature.PARACHUTIST_BACKPACK, Feature.ACCESSORIES_CURIOS_BINDINGS);
        var offText = promoted.stream().map(feature -> feature.key + "=false\n")
                .collect(java.util.stream.Collectors.joining());
        var disabled = FeatureSettings.read(new java.io.StringReader(offText));
        var noEquipment = FeatureSettings.read(new java.io.StringReader("parachutist.equipment=false\n"));
        for (boolean client : new boolean[]{false, true}) {
            var active = FeatureSelection.select(defaults, providers, client);
            var off = FeatureSelection.select(disabled, providers, client);
            var absent = FeatureSelection.select(defaults, Map.of(), client);
            for (var feature : promoted) {
                assertTrue(active.enabled(feature), feature.key);
                assertFalse(off.enabled(feature), feature.key);
                assertFalse(absent.enabled(feature), feature.key);
            }
            var gated = FeatureSelection.select(noEquipment, providers, client);
            assertFalse(gated.enabled(Feature.PARACHUTIST_BACKPACK));
            assertTrue(gated.enabled(Feature.PARACHUTIST_RED_BULL));
            assertTrue(gated.enabled(Feature.ACCESSORIES_CURIOS_BINDINGS));
        }
    }

    @Test void backpackModuleRequiresEquipmentAndExactOptionalProvider() {
        var feature = Feature.PARACHUTIST_BACKPACK;
        var values = new EnumMap<Feature, Boolean>(only(feature, true).values());
        var versions = Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1", "travelersbackpack", "10.1.42");
        for (boolean client : new boolean[]{false, true}) {
            assertEquals(FeatureSelection.InactiveKind.PREREQUISITE,
                    FeatureSelection.select(new FeatureSettings(values), versions, client).reasons().get(feature).kind());
            values.put(Feature.PARACHUTIST_EQUIPMENT, true);
            assertTrue(FeatureSelection.select(new FeatureSettings(values), versions, client).enabled(feature));
            var missing = new java.util.HashMap<>(versions); missing.remove("travelersbackpack");
            assertFalse(FeatureSelection.select(new FeatureSettings(values), missing, client).enabled(feature));
            var future = new java.util.HashMap<>(versions); future.put("travelersbackpack", "999");
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(new FeatureSettings(values), future, client));
            var off = new EnumMap<Feature, Boolean>(values); off.put(feature, false);
            assertFalse(FeatureSelection.select(new FeatureSettings(off), future, client).enabled(feature));
            values.put(Feature.PARACHUTIST_EQUIPMENT, false);
        }
    }

    @Test void equipmentPolicyHasItsOwnKeyAndRejectsObsoleteRetirement() throws Exception {
        var settings = FeatureSettings.read(new java.io.StringReader("parachutist.equipment=true"));
        var feature = java.util.Arrays.stream(Feature.values())
                .filter(value -> value.key.equals("parachutist.equipment")).findFirst().orElseThrow();
        assertTrue(settings.enabled(feature));
        var selected = FeatureSelection.select(only(feature, true),
                Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1"), true);
        assertTrue(selected.enabled(feature));
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new java.io.StringReader(
                "parachutist.wingsuit_only=true")));
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new java.io.StringReader(
                "parachutist.wingsuit_only=false")));
    }

    @Test void bodyOnlyPolicyNeedsItsEquipmentProviderBeforeAnyHooksOrData() {
        var wing=Feature.PARACHUTIST_EQUIPMENT;
        for(boolean client:new boolean[]{false,true}) {
            var absent=FeatureSelection.select(only(wing,true),Map.of("parachutist","1.1.0"),client);
            assertFalse(absent.enabled(wing));
            assertEquals(FeatureSelection.InactiveKind.MISSING,absent.reasons().get(wing).kind());
            assertEquals(java.util.List.of("curios"),absent.reasons().get(wing).details());
            assertTrue(absent.mixins(client).isEmpty());
            assertTrue(absent.describe(wing).contains("curios"));
            var both=new EnumMap<Feature,Boolean>(only(wing,true).values());
            both.put(Feature.PARACHUTIST_RED_BULL,true);
            var independent=FeatureSelection.select(new FeatureSettings(both),Map.of("parachutist","1.1.0"),client);
            assertFalse(independent.enabled(wing));
            assertTrue(independent.enabled(Feature.PARACHUTIST_RED_BULL));
            assertFalse(independent.mixins(client).contains("parachutist.WingsuitEquipmentStateMixin"));
        }
    }
    private static FeatureSettings only(Feature target, boolean enabled) {
        var values = new EnumMap<Feature, Boolean>(Feature.class);
        for (var feature : Feature.values()) values.put(feature, false);
        values.put(target, enabled);
        return new FeatureSettings(values);
    }
    @Test void contentPolicyIsOptionalAndDoesNotSelectForeignHooks() {
        assertTrue(Feature.PARACHUTIST_RED_BULL.defaultEnabled);
        assertNull(FeatureSelection.prerequisite(Feature.PARACHUTIST_RED_BULL));
        for (boolean client : new boolean[]{false, true}) {
            var admitted = FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, true), Map.of("parachutist", "1.1.0"), client);
            assertTrue(admitted.enabled(Feature.PARACHUTIST_RED_BULL));
            assertTrue(admitted.mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, true), Map.of(), client).enabled(Feature.PARACHUTIST_RED_BULL));
            assertFalse(FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, false), Map.of("parachutist", "future"), client).enabled(Feature.PARACHUTIST_RED_BULL));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(Feature.PARACHUTIST_RED_BULL, true), Map.of("parachutist", "future"), client));
        }
    }

    @Test void wingsuitPolicyIsCommonAndDoesNotConstrainDisabledOrAbsentProviders() {
        var feature = Feature.PARACHUTIST_EQUIPMENT;
        assertTrue(feature.defaultEnabled);
        assertFalse(FeatureSelection.clientOnly(feature));
        assertNull(FeatureSelection.prerequisite(feature));
        for (boolean client : new boolean[]{false, true}) {
            var admitted = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1"), client);
            assertTrue(admitted.enabled(feature));
            var expected = new java.util.ArrayList<>(java.util.List.of("parachutist.CanopySourceOwnerMixin", "parachutist.ParachuteStateMixin", "parachutist.ParachuteItemMixin",
                    "parachutist.WingsuitRigMixin",
                    "parachutist.WingsuitClimbingMixin", "parachutist.WingsuitEquipmentStateMixin", "parachutist.WingsuitItemEquipmentMixin",
                    "parachutist.WingsuitUseResultMixin", "parachutist.WingsuitActionsMixin", "parachutist.WingsuitCurioUseMixin", "parachutist.ParachuteCurioMixin"));
            if (client) expected.addAll(java.util.List.of("client.ParachutistPouchMixin", "client.ParachutistControlsMixin", "client.ParachutistInstrumentPlayerMixin", "client.ParachutistFlightRotationMixin"));
            assertEquals(expected, admitted.mixins(client));
            assertFalse(FeatureSelection.select(only(feature, true), Map.of(), client).enabled(feature));
            assertTrue(FeatureSelection.select(only(feature, false), Map.of("parachutist", "future"), client).mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(only(feature, true), Map.of("parachutist", "future"), client).enabled(feature));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature, true), Map.of("parachutist", "future", "curios", "9.6.1+1.21.1"), client));
            var withCurios = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1"), client);
            assertTrue(withCurios.mixins(client).contains("parachutist.WingsuitCurioUseMixin"));
            assertTrue(admitted.mixins(client).contains("parachutist.WingsuitCurioUseMixin"));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0", "curios", "future"), client));
            assertTrue(FeatureSelection.select(only(feature, false), Map.of("parachutist", "future", "curios", "future"), client).mixins(client).isEmpty());
        }
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new java.io.StringReader(
                "parachutist.dedicated_deployment=true")));
    }

    @Test void retiredLandingKeyCannotActivateAnImmunityAdapter() {
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new java.io.StringReader(
                "parachutist.safe_landing=true")));
        assertThrows(IllegalArgumentException.class, () -> FeatureSettings.read(new java.io.StringReader(
                "parachutist.safe_landing=false")));
        for (boolean client : new boolean[]{false, true}) {
            var selected = FeatureSelection.select(only(Feature.PARACHUTIST_EQUIPMENT, true),
                    Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1"), client);
            assertTrue(selected.mixins(client).stream().noneMatch(name -> name.contains("Landing")
                    || name.contains("WingsuitMotion") || name.contains("WingsuitStart") || name.contains("WingsuitTeleport")));
        }
    }

    @Test void combinedStartupFieldsKeepCompleteNativeNavigationWithoutBypassingSectionLimits(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path directory) {
        var settings=new FeatureSettings(Map.of());
        var definition=design.inherent.skyweavecompat.configuration.ReformDocuments.startup(directory,settings,Map.of(),true).definition();
        var tree=design.inherent.reform.edit.DraftTree.from(definition.type(),definition.defaults(),design.inherent.reform.edit.DraftLimits.CONFIGURATION);
        var catalog=design.inherent.skyweavecompat.configuration.SettingsCatalog.startupCatalog();
        var navigation=catalog.snapshot(new design.inherent.reform.presentation.FormModel(definition.type(),tree));
        for(var feature:Feature.values()) {
            var path=design.inherent.reform.definition.FieldPath.ROOT.field(feature.key);
            assertEquals(1,navigation.entries().stream().filter(entry->entry.path().equals(path)).count(),feature.key);
        }
        var oversizedSections = java.util.stream.IntStream.rangeClosed(0, 128).mapToObj(index ->
                new design.inherent.reform.presentation.FormCatalog.Section(
                        design.inherent.reform.definition.FieldPath.ROOT.field("guard_" + index), "guard_" + index, "Guard", "")).toList();
        assertTrue(oversizedSections.size() > 128);
        assertThrows(IllegalArgumentException.class,
                () -> new design.inherent.reform.presentation.FormCatalog(oversizedSections));
    }

    @Test void ropeHooksNeedTheExactOptionalStackOnBothPhysicalSides() {
        var feature = Feature.PARACHUTIST_EQUIPMENT;
        var mods = new java.util.HashMap<>(Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1", "simulated", "1.3.3",
                "sable", "2.0.6", "create", "6.0.10", "veil", "4.3.2", "climbable_ropes", "2.2.3"));
        for (boolean client : new boolean[]{false, true}) {
            var selection = FeatureSelection.select(only(feature, true), mods, client);
            assertTrue(selection.enabled(feature));
            assertTrue(selection.mixins(client).containsAll(java.util.List.of("parachutist.WingsuitRopeStateMixin",
                    "parachutist.WingsuitRopeEligibilityMixin", "parachutist.ParachuteRopeEligibilityMixin", "parachutist.WingsuitRopePacketMixin",
                    "parachutist.WingsuitRopeCorrectionMixin")));
            assertFalse(selection.mixins(client).stream().anyMatch(name -> name.contains("RopeClient")));
            for (var id : java.util.List.of("simulated", "sable", "create", "veil", "climbable_ropes")) {
                var future = new java.util.HashMap<>(mods); future.put(id, "future");
                assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature, true), future, client));
                assertTrue(FeatureSelection.select(only(feature, false), future, client).mixins(client).isEmpty());
            }
            for (var id : java.util.List.of("sable", "veil")) {
                var missing = new java.util.HashMap<>(mods); missing.remove(id);
                assertFalse(FeatureSelection.select(only(feature, true), missing, client).enabled(feature));
            }
            var noClimbingProducer=new java.util.HashMap<>(mods);noClimbingProducer.remove("climbable_ropes");
            assertTrue(FeatureSelection.select(only(feature,true),noClimbingProducer,client).enabled(feature));
            var absent = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0"), client);
            assertFalse(absent.mixins(client).stream().anyMatch(name -> name.contains("Rope")));
            var noRope = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0", "curios", "9.6.1+1.21.1"), client);
            assertTrue(noRope.enabled(feature));
            assertFalse(noRope.mixins(client).stream().anyMatch(name -> name.contains("Rope")));
        }
    }

}
