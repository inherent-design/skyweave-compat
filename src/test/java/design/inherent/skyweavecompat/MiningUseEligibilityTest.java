package design.inherent.skyweavecompat;

import static org.junit.jupiter.api.Assertions.*;
import design.inherent.skyweavecompat.input.MiningUseEligibility;
import org.junit.jupiter.api.Test;

class MiningUseEligibilityTest {
    private final Object actor = new Object(), world = new Object(), item = new Object(), weapon = new Object();
    private MiningUseEligibility.Context context() { return new MiningUseEligibility.Context(actor, world, item, 0, weapon, 20, .25); }
    @Test void onlyPreviouslyEligibleMiningCreatesProofAndNativeRecoveryRetiresIt() {
        var p = new MiningUseEligibility();
        p.miningReset(context(), false, true); assertFalse(p.override(context(), false));
        p.miningReset(context(), true, true); assertTrue(p.override(context(), false));
        p.miningReset(context(), false, true); assertTrue(p.override(context(), false));
        assertFalse(p.override(context(), true)); assertFalse(p.retained());
        assertFalse(p.override(context(), false));
    }
    @Test void realAttackOrWindupCannotReuseProof() {
        var p = new MiningUseEligibility(); p.miningReset(context(), true, true);
        p.clear(); assertFalse(p.override(context(), false));
        p.miningReset(context(), true, false); assertFalse(p.retained());
    }
    @Test void allSourceAndTimingChangesInvalidateWithoutResurrection() {
        var c = context();
        var changed = new MiningUseEligibility.Context[]{
                new MiningUseEligibility.Context(new Object(), world, item, 0, weapon, 20, .25),
                new MiningUseEligibility.Context(actor, new Object(), item, 0, weapon, 20, .25),
                new MiningUseEligibility.Context(actor, world, new Object(), 0, weapon, 20, .25),
                new MiningUseEligibility.Context(actor, world, item, 1, weapon, 20, .25),
                new MiningUseEligibility.Context(actor, world, item, 0, new Object(), 20, .25),
                new MiningUseEligibility.Context(actor, world, item, 0, weapon, 10, .25),
                new MiningUseEligibility.Context(actor, world, item, 0, weapon, 20, .5)};
        for (var next : changed) {
            var p = new MiningUseEligibility(); p.miningReset(c, true, true);
            assertFalse(p.override(next, false)); assertFalse(p.override(c, false));
        }
    }
    @Test void lifecycleObservationAndInvalidInputsAreConservative() {
        var p = new MiningUseEligibility(); p.miningReset(context(), true, true); p.observe(null); assertFalse(p.retained());
        for (double delay : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            p.miningReset(new MiningUseEligibility.Context(actor, world, item, 0, weapon, delay, .25), true, true);
            assertFalse(p.retained());
        }
        for (double rate : new double[]{-.1, 1.1, Double.NaN}) {
            p.miningReset(new MiningUseEligibility.Context(actor, world, item, 0, weapon, 20, rate), true, true);
            assertFalse(p.retained());
        }
    }
}
