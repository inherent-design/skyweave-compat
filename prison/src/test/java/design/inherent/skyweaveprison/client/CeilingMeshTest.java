/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.client;
import design.inherent.reflection.client.CeilingMesh;

import design.inherent.skyweaveprison.world.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static design.inherent.skyweaveprison.world.PrisonSpatialPlan.Material.*;
import static org.junit.jupiter.api.Assertions.*;

class CeilingMeshTest {
    private static int verify(int[] rows) {
        var original = rows.clone();
        int[] result = new int[16];
        var faces = CeilingMesh.partition(rows);
        for (var face : faces) {
            assertTrue(face.x() >= 0 && face.x() < face.endX() && face.endX() <= 16);
            assertTrue(face.z() >= 0 && face.z() < face.endZ() && face.endZ() <= 16);
            for (int z = face.z(); z < face.endZ(); z++) for (int x = face.x(); x < face.endX(); x++) {
                assertEquals(0, result[z] & (1 << x), "duplicate face");
                result[z] |= 1 << x;
            }
        }
        assertArrayEquals(original, rows);
        assertArrayEquals(original, result);
        return faces.size();
    }

    @Test void holesAndPartialRowsSurviveBatching() {
        int[] rows = new int[16];
        assertEquals(0, verify(rows));
        Arrays.fill(rows, 65535);
        assertEquals(1, verify(rows));
        rows[3] ^= 1 << 7;
        assertEquals(4, verify(rows));
        var random = new SplittableRandom(93);
        for (int i = 0; i < 256; i++) {
            Arrays.setAll(rows, z -> random.nextInt(65536));
            verify(rows);
        }
        assertThrows(IllegalArgumentException.class, () -> CeilingMesh.partition(new int[15]));
        rows[10] = 65536;
        assertThrows(IllegalArgumentException.class, () -> CeilingMesh.partition(rows));
    }

    @Test void generatedPlanesAcrossSignedChunkAndRegionSeams() {
        var policy = new CourtPolicy(1, 20, 20, 10, "dndecor:andesite_sheet_metal",
                "createdeco:industrial_iron_catwalk", "kaleidoscope_cookery:table_oak",
                "refurbished_furniture:white_basin", "refurbished_furniture:white_kitchen_sink",
                "refurbished_furniture:white_toilet");
        var provider = new MainIslands(2000, 1, (x,z) -> x != 0 || z != 0 ? null :
                new MainIslands.Main(new MainIslands.Key(0,0,1), -1,220,8,-201,120,-172,199,280,188));
        var rotations = new HashSet<Integer>();
        var heights = new HashSet<Integer>();
        for (int seed = 0; seed < 24; seed++) {
            var network = new CourtNetwork(seed, policy, provider);
            var socket = network.plan(-1,0).sockets().getFirst();
            int y = 16 + socket.height() - 2;
            int covered = 0;
            for (int rx = -1; rx <= 0; rx++) for (int rz = -1; rz <= 0; rz++) {
                var plan = network.plan(rx,rz).structure();
                for (int ox = rx == 0 ? 0 : 160; ox < (rx == 0 ? 96 : 256); ox += 16)
                    for (int oz = rz == 0 ? 0 : 160; oz < (rz == 0 ? 96 : 256); oz += 16) {
                        int[] mask = new int[16];
                        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                            if (plan.materialAt(ox+x,y,oz+z) != SKY) continue;
                            assertEquals(WALL, plan.materialAt(ox+x,y+1,oz+z));
                            mask[z] |= 1 << x;
                            covered++;
                        }
                        assertTrue(verify(mask) <= 1);
                    }
            }
            int side = socket.radius() * 2 - 1;
            assertEquals(side * side, covered);
            rotations.add(socket.turns());
            heights.add(socket.height());
        }
        assertEquals(Set.of(0,1,2,3), rotations);
        assertEquals(Set.of(27,65,97,129), heights);
    }
}
