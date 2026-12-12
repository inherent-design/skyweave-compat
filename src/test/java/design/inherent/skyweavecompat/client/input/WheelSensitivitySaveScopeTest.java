package design.inherent.skyweavecompat.client.input;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WheelSensitivitySaveScopeTest {
    private record Owner(Object wheel) { Owner() { this(new Object()); } }

    @Test void onlyTheSavingOwnersExactWheelUsesStoredValue() {
        var owner = new Owner();
        var otherOwner = new Owner();
        var otherOption = new Object();
        assertEquals(4.0, WheelSensitivitySaveScope.value(owner.wheel(), 1.0, 4.0));
        WheelSensitivitySaveScope.save(owner.wheel(), () -> {
            assertEquals(1.0, WheelSensitivitySaveScope.value(owner.wheel(), 1.0, 4.0));
            assertEquals(4.0, WheelSensitivitySaveScope.value(otherOwner.wheel(), 1.0, 4.0));
            assertEquals(4.0, WheelSensitivitySaveScope.value(otherOption, 1.0, 4.0));
            assertEquals(1.0, WheelSensitivitySaveScope.value(owner.wheel(), 1.0, 1.0));
        });
        assertEquals(4.0, WheelSensitivitySaveScope.value(owner.wheel(), 1.0, 4.0));
    }

    @Test void nestedOwnersRestoreTheOuterScopeIncludingExceptionalExit() {
        var outer = new Owner();
        var inner = new Owner();
        var failure = new IllegalStateException("native save failed");
        WheelSensitivitySaveScope.save(outer.wheel(), () -> {
            assertSame(failure, assertThrows(IllegalStateException.class,
                    () -> WheelSensitivitySaveScope.save(inner.wheel(), () -> {
                        assertEquals(4.0, WheelSensitivitySaveScope.value(outer.wheel(), 1.0, 4.0));
                        assertEquals(1.0, WheelSensitivitySaveScope.value(inner.wheel(), 1.0, 4.0));
                        throw failure;
                    })));
            assertEquals(1.0, WheelSensitivitySaveScope.value(outer.wheel(), 1.0, 4.0));
            assertEquals(4.0, WheelSensitivitySaveScope.value(inner.wheel(), 1.0, 4.0));
            WheelSensitivitySaveScope.save(outer.wheel(), () ->
                    assertEquals(1.0, WheelSensitivitySaveScope.value(outer.wheel(), 1.0, 4.0)));
            assertEquals(1.0, WheelSensitivitySaveScope.value(outer.wheel(), 1.0, 4.0));
        });
        assertEquals(4.0, WheelSensitivitySaveScope.value(outer.wheel(), 1.0, 4.0));
        assertEquals(4.0, WheelSensitivitySaveScope.value(inner.wheel(), 1.0, 4.0));
    }

    @Test void exceptionsReleaseTheScopeWithoutChangingStoredOrPublicObjects() {
        Object wheel = new Object(), stored = new Object(), modified = new Object();
        assertThrows(IllegalArgumentException.class, () -> WheelSensitivitySaveScope.save(wheel, () -> {
            assertSame(stored, WheelSensitivitySaveScope.value(wheel, stored, modified));
            throw new IllegalArgumentException("native save failed");
        }));
        assertSame(modified, WheelSensitivitySaveScope.value(wheel, stored, modified));
        assertThrows(NullPointerException.class, () -> WheelSensitivitySaveScope.save(null, () -> fail("invalid owner")));
        assertSame(modified, WheelSensitivitySaveScope.value(null, stored, modified));
    }

    @Test void aDifferentThreadDoesNotInheritTheSaveScope() {
        var owner = new Owner();
        var result = new AtomicReference<Double>();
        WheelSensitivitySaveScope.save(owner.wheel(), () -> {
            var thread = new Thread(() -> result.set(WheelSensitivitySaveScope.value(owner.wheel(), 1.0, 4.0)));
            thread.start();
            try { thread.join(); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
            assertEquals(1.0, WheelSensitivitySaveScope.value(owner.wheel(), 1.0, 4.0));
        });
        assertEquals(4.0, result.get());
    }
}
