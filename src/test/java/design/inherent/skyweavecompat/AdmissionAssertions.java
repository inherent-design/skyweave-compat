package design.inherent.skyweavecompat;

import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;

/** Optional incompatibility must be an observable complete selection, never a swallowed failure. */
public final class AdmissionAssertions {
    private AdmissionAssertions() {}
    public static FeatureSelection assertUnavailable(Supplier<FeatureSelection> attempt) {
        return assertUnavailable(attempt, "optional adapter");
    }
    public static FeatureSelection assertUnavailable(Supplier<FeatureSelection> attempt, String context) {
        FeatureSelection result = assertDoesNotThrow(attempt::get, context);
        var rejected = result.reasons().entrySet().stream()
                .filter(e -> e.getValue().kind() == FeatureSelection.InactiveKind.INCOMPATIBLE).toList();
        assertFalse(rejected.isEmpty(), context + " must expose dependency incompatibility");
        for (var entry : rejected) {
            assertFalse(result.enabled(entry.getKey()), context);
            assertTrue(result.inactive().get(entry.getKey()).contains("native behavior retained"), context);
            String details = String.join("; ", entry.getValue().details());
            for (String field : new String[]{"developed against ", "accepts ", "installed "})
                assertTrue(details.contains(field), context + ": missing " + field);
        }
        return result;
    }
}
