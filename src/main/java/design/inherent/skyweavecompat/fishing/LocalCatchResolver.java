package design.inherent.skyweavecompat.fishing;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/** One deterministic population and weighted draw over candidates already admitted by their native owners. */
public final class LocalCatchResolver {
    public enum Medium { WATER, LAVA, SKY, VOID }
    public enum Budget { FISH, JUNK, TREASURE, EVENT }

    public record Candidate<T>(String item, String provider, Budget budget, double weight, Supplier<T> create) {
        public Candidate {
            Objects.requireNonNull(item); Objects.requireNonNull(provider);
            Objects.requireNonNull(budget); Objects.requireNonNull(create);
            if (!item.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || provider.isBlank()
                    || !Double.isFinite(weight) || weight <= 0)
                throw new IllegalArgumentException("Invalid native catch candidate: " + item);
        }
    }

    public record Policy(int regionWidth, double residentFraction, double visitorWeight) {
        public static final Policy DEFAULT = new Policy(512, 0.35, 0.03);
        public Policy {
            if (regionWidth < 16 || regionWidth > 16384)
                throw new IllegalArgumentException("regionWidth must be from 16 through 16384 blocks; got " + regionWidth);
            if (!Double.isFinite(residentFraction) || residentFraction < 0 || residentFraction > 1)
                throw new IllegalArgumentException("residentFraction must be finite and from 0 through 1; got " + residentFraction);
            if (!Double.isFinite(visitorWeight) || visitorWeight < 0 || visitorWeight > 1)
                throw new IllegalArgumentException("visitorWeight must be finite and from 0 through 1; got " + visitorWeight);
        }
    }

    /** Coordinates belong to the actual tackle, not the angler, spawn, or a visited-chunk cache. */
    public record Place(long seed, String dimension, String biome, Medium medium, int x, int z) {
        public Place { Objects.requireNonNull(dimension); Objects.requireNonNull(biome); Objects.requireNonNull(medium); }
    }

    private LocalCatchResolver() {}

    /** Does not invoke a catch factory, consume bait, write a ledger, or draw another random number. */
    public static <T> Optional<Candidate<T>> choose(Collection<Candidate<T>> eligible, Budget budget,
            Place place, Policy policy, double unitDraw) {
        if (!Double.isFinite(unitDraw) || unitDraw < 0 || unitDraw >= 1)
            throw new IllegalArgumentException("Fishing draw must be in [0,1)");
        var unique = new TreeMap<String, Candidate<T>>();
        for (var candidate : eligible) {
            if (candidate.budget != budget) continue;
            unique.merge(candidate.item, candidate, LocalCatchResolver::preferNative);
        }
        // Divide by the largest weight before summing: an otherwise valid large native
        // weight must not overflow the common pool or erase smaller finite weights.
        double maximum = unique.values().stream().mapToDouble(Candidate::weight).max().orElse(1);
        double total = 0;
        for (var candidate : unique.values()) total += effective(candidate, place, policy) / maximum;
        if (total <= 0) return Optional.empty();
        double cursor = unitDraw * total;
        Candidate<T> last = null;
        for (var candidate : unique.values()) {
            double weight = effective(candidate, place, policy) / maximum;
            if (weight <= 0) continue;
            last = candidate;
            cursor -= weight;
            if (cursor < 0) return Optional.of(candidate);
        }
        return Optional.ofNullable(last); // Final floating-point rounding only.
    }

    private static <T> Candidate<T> preferNative(Candidate<T> left, Candidate<T> right) {
        String namespace = left.item.substring(0, left.item.indexOf(':'));
        boolean leftNative = namespace.equals(left.provider), rightNative = namespace.equals(right.provider);
        if (leftNative != rightNative) return leftNative ? left : right;
        int provider = left.provider.compareTo(right.provider);
        if (provider != 0) return provider < 0 ? left : right;
        // Identical native/import rows never multiply a species' chance. The stronger
        // eligible row wins independently of registration order.
        return left.weight >= right.weight ? left : right;
    }

    public static boolean resident(String item, Place place, Policy policy) {
        long hash = mix(place.seed ^ 0x6e61746976656669L);
        hash = text(hash, place.dimension); hash = text(hash, place.biome);
        hash = text(hash, place.medium.name()); hash = text(hash, item);
        hash = mix(hash ^ Math.floorDiv(place.x, policy.regionWidth));
        hash = mix(hash ^ Long.rotateLeft(Math.floorDiv(place.z, policy.regionWidth), 32));
        double unit = (hash >>> 11) * 0x1.0p-53;
        return unit < policy.residentFraction;
    }

    private static double effective(Candidate<?> candidate, Place place, Policy policy) {
        // Trophies/events and non-fish budgets retain native distribution. Locality
        // supplements native fish restrictions and rarity; it never admits a forbidden fish.
        return candidate.weight * (candidate.budget != Budget.FISH || resident(candidate.item, place, policy)
                ? 1 : policy.visitorWeight);
    }

    private static long text(long hash, String text) {
        for (int i = 0; i < text.length(); i++) hash = mix(hash ^ text.charAt(i));
        return mix(hash ^ text.length());
    }

    private static long mix(long value) {
        value = (value ^ value >>> 30) * 0xbf58476d1ce4e5b9L;
        value = (value ^ value >>> 27) * 0x94d049bb133111ebL;
        return value ^ value >>> 31;
    }
}
