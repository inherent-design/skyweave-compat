package design.inherent.skyweaveprison.world;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class RegionPlanTest {
    @Test void everyRoomReachesCourtyardAcrossPositiveAndNegativeRegions() {
        for (long seed : new long[]{0, 1527, Long.MIN_VALUE, -17}) {
            var plan = new RegionPlan(seed);
            for (int rx = -3; rx <= 3; rx++) for (int rz = -3; rz <= 3; rz++) {
                var start = new RegionPlan.Cell(rx * 8 + 4, rz * 8 + 4);
                var reached = new HashSet<RegionPlan.Cell>(); var todo = new ArrayDeque<RegionPlan.Cell>();
                todo.add(start); reached.add(start);
                while (!todo.isEmpty()) {
                    var cell = todo.removeFirst();
                    for (var next : neighbors(cell)) {
                        assertEquals(plan.connects(cell, next), plan.connects(next, cell));
                        if (Math.floorDiv(next.x(), 8) != rx || Math.floorDiv(next.z(), 8) != rz) continue;
                        if (plan.connects(cell, next) && reached.add(next)) todo.add(next);
                    }
                }
                assertEquals(64, reached.size(), "Disconnected region " + rx + "," + rz);
            }
        }
    }
    @Test void regionPortsAgreeAndOtherBoundaryCellsStayClosed() {
        var plan = new RegionPlan(1527);
        for (int region = -12; region <= 12; region++) for (int local = 0; local < 8; local++) {
            assertEquals(local == 4, plan.connects(new RegionPlan.Cell(region * 8 + 7, local), new RegionPlan.Cell(region * 8 + 8, local)));
            assertEquals(local == 4, plan.connects(new RegionPlan.Cell(local, region * 8 + 7), new RegionPlan.Cell(local, region * 8 + 8)));
        }
        assertEquals(-1, RegionPlan.region(-1));
        assertEquals(new RegionPlan.Cell(-1, -2), RegionPlan.cell(-1, -17));
    }
    @Test void visitationOrderDoesNotChangeDistrictsOrConnections() {
        var plan = new RegionPlan(1527); var cells = new ArrayList<RegionPlan.Cell>();
        for (int x = -16; x < 16; x++) for (int z = -16; z < 16; z++) cells.add(new RegionPlan.Cell(x,z));
        var original = new HashMap<RegionPlan.Cell, RegionPlan.District>(); cells.forEach(c -> original.put(c, plan.district(c)));
        Collections.shuffle(cells, new Random(3));
        cells.parallelStream().forEach(c -> assertEquals(original.get(c), new RegionPlan(1527).district(c)));
        assertTrue(cells.stream().anyMatch(c -> new RegionPlan(1).district(c) != new RegionPlan(2).district(c)));
    }
    private static List<RegionPlan.Cell> neighbors(RegionPlan.Cell c) {
        return List.of(new RegionPlan.Cell(c.x()+1,c.z()),new RegionPlan.Cell(c.x()-1,c.z()),
                new RegionPlan.Cell(c.x(),c.z()+1),new RegionPlan.Cell(c.x(),c.z()-1));
    }
}
