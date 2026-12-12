package design.inherent.skyweavecompat.fishing;

import java.util.UUID;

/** Immutable prospective body; challenge and native reward grade are explicitly independent from its physical mass. */
public record FishSpecimen(UUID id, String species, String model, String profileHash,
        double lengthCm, double massGrams, double referenceRank, double challengeWeight, int challengePower,
        float rewardGrade, boolean giant, String baseRarity, boolean golden, String origin, double giantStartRank) {
    public static final int SCHEMA = 2;
    public static final double GRAMS_PER_POUND = 453.59237;

    public FishSpecimen(UUID id, String species, String model, String profileHash,
            double lengthCm, double massGrams, double referenceRank, double challengeWeight, int challengePower,
            float rewardGrade, boolean giant, String baseRarity, boolean golden, String origin) {
        this(id, species, model, profileHash, lengthCm, massGrams, referenceRank, challengeWeight, challengePower,
                rewardGrade, giant, baseRarity, golden, origin, 1);
    }

    public FishSpecimen {
        java.util.Objects.requireNonNull(id);
        if (species == null || !species.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || species.length() > 256)
            throw new IllegalArgumentException("Invalid specimen species");
        for (String text : new String[]{model, profileHash, baseRarity, origin})
            if (text == null || text.isBlank() || text.length() > 256) throw new IllegalArgumentException("Invalid specimen provenance");
        if (!model.matches("[a-z0-9_.-]{1,64}") || !profileHash.matches("[a-f0-9]{64}")
                || !baseRarity.matches("[A-Z_]{1,32}") || !origin.matches("[a-z0-9_-]{1,64}"))
            throw new IllegalArgumentException("Invalid bounded model/hash/rarity/origin identity");
        new PhysicalFishProfile.Estimate(lengthCm, massGrams);
        FishLengthModel.unit(referenceRank);
        if (!Double.isFinite(giantStartRank) || giantStartRank <= 0 || giantStartRank > 1
                || giantStartRank < 1 && (giant ? referenceRank < giantStartRank : referenceRank > giantStartRank))
            throw new IllegalArgumentException("Specimen size rank is outside its declared ordinary/giant band");
        if (!Double.isFinite(challengeWeight) || challengeWeight < 0 || challengePower < 0 || challengePower > 6)
            throw new IllegalArgumentException("Invalid independently calibrated native challenge");
        if (!Float.isFinite(rewardGrade) || rewardGrade < 0 || rewardGrade > 100)
            throw new IllegalArgumentException("Invalid native reward grade");
    }

    public double pounds() { return massGrams / GRAMS_PER_POUND; }
    public FishSpecimen golden(boolean value) {
        return new FishSpecimen(id, species, model, profileHash, lengthCm, massGrams, referenceRank,
                challengeWeight, challengePower, rewardGrade, giant, baseRarity, value, origin, giantStartRank);
    }
}
