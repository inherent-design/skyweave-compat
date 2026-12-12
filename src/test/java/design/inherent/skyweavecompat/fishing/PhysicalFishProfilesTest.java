package design.inherent.skyweavecompat.fishing;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PhysicalFishProfilesTest {
    private static JsonObject data() {
        return JsonParser.parseString("""
            {"schema":1,"units":{"size":"cm","mass":"g"},"bodyTypes":{
                "small_invertebrate":{"mode":"POWER","basis":"Initial game calibration, not a measured density",
                    "referenceSizeCm":3.75,"referenceMassGrams":0.5,
                    "sizeDeviationCm":0,"massDeviationGrams":0,"exponent":3}},
             "fish":{"tide:bedrock_bug":{"bodyType":"small_invertebrate",
                    "sizeBasis":"Native Tide length","massBasis":"Initial per-species estimate",
                    "fallbackLowCm":3,"fallbackHighCm":4.5}}}
            """).getAsJsonObject();
    }

    @Test void preservesNativeLengthAndSubgramPrecisionWithDeterministicMissingLengthFallback() {
        var entry = PhysicalFishProfiles.parse(data()).fish().get("tide:bedrock_bug");
        assertEquals(.256, entry.estimate(3, 50, 1).massGrams(), 1e-12);
        assertEquals(4.5, entry.estimate(-1, 0, 1).sizeCm());
        assertEquals(3, entry.estimate(-1, 100, 1).sizeCm());
        assertEquals(3.75, entry.estimate(-1, 50, 1).sizeCm());
        assertEquals(4, entry.estimate(4, 100, 1).sizeCm(), "An actual factory size takes precedence over the grade fallback");
    }

    @Test void perSpeciesOverrideDoesNotMutateTheSharedBodyTypeOrAnotherSpecies() {
        var json = data();var fishes = json.getAsJsonObject("fish");
        var second = fishes.getAsJsonObject("tide:bedrock_bug").deepCopy();
        second.addProperty("referenceMassGrams", 1);fishes.add("test:other", second);
        var parsed = PhysicalFishProfiles.parse(json);
        assertEquals(.5, parsed.fish().get("tide:bedrock_bug").estimate(3.75, 50, 1).massGrams());
        assertEquals(1, parsed.fish().get("test:other").estimate(3.75, 50, 1).massGrams());
        assertThrows(UnsupportedOperationException.class, () -> parsed.fish().clear());
    }

    @Test void rejectsUnknownBodyUnitsFieldsAndNumericStringsInsteadOfSubstitutingNativeData() {
        var units = data();units.getAsJsonObject("units").addProperty("mass", "lb");
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(units));
        var body = data();body.getAsJsonObject("fish").getAsJsonObject("tide:bedrock_bug").addProperty("bodyType", "missing");
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(body));
        var field = data();field.addProperty("handlingWeight", 100);
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(field));
        var number = data();number.getAsJsonObject("bodyTypes").getAsJsonObject("small_invertebrate").addProperty("exponent", "3");
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(number));
    }

    @Test void refusesInvalidSizeBoundsAndNonPhysicalMassModels() {
        var bounds = data();bounds.getAsJsonObject("fish").getAsJsonObject("tide:bedrock_bug").addProperty("fallbackLowCm", 6);
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(bounds));
        var mass = data();mass.getAsJsonObject("bodyTypes").getAsJsonObject("small_invertebrate").addProperty("referenceMassGrams", -1);
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(mass));
        var provenance = data();provenance.getAsJsonObject("fish").getAsJsonObject("tide:bedrock_bug").remove("massBasis");
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(provenance));
    }

    @Test void rejectedCalibrationIdentifiesTheExactFishOrBodyAndField() {
        var fish = data();fish.getAsJsonObject("fish").getAsJsonObject("tide:bedrock_bug")
                .addProperty("referenceMassGrams", -1);
        var fishFailure = assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(fish));
        assertTrue(fishFailure.getMessage().contains("fish.tide:bedrock_bug"));
        assertTrue(fishFailure.getMessage().contains("referenceMassGrams"));
        assertNotNull(fishFailure.getCause());
        var body = data();body.getAsJsonObject("bodyTypes").getAsJsonObject("small_invertebrate")
                .addProperty("exponent", "invalid");
        var bodyFailure = assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(body));
        assertTrue(bodyFailure.getMessage().contains("bodyTypes.small_invertebrate"));
        assertTrue(bodyFailure.getMessage().contains("exponent"));
    }

    @Test void emptyPolicyDoesNotInventProfilesForForeignOrMissingItems() {
        assertNull(PhysicalFishProfiles.EMPTY.fish().get("test:fish"));
        var empty = data();empty.getAsJsonObject("fish").remove("tide:bedrock_bug");
        assertTrue(PhysicalFishProfiles.parse(empty).fish().isEmpty());
    }

    @Test void schemaTwoBindsEverySpeciesToAnExplicitBoundedLengthModel() {
        var json = data(); json.addProperty("schema", 2); json.addProperty("model", "length-first-e1");
        var lengths = new JsonObject();
        lengths.add("tide:bedrock_bug", JsonParser.parseString("""
                {"typicalLowCm":3,"typicalHighCm":4.5,"minimumCm":1.5,"maximumCm":10,"basis":"Tide native bounds"}
                """));
        json.add("lengths", lengths);
        var parsed = PhysicalFishProfiles.parse(json);
        assertEquals("length-first-e1", parsed.model());
        assertEquals(10, parsed.lengths().get("tide:bedrock_bug").length(1));
        assertThrows(UnsupportedOperationException.class, () -> parsed.lengths().clear());
        var missing = json.deepCopy(); missing.getAsJsonObject("lengths").remove("tide:bedrock_bug");
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(missing));
        var extra = json.deepCopy(); extra.getAsJsonObject("lengths").add("foreign:fish", lengths.get("tide:bedrock_bug"));
        assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(extra));
        var invalid = json.deepCopy(); invalid.getAsJsonObject("lengths").getAsJsonObject("tide:bedrock_bug").addProperty("maximumCm", 1);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> PhysicalFishProfiles.parse(invalid)).getMessage().contains("lengths.tide:bedrock_bug"));
    }
}
