package design.inherent.skyweavecompat.terrain;

/** Guide targets, not sampled blocks. Keep the drill in the wider part of the lower body. */
record MiningLevels(int low, int high, int gold, int iron) {
    static MiningLevels forFrame(GeologicalFrame frame, OreBand gold) {
        int span = frame.surface() - frame.bottom();
        return new MiningLevels(frame.bottom() + span / 8, frame.bottom() + span / 5,
                gold.map(frame, -16), frame.toWorld(16));
    }
}
