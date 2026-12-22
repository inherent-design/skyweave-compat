package design.inherent.skyweavecompat.terrain;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OreRosterTest {
    private static final String PLACED = """
            {"placement":[{"type":"minecraft:count","count":7},{"type":"minecraft:in_square"},
            {"type":"minecraft:height_range","height":{"type":"minecraft:trapezoid",
            "min_inclusive":{"above_bottom":-80},"max_inclusive":{"above_bottom":80}}},{"type":"minecraft:biome"}]}
            """;
    private static final String ORE = """
            {"config":{"targets":[{"target":{"predicate_type":"minecraft:tag_match","tag":"minecraft:stone_ore_replaceables"},
            "state":{"Name":"test:example"}},{"target":{"predicate_type":"minecraft:tag_match","tag":"minecraft:deepslate_ore_replaceables"},
            "state":{"Name":"test:deepslate_example"}}]}}
            """;

    @Test void ordinaryRequiresKnownModifiersAndSameMineral() {
        var placed = JsonParser.parseString(PLACED).getAsJsonObject();
        var configured = JsonParser.parseString(ORE).getAsJsonObject();
        assertTrue(OreRoster.ordinary(placed,configured,false));
        for (String bad : new String[]{PLACED.replace("minecraft:biome","create:config_filter"),
                PLACED.replace("in_square","rarity_filter"),PLACED.replace("above_bottom","unrecognized")})
            assertFalse(OreRoster.ordinary(JsonParser.parseString(bad).getAsJsonObject(),configured,true));
        for (String bad : new String[]{ORE.replace("deepslate_example","other"),ORE.replace("tag_match","random_block_match"),
                ORE.replace("stone_ore_replaceables","dirt")})
            assertFalse(OreRoster.ordinary(placed,JsonParser.parseString(bad).getAsJsonObject(),true));
    }

    @Test void automaticNeverOverridesAPriorOwnerOrAnExclusion() {
        var exclude = new OreRules.Rule("test:rule","test:feature","test:family",true,OreRules.Action.NATIVE,"",0,0);
        assertTrue(OreRoster.automatic(OreRules.Mode.AUTOMATIC,null,false,true));
        assertFalse(OreRoster.automatic(OreRules.Mode.AUTOMATIC,exclude,false,true));
        assertFalse(OreRoster.automatic(OreRules.Mode.AUTOMATIC,null,true,true));
        assertFalse(OreRoster.automatic(OreRules.Mode.AUTOMATIC,null,false,false));
        assertFalse(OreRoster.automatic(OreRules.Mode.REVIEWED,null,false,true));
    }

    @Test void singleTargetCannotBorrowOtherRock() {
        var config = JsonParser.parseString(ORE).getAsJsonObject();
        config.getAsJsonObject("config").getAsJsonArray("targets").remove(0);
        assertTrue(OreRoster.ordinary(JsonParser.parseString(PLACED).getAsJsonObject(),config,false));
        assertFalse(OreRoster.targets(config,"minecraft:stone_ore_replaceables"));
        assertTrue(OreRoster.targets(config,"minecraft:deepslate_ore_replaceables"));
    }

    @Test void neverReplaceRarityOrChangedCounts() {
        var tuned = new OreRules.Rule("test:rule","test:feature","test:family",true,OreRules.Action.ADAPT,"test:deep",7,11);
        var placed = JsonParser.parseString(PLACED).getAsJsonObject();
        assertEquals(0,OreRoster.attempts(null,placed));
        assertEquals(11,OreRoster.attempts(tuned,placed));
        for (String bad : new String[]{PLACED.replace(":7",":6"),PLACED.replace(":7",":{}"),
                PLACED.replace("minecraft:count","minecraft:rarity_filter")})
            assertThrows(IllegalStateException.class, () -> OreRoster.attempts(tuned,JsonParser.parseString(bad).getAsJsonObject()));
    }
}
