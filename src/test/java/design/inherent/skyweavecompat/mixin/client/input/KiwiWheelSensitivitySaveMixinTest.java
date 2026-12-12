package design.inherent.skyweavecompat.mixin.client.input;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import design.inherent.skyweavecompat.client.input.WheelSensitivitySaveScope;
import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class KiwiWheelSensitivitySaveMixinTest {
    private static final class Wheel extends KiwiWheelSensitivitySaveMixin<Double> {}

    private static Double get(Wheel wheel, Operation<Double> nativeGetter) {
        try {
            var method = KiwiWheelSensitivitySaveMixin.class.getDeclaredMethod(
                    "skyweave$saveStoredWheelSensitivity", Operation.class);
            method.setAccessible(true);
            return (Double) method.invoke(wheel, nativeGetter);
        } catch (InvocationTargetException failure) {
            throw (RuntimeException) failure.getCause();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    @Test void savingExactWheelBypassesModifiedEarlyReturn() {
        var wheel = new Wheel();
        wheel.value = 3.9810717055349722;
        var calls = new AtomicInteger();
        Operation<Double> earlyReturn = args -> { calls.incrementAndGet(); return wheel.value * 4; };
        WheelSensitivitySaveScope.save(wheel, () -> assertEquals(wheel.value, get(wheel, earlyReturn)));
        assertEquals(0, calls.get());
        assertEquals(wheel.value * 4, get(wheel, earlyReturn));
        assertEquals(1, calls.get());
    }

    @Test void otherOptionAndOutsideSaveKeepOriginalResults() {
        var wheel = new Wheel();
        wheel.value = 2.0;
        WheelSensitivitySaveScope.save(new Object(), () -> assertEquals(8.0, get(wheel, args -> 8.0)));
        assertEquals(8.0, get(wheel, args -> 8.0));
    }

    @Test void nativeFailureOutsideScopeStillPropagates() {
        var wheel = new Wheel();
        var failure = new IllegalStateException("native getter");
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> get(wheel, args -> { throw failure; })));
    }
}
