package design.inherent.skyweavecompat;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParachutistFeatureSelectionTest {
    @Test void bodyOnlyPolicyNeedsItsEquipmentProviderBeforeAnyHooksOrData() {
        var wing=Feature.PARACHUTIST_WINGSUIT_ONLY;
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
        assertFalse(Feature.PARACHUTIST_RED_BULL.defaultEnabled);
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
        var feature = Feature.PARACHUTIST_WINGSUIT_ONLY;
        assertFalse(feature.defaultEnabled);
        assertFalse(FeatureSelection.clientOnly(feature));
        assertNull(FeatureSelection.prerequisite(feature));
        for (boolean client : new boolean[]{false, true}) {
            var admitted = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0", "curios", "9.6.0+1.21.1"), client);
            assertTrue(admitted.enabled(feature));
            var expected = new java.util.ArrayList<>(java.util.List.of("parachutist.ParachuteStateMixin", "parachutist.ParachuteItemMixin",
                    "parachutist.WingsuitRigMixin", "parachutist.WingsuitItemTooltipMixin", "parachutist.ParachutistTabIconMixin",
                    "parachutist.WingsuitClimbingMixin", "parachutist.WingsuitEquipmentStateMixin", "parachutist.WingsuitItemEquipmentMixin",
                    "parachutist.WingsuitUseResultMixin", "parachutist.WingsuitCurioUseMixin"));
            if (client) expected.addAll(java.util.List.of("client.ParachutistControlsMixin", "client.ParachutistInstrumentPlayerMixin", "client.ParachutistFlightRotationMixin"));
            assertEquals(expected, admitted.mixins(client));
            assertFalse(FeatureSelection.select(only(feature, true), Map.of(), client).enabled(feature));
            assertTrue(FeatureSelection.select(only(feature, false), Map.of("parachutist", "future"), client).mixins(client).isEmpty());
            assertFalse(FeatureSelection.select(only(feature, true), Map.of("parachutist", "future"), client).enabled(feature));
            assertThrows(IllegalStateException.class, () -> FeatureSelection.select(only(feature, true), Map.of("parachutist", "future", "curios", "9.6.0+1.21.1"), client));
            var withCurios = FeatureSelection.select(only(feature, true), Map.of("parachutist", "1.1.0", "curios", "9.6.0+1.21.1"), client);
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
            var selected = FeatureSelection.select(only(Feature.PARACHUTIST_WINGSUIT_ONLY, true),
                    Map.of("parachutist", "1.1.0", "curios", "9.6.0+1.21.1"), client);
            assertTrue(selected.mixins(client).stream().noneMatch(name -> name.contains("Landing")
                    || name.contains("WingsuitMotion") || name.contains("WingsuitStart") || name.contains("WingsuitTeleport")));
        }
    }

    @Test void completeStartupCatalogStillFitsTheSelectedPublicLibrary() {
        var sections = java.util.Arrays.stream(Feature.values()).map(feature -> {
            var entry = design.inherent.skyweavecompat.configuration.SettingsCatalog.entry(feature);
            return new design.inherent.reform.presentation.FormCatalog.Section(
                    design.inherent.reform.definition.FieldPath.ROOT.field(feature.key), entry.labelKey(), feature.key, "");
        }).toList();
        assertEquals(127, sections.size());
        assertDoesNotThrow(() -> new design.inherent.reform.presentation.FormCatalog(sections));
    }

    @Test void ropeHooksNeedTheExactOptionalStackOnBothPhysicalSides() {
        var feature = Feature.PARACHUTIST_WINGSUIT_ONLY;
        var mods = new java.util.HashMap<>(Map.of("parachutist", "1.1.0", "curios", "9.6.0+1.21.1", "simulated", "1.3.3",
                "sable", "2.0.6", "create", "6.0.10", "veil", "4.3.2", "climbable_ropes", "2.2.3"));
        for (boolean client : new boolean[]{false, true}) {
            var selection = FeatureSelection.select(only(feature, true), mods, client);
            assertTrue(selection.enabled(feature));
            assertTrue(selection.mixins(client).containsAll(java.util.List.of("parachutist.WingsuitRopeStateMixin",
                    "parachutist.WingsuitRopeEligibilityMixin", "parachutist.WingsuitRopePacketMixin",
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
            assertFalse(absent.mixins(client).stream().anyMatch(name -> name.contains("WingsuitRope")));
        }
    }

}
