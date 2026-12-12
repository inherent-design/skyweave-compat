package design.inherent.skyweavecompat.fishing;

/** Bounded lognormal length distribution. The typical bounds are its untruncated q10 and q90. */
public record FishLengthModel(double typicalLowCm, double typicalHighCm, double minimumCm, double maximumCm) {
    private static final double Z90 = 1.2815515655446004;

    public FishLengthModel {
        if (!Double.isFinite(minimumCm) || !Double.isFinite(maximumCm)
                || !Double.isFinite(typicalLowCm) || !Double.isFinite(typicalHighCm)
                || minimumCm <= 0 || minimumCm > typicalLowCm || typicalLowCm > typicalHighCm
                || typicalHighCm > maximumCm || maximumCm > Float.MAX_VALUE)
            throw new IllegalArgumentException("Length bounds must be finite, positive, and ordered: minimum, typical low/high, maximum");
        if (typicalLowCm == typicalHighCm && (minimumCm != typicalLowCm || maximumCm != typicalHighCm))
            throw new IllegalArgumentException("A zero-deviation length model must declare one fixed ordinary length");
    }

    /** A caller supplies the one admitted size quantile; projections and reads consume no randomness. */
    public double length(double quantile) {
        unit(quantile);
        if (typicalLowCm == typicalHighCm) return typicalLowCm;
        if (quantile == 0) return minimumCm;
        if (quantile == 1) return maximumCm;
        double low = cdf(minimumCm), high = cdf(maximumCm);
        double target = low + (high - low) * quantile;
        double left = Math.log(minimumCm), right = Math.log(maximumCm);
        for (int i = 0; i < 64; i++) {
            double middle = (left + right) * .5;
            if (cdf(Math.exp(middle)) < target) left = middle; else right = middle;
        }
        return Math.exp((left + right) * .5);
    }

    public double rank(double lengthCm) {
        if (!Double.isFinite(lengthCm) || lengthCm <= 0) throw new IllegalArgumentException("Length must be positive and finite");
        if (typicalLowCm == typicalHighCm) return lengthCm < typicalLowCm ? 0 : lengthCm > typicalLowCm ? 1 : .5;
        if (lengthCm <= minimumCm) return 0;
        if (lengthCm >= maximumCm) return 1;
        double low = cdf(minimumCm), high = cdf(maximumCm);
        return Math.clamp((cdf(lengthCm) - low) / (high - low), 0, 1);
    }

    private double cdf(double length) {
        double mu = (Math.log(typicalLowCm) + Math.log(typicalHighCm)) * .5;
        double sigma = (Math.log(typicalHighCm) - Math.log(typicalLowCm)) / (2 * Z90);
        double z = (Math.log(length) - mu) / sigma;
        // Normal CDF approximation (absolute error below 7.5e-8); inversion uses this same monotone function.
        double x = Math.abs(z), t = 1 / (1 + .2316419 * x);
        double tail = .3989422804014327 * Math.exp(-x * x / 2) * t
                * (.319381530 + t * (-.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
        return z >= 0 ? 1 - tail : tail;
    }

    static void unit(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 1)
            throw new IllegalArgumentException("Reference rank must be finite and from zero through one");
    }
}
