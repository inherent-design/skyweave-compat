package design.inherent.wayfinder;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.CancellationException;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

class TravelSurveyTest {
    private static final class Survey implements TravelSurvey {
        boolean active = true;
        int calls;
        int missing = Integer.MAX_VALUE;

        public boolean active() { return active; }

        public IntPredicate column(int x, int y, int z) {
            calls++;
            if (x == missing) throw new IllegalStateException("missing");
            if (x == -19) active = false;
            return height -> x == -20 && (height >= 4 && height < 7 || height >= 36 && height < 38);
        }
    }

    @Test void verticalStackStopsAtTheFirstOccupiedCellAndReusesTheColumn() {
        var survey = new Survey();
        var ray = new SightRay(-19.5, 70.5, 0, 0, -1, 0);
        assertEquals(new TravelSurvey.Batch(33, true), survey.sample(ray, 0, 100, 128, () -> true));
        assertEquals(1, survey.calls);
    }

    @Test void signedTraversalResumesWithoutSkippingABoundary() {
        var survey = new Survey();
        var ray = new SightRay(-40, 5, 0, 1, 0, 0);
        var cursor = ray.cursor(new SightRay.Interval(0, 100));
        var first = survey.sample(ray, 0, 100, 20, () -> true);
        assertEquals(new TravelSurvey.Batch(20, false), first);
        for (int i = 0; i < first.clear(); i++) cursor.advance();
        assertEquals(-20, cursor.x());
        assertEquals(new TravelSurvey.Batch(0, true), survey.sample(ray, cursor.distance(), 100, 20, () -> true));
    }

    @Test void aGapAnExpiredProviderAndACancelledRequestCannotCertifyAir() {
        var survey = new Survey();
        var ray = new SightRay(-40, 5, 0, 1, 0, 0);
        survey.missing = -23;
        assertThrows(IllegalStateException.class, () -> survey.sample(ray, 0, 100, 50, () -> true));
        assertThrows(CancellationException.class, () -> survey.sample(ray, 0, 100, 50, () -> false));
        assertThrows(CancellationException.class, () -> survey.sample(ray, 21, 100, 1, () -> true));
    }
}
