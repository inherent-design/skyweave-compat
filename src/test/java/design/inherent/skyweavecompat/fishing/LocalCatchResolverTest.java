package design.inherent.skyweavecompat.fishing;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static design.inherent.skyweavecompat.fishing.LocalCatchResolver.*;

class LocalCatchResolverTest {
    private static final Place PLACE = new Place(42, "minecraft:overworld", "minecraft:river", Medium.WATER, -1, -1);
    private static final Policy ALL = new Policy(512, 1, 0);

    private static Candidate<String> fish(String item, String provider, double weight) {
        return new Candidate<>(item, provider, Budget.FISH, weight, () -> item);
    }

    @Test void combinesBothProvidersWithoutShadowingOrDuplicatingImports() {
        var tide = fish("tide:anchovy", "tide", 1);
        var imported = fish("tide:anchovy", "starcatcher", 1000);
        var starcatcher = fish("starcatcher:cloudfin", "starcatcher", 1);
        var pool = List.of(tide, imported, starcatcher);
        assertEquals(starcatcher, choose(pool, Budget.FISH, PLACE, ALL, 0.25).orElseThrow());
        assertEquals(tide, choose(pool, Budget.FISH, PLACE, ALL, 0.75).orElseThrow());
        assertEquals(choose(pool, Budget.FISH, PLACE, ALL, 0.75),
                choose(List.of(starcatcher, imported, tide), Budget.FISH, PLACE, ALL, 0.75));
    }

    @Test void constructionAndSelectionDoNotRollOtherCatchesOrTriggerNativeLedgers() {
        var calls = new AtomicInteger();
        var selected = new Candidate<>("tide:anchovy", "tide", Budget.FISH, 1, calls::incrementAndGet);
        var choice = choose(List.of(selected), Budget.FISH, PLACE, ALL, 0.4).orElseThrow();
        assertEquals(0, calls.get());
        assertEquals(1, choice.create().get());
        assertEquals(1, calls.get());
    }

    @Test void budgetSelectionDoesNotTurnTreasureOrJunkIntoFish() {
        var treasure = new Candidate<>("minecraft:enchanted_book", "minecraft", Budget.TREASURE, 1, () -> "book");
        assertTrue(choose(List.of(treasure), Budget.FISH, PLACE, ALL, 0).isEmpty());
        assertEquals(treasure, choose(List.of(treasure), Budget.TREASURE, PLACE, new Policy(512, 0, 0), 0).orElseThrow());
    }

    @Test void conditionalEligibilityCannotChangeAnotherSpeciesResidentMembership() {
        var item = "tide:anchovy";
        boolean before = resident(item, PLACE, Policy.DEFAULT);
        choose(List.of(fish(item, "tide", 1), fish("starcatcher:cloudfin", "starcatcher", 4)),
                Budget.FISH, PLACE, Policy.DEFAULT, 0.8);
        assertEquals(before, resident(item, PLACE, Policy.DEFAULT));
        var adjacent = new Place(42, PLACE.dimension(), PLACE.biome(), Medium.WATER, -512, -512);
        assertEquals(before, resident(item, adjacent, Policy.DEFAULT));
    }

    @Test void emptyLocalSetAndZeroVisitorsRemainEmptyInsteadOfInventingAForbiddenCatch() {
        assertTrue(choose(List.of(fish("tide:anchovy", "tide", 1)), Budget.FISH,
                PLACE, new Policy(512, 0, 0), 0.2).isEmpty());
    }

    @Test void finiteLargeWeightsAndEndpointDrawsRemainUsable() {
        var pool = List.of(fish("tide:a", "tide", Double.MAX_VALUE), fish("tide:b", "tide", Double.MAX_VALUE));
        assertEquals("tide:a", choose(pool, Budget.FISH, PLACE, ALL, 0).orElseThrow().item());
        assertEquals("tide:b", choose(pool, Budget.FISH, PLACE, ALL, Math.nextDown(1.0)).orElseThrow().item());
        assertThrows(IllegalArgumentException.class, () -> choose(pool, Budget.FISH, PLACE, ALL, 1));
        assertThrows(IllegalArgumentException.class, () -> choose(pool, Budget.FISH, PLACE, ALL, Double.NaN));
    }

    @Test void invalidPolicyReportsItsFieldAndDomainWithoutChangingValidEndpoints() {
        assertDoesNotThrow(() -> new Policy(16, 0, 0));
        assertDoesNotThrow(() -> new Policy(16384, 1, 1));
        var region = assertThrows(IllegalArgumentException.class, () -> new Policy(15, 0, 0));
        assertTrue(region.getMessage().contains("regionWidth"));
        assertTrue(region.getMessage().contains("16 through 16384 blocks"));
        var resident = assertThrows(IllegalArgumentException.class, () -> new Policy(512, 2, 0));
        assertTrue(resident.getMessage().contains("residentFraction"));
        assertTrue(resident.getMessage().contains("0 through 1"));
        assertTrue(resident.getMessage().contains("2.0"));
        var visitor = assertThrows(IllegalArgumentException.class, () -> new Policy(512, 0, Double.NaN));
        assertTrue(visitor.getMessage().contains("visitorWeight"));
        assertTrue(visitor.getMessage().contains("finite"));
    }
}
