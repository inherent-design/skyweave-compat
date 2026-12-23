/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** Keep the original two-block samples and also consider adjacent columns.
 * Never expand the center ticket or the accepted island bounds. */
public final class LandingColumns {
    private LandingColumns() {}
    public record Column(int x, int z) {}
    private static final List<Column> OFFSETS = IntStream.rangeClosed(-6,6).boxed()
            .flatMap(x -> IntStream.rangeClosed(-6,6).mapToObj(z -> new Column(x,z)))
            .filter(c -> (Math.abs(c.x)<=2 && Math.abs(c.z)<=2) || (c.x%2==0 && c.z%2==0))
            .sorted(Comparator.comparingInt(c -> c.x*c.x+c.z*c.z))
            .toList();

    public static List<Column> candidates(MainIslands.Main main) {
        return OFFSETS.stream()
                .map(d -> new Column(main.x()+d.x,main.z()+d.z))
                .filter(c -> (c.x>>4)==(main.x()>>4) && (c.z>>4)==(main.z()>>4))
                .filter(c -> c.x>=main.minX() && c.x<=main.maxX() && c.z>=main.minZ() && c.z<=main.maxZ())
                .toList();
    }
}
