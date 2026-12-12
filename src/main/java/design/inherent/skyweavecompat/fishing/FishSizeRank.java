package design.inherent.skyweavecompat.fishing;

/** Species-relative size score. Bands express ordering, not the frequency of catches. */
public final class FishSizeRank {
    private FishSizeRank() {}
    public static double project(double ordinaryQuantile, boolean giant, double length, double ordinaryMaximum, double giantStart) {
        FishLengthModel.unit(ordinaryQuantile);
        if (!Double.isFinite(giantStart) || giantStart <= 0 || giantStart > 1
                || !Double.isFinite(length) || length <= 0 || !Double.isFinite(ordinaryMaximum) || ordinaryMaximum <= 0)
            throw new IllegalArgumentException("Invalid species size-rank domain");
        if (giantStart == 1) return ordinaryQuantile; // Existing model's recorded interpretation.
        if (!giant) return giantStart * ordinaryQuantile;
        // The tail continues monotonically with physical size, approaching 100 without
        // inventing a giant frequency or treating every giant as the same maximum fish.
        return 1 - (1 - giantStart) * Math.min(1, ordinaryMaximum / length);
    }
    public static float nativeGrade(double rank, double giantStart) {
        FishLengthModel.unit(rank);
        if (!Double.isFinite(giantStart) || giantStart <= 0 || giantStart > 1)
            throw new IllegalArgumentException("Invalid species giant band");
        // SC4's grade cannot encode the giant tail. Preserve its ordinary economy scale
        // and explicit saturation instead of silently repricing fish with a UI change.
        return (float) (100 * (1 - Math.min(1, rank / giantStart)));
    }
}
