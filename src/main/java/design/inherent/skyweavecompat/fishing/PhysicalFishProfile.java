package design.inherent.skyweavecompat.fishing;

/** Physical estimates in centimetres/grams, independent of handling weight and reward grade. */
public record PhysicalFishProfile(Mode mode, double referenceSizeCm, double referenceMassGrams,
        double sizeDeviationCm, double massDeviationGrams, double exponent) {
    public enum Mode { PAIRED, POWER, MASSLESS }

    public record Estimate(double sizeCm, double massGrams) {
        public Estimate {
            if (!Double.isFinite(sizeCm) || sizeCm <= 0 || (float) sizeCm <= 0 || !Float.isFinite((float) sizeCm))
                throw new IllegalArgumentException("Physical size must be positive and representable in the native float field");
            if (!Double.isFinite(massGrams) || massGrams < 0 || massGrams > 0 && (float) massGrams == 0 || !Float.isFinite((float) massGrams))
                throw new IllegalArgumentException("Physical mass must be non-negative and representable in the native float field");
        }
    }

    public PhysicalFishProfile {
        java.util.Objects.requireNonNull(mode, "Physical model mode");
        if (!Double.isFinite(referenceSizeCm) || referenceSizeCm <= 0)
            throw new IllegalArgumentException("referenceSizeCm must be finite and positive");
        if (!Double.isFinite(referenceMassGrams) || referenceMassGrams < 0
                || mode != Mode.MASSLESS && referenceMassGrams == 0)
            throw new IllegalArgumentException("referenceMassGrams must be positive, or zero for MASSLESS");
        if (!Double.isFinite(sizeDeviationCm) || sizeDeviationCm < 0 || sizeDeviationCm >= referenceSizeCm)
            throw new IllegalArgumentException("sizeDeviationCm must be non-negative and smaller than referenceSizeCm");
        if (!Double.isFinite(massDeviationGrams) || massDeviationGrams < 0 || massDeviationGrams > referenceMassGrams)
            throw new IllegalArgumentException("massDeviationGrams must be non-negative and no greater than referenceMassGrams");
        if (!Double.isFinite(exponent) || exponent <= 0)
            throw new IllegalArgumentException("exponent must be finite and positive");
        if (mode == Mode.MASSLESS && (referenceMassGrams != 0 || massDeviationGrams != 0))
            throw new IllegalArgumentException("MASSLESS must retain zero mass");
        if (mode == Mode.POWER && (sizeDeviationCm != 0 || massDeviationGrams != 0))
            throw new IllegalArgumentException("POWER uses the supplied native size, not paired deviations");
    }

    /** Native Starcatcher grade is an inverse linear parameter, not a Gaussian/CDF percentile. */
    public Estimate estimate(double nativeSizeCm, double nativeGrade, double giantFactor) {
        if (!Double.isFinite(nativeGrade) || nativeGrade < 0 || nativeGrade > 100)
            throw new IllegalArgumentException("Native grade must be finite and from 0 through 100");
        if (!Double.isFinite(giantFactor) || giantFactor < 1)
            throw new IllegalArgumentException("Giant factor must be finite and at least one");
        double parameter = 1 - nativeGrade / 50;
        double size = (mode == Mode.POWER ? nativeSizeCm : referenceSizeCm + sizeDeviationCm * parameter) * giantFactor;
        double mass = switch (mode) {
            case MASSLESS -> 0;
            case POWER -> referenceMassGrams * Math.pow(size / referenceSizeCm, exponent);
            case PAIRED -> (referenceMassGrams + massDeviationGrams * parameter) * Math.pow(giantFactor, exponent);
        };
        return new Estimate(size, mass);
    }
}
