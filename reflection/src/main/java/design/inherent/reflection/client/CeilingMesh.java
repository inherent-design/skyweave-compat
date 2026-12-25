/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.reflection.client;

import java.util.ArrayList;
import java.util.List;

/** Greedy partition of a single chunk row plane. Exclusive maxima keep seams exact. */
public final class CeilingMesh {
    public record Face(int x, int z, int endX, int endZ) {}

    public static List<Face> partition(int[] masks) {
        if (masks.length != 16) throw new IllegalArgumentException("Expected 16 rows");
        int[] rows = masks.clone();
        var faces = new ArrayList<Face>();
        for (int z = 0; z < 16; z++) {
            if ((rows[z] & ~0xffff) != 0) throw new IllegalArgumentException("Outside chunk");
            while (rows[z] != 0) {
                int x = Integer.numberOfTrailingZeros(rows[z]);
                int width = Integer.numberOfTrailingZeros(~(rows[z] >>> x));
                int strip = ((1 << width) - 1) << x;
                int end = z;
                while (end < 16 && (rows[end] & strip) == strip) {
                    rows[end++] &= ~strip;
                }
                faces.add(new Face(x, z, x + width, end));
            }
        }
        return List.copyOf(faces);
    }
}
