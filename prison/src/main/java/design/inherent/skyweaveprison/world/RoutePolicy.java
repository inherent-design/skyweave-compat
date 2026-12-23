/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison.world;

import java.util.Optional;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Saved controls for construction 3 onward. Percentages select optional routes only. */
public record RoutePolicy(int spread, int raised, int upperCrossing, Optional<Integer> paired) {
    public RoutePolicy(int spread,int raised,int upperCrossing) {
        this(spread,raised,upperCrossing,Optional.empty());
    }

    public static final Codec<RoutePolicy> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(8,40).fieldOf("edge_spread").forGetter(RoutePolicy::spread),
            Codec.intRange(0,100).fieldOf("raised_percent").forGetter(RoutePolicy::raised),
            Codec.intRange(0,100).fieldOf("upper_crossing_percent").forGetter(RoutePolicy::upperCrossing),
            Codec.intRange(0,100).optionalFieldOf("paired_percent").forGetter(RoutePolicy::paired)
    ).apply(i,RoutePolicy::new));
}
