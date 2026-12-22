package design.inherent.skyweavecompat.terrain;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreRulesTest {
    private final String rule = """
            {"schema":1,"feature":"test:root","family":"test:family","required":true,
             "action":"ADAPT","profile":"test:deep"}
            """;
    private final Map<String,String> bands = Map.of("test:deep","""
            {"schema":2,"expansionPercent":10,"maxExpansion":16,"thickness":64,"above":0,
             "below":0,"alternatives":3,"radius":8}
            """);
    private final Map<String,String> mode = Map.of("test:policy","{\"schema\":1,\"mode\":\"AUTOMATIC\"}");

    @Test void standaloneRetainsLegacyAndReviewedInputsResolveOnce() {
        assertEquals(OreRules.LEGACY,OreRules.parse(Map.of(),Map.of(),Map.of()));
        var policy = OreRules.parse(mode,bands,Map.of("test:first",rule));
        assertEquals(OreRules.Mode.AUTOMATIC,policy.mode());
        assertEquals("test:deep",policy.rules().get("test:root").profile());
        assertThrows(UnsupportedOperationException.class,policy.rules()::clear);
    }

    @Test void rejectsUnknownAmbiguousAndUnresolvedInputs() {
        assertThrows(IllegalArgumentException.class,() -> OreRules.parse(mode,bands,Map.of("a",rule,"b",rule)));
        var old = Map.of("test:deep",bands.get("test:deep").replace("expansionPercent","insetPercent")
                .replace("maxExpansion","maxInset").replace(":2,",":1,"));
        assertThrows(IllegalArgumentException.class,() -> OreRules.parse(mode,old,Map.of("a",rule)));
        for (String bad : new String[]{rule.replace("true","\"true\""),rule.replace("test:deep","test:missing"),
                rule.replace("ADAPT","NATIVE"),rule.replace("test:root","root"),rule.replace("schema","unknown"),
                rule.replace(":1,",":2,"),rule.replace(":1,",":1,\"schema\":1,")})
            assertThrows(IllegalArgumentException.class,() -> OreRules.parse(mode,bands,Map.of("test:first",bad)));
    }

    @Test void onlyExplicitFixedIncreasesAreAdmitted() {
        String tuned = rule.replace(":1,",":2,\"expectedCount\":7,\"attempts\":11,");
        var parsed = OreRules.parse(mode,bands,Map.of("test:first",tuned)).rules().get("test:root");
        assertEquals(11,parsed.attempts());
        assertEquals(7,parsed.expectedCount());
        for (int count : new int[]{0,7,257})
            assertThrows(IllegalArgumentException.class, () -> OreRules.parse(mode,bands,
                    Map.of("test:first",tuned.replace(":11,",":"+count+","))));
    }
}
