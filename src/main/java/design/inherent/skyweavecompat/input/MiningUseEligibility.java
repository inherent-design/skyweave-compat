/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweavecompat.input;

import java.util.Objects;

/** A readiness proof, not an input queue or a replacement combat clock. */
public final class MiningUseEligibility {
    public record Context(Object actor, Object world, Object item, int slot, Object weapon,
            double attackDelay, double upswingRate) {
        boolean valid() { return actor != null && world != null && item != null && weapon != null
                && slot >= 0 && Double.isFinite(attackDelay) && attackDelay > 0
                && Double.isFinite(upswingRate) && upswingRate >= 0 && upswingRate <= 1; }
        boolean same(Context other) {
            return other != null && actor == other.actor && world == other.world && item == other.item
                    && slot == other.slot && Objects.equals(weapon, other.weapon)
                    && attackDelay == other.attackDelay && upswingRate == other.upswingRate;
        }
    }
    private Context ready;
    public void clear() { ready = null; }
    public boolean retained() { return ready != null; }
    public void observe(Context context) { if (ready != null && !ready.same(context)) clear(); }
    public void miningReset(Context context, boolean eligibleBeforeReset, boolean noWindup) {
        if (context == null || !context.valid() || !noWindup) { clear(); return; }
        if (eligibleBeforeReset || context.same(ready)) ready = context;
        else clear();
    }
    public boolean override(Context context, boolean naturallyEligible) {
        if (naturallyEligible || context == null || !context.valid() || !context.same(ready)) {
            clear(); return false;
        }
        return true;
    }
}
