package design.inherent.skyweavecompat.client.input;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ModifierTapTest {
    @Test void nativePressWaitsForSoloReleaseAndDeliversOnce() {
        var tap = new ModifierTap();
        tap.press(true);
        assertFalse(tap.consume(true));
        assertFalse(tap.consume(false));
        tap.release();
        assertTrue(tap.consume(false));
        assertFalse(tap.consume(false));
    }

    @Test void fastTapsKeepTheirNativeAcknowledgementsAndOrder() {
        var tap = new ModifierTap();
        tap.press(true); tap.release(); tap.press(true); tap.release();
        assertTrue(tap.consume(true));
        assertTrue(tap.consume(true));
        assertFalse(tap.consume(false));
    }

    @Test void chordsCancelRegardlessOfWhetherNativeClickWasConsumedYet() {
        for (boolean early : new boolean[]{false, true}) {
            var tap = new ModifierTap(); tap.press(true);
            if (early) assertFalse(tap.consume(true));
            tap.otherInput(); tap.release();
            assertFalse(tap.consume(!early));
            assertFalse(tap.consume(false));
            tap.press(true); tap.release(); assertTrue(tap.consume(true));
        }
    }

    @Test void anAlreadyHeldOtherInputAndRepeatedPressesCannotRearm() {
        var tap = new ModifierTap(); tap.press(false); tap.press(true);
        assertFalse(tap.consume(true)); tap.release();
        assertFalse(tap.consume(false));
        tap.press(true); tap.otherInput(); tap.press(true); tap.release();
        assertFalse(tap.consume(true));
    }

    @Test void missingNativeOriginAndRetiredEpochCannotLendAClick() {
        var tap = new ModifierTap();
        assertFalse(tap.consume(true));
        tap.press(true); tap.release(); assertFalse(tap.consume(false));
        assertFalse(tap.consume(true));
        tap.press(true); assertFalse(tap.consume(true)); tap.cancelAll(); tap.release();
        assertFalse(tap.consume(false));
    }

    @Test void cancellingAnEarlierGestureDoesNotDiscardALaterSoloTap() {
        var tap = new ModifierTap();
        tap.press(true); tap.otherInput(); tap.release();
        tap.press(true); tap.release();
        assertFalse(tap.consume(true));
        assertTrue(tap.consume(true));
    }

    @Test void anInputAfterReleaseDoesNotTurnASoloTapIntoAChord() {
        var tap = new ModifierTap(); tap.press(true); tap.release(); tap.otherInput();
        assertTrue(tap.consume(true));
    }

    @Test void excessiveUnconsumedBurstsFailClosedUntilReleaseAndNativeDrain() {
        var tap = new ModifierTap();
        for (int i = 0; i < 33; i++) { tap.press(true); tap.release(); }
        for (int i = 0; i < 33; i++) assertFalse(tap.consume(true));
        assertFalse(tap.consume(false));
        tap.press(true); tap.release(); assertTrue(tap.consume(true));
    }
}
