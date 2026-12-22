package design.inherent.skyweavecompat.terrain;

import java.util.Optional;

/** Version two maps placement origins only. The geological frame remains the material datum. */
public record OreBand(int expansionPercent, int maxExpansion, int thickness, int above, int below, int alternatives, int radius) {
    public static final OreBand REFERENCE = new OreBand(0, 0, 0, 0, 0, 0, 0);

    public OreBand {
        if (expansionPercent < 0 || expansionPercent >= 50 || maxExpansion < 0 || maxExpansion > 448
                || thickness < 0 || thickness > 896 || above < 0 || below < 0 || above > 895 || below > 895
                || (thickness > 0 && thickness < above + below + 1)
                || alternatives < 0 || alternatives > 3 || radius < 0 || radius > 8
                || (alternatives == 0) != (radius == 0) || thickness == 0 && (above + below + alternatives != 0)) {
            throw new IllegalArgumentException("Invalid ore expansion, cover or search bounds");
        }
    }

    public int map(GeologicalFrame frame, int reference) {
        if (!frame.containsReference(reference)) throw new IllegalArgumentException("Outside reference height");
        int original = frame.toWorld(reference);
        int depth = frame.toWorld(0) - frame.bottom();
        int lift = Math.min(maxExpansion, (int)((long)depth * expansionPercent / 100));
        // Grow from the unchanged bottom. Carry the full lift through the upper tail
        // of the same placement so the mapping never folds back at reference zero.
        int distance = Math.min(0, reference) - GeologicalFrame.REFERENCE_BOTTOM;
        return original + lift * distance / -GeologicalFrame.REFERENCE_BOTTOM;
    }

    public record Interval(int first, int last) {}

    /** Exact inclusive preimage for mining guidance. A stretched band skips some origin heights. */
    public Optional<Interval> origins(GeologicalFrame frame, int y) {
        int first = lowerBound(frame, y);
        if (first == 320 || map(frame, first) != y) return Optional.empty();
        return Optional.of(new Interval(first, lowerBound(frame, (long)y + 1) - 1));
    }

    private int lowerBound(GeologicalFrame frame, long value) {
        int low = -64, high = 320;
        while (low < high) {
            int mid = low + (high - low) / 2;
            if (map(frame, mid) < value) low = mid + 1;
            else high = mid;
        }
        return low;
    }

    public boolean covered(int bottom, int top, int y) {
        return top - bottom + 1 >= thickness && top - y >= above && y - bottom >= below;
    }
}
