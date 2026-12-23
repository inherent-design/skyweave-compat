/* SPDX-License-Identifier: Apache-2.0 */
package design.inherent.skyweaveprison;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Live player restrictions, independent of saved progress and landing availability. */
public enum TravelBlocker {
    CLIENT("client"), REST("rest"), RIDING("riding"), PASSENGER("passenger"), SHOULDER("shoulder"),
    LEAD("lead"), CARRIED("attachment"), GUARD("carry_guard_unavailable");

    final String key;

    TravelBlocker(String key) { this.key=key; }

    // Carry On supplies fully qualified translation keys. Unknown refusals
    // must still stop travel and must never become arbitrary chat keys.
    static TravelBlocker carried(String refusal) {
        if (refusal==null) return null;
        return "skyweave_prison.travel.attachment".equals(refusal) ? CARRIED : GUARD;
    }

    private static Set<String> keys(String prefix) {
        return Stream.of(values()).map(reason->"skyweave_prison."+prefix+reason.key).collect(Collectors.toUnmodifiableSet());
    }

    public static final Set<String> REFUSALS=keys("travel.");
    public static final Set<String> BEFORE=keys("status.before_");
    public static final Set<String> BESIDE=keys("status.beside_");
    public static final Set<String> INSIDE=keys("status.inside_");
}
