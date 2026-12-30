package design.inherent.wayfinder;

import static design.inherent.wayfinder.TravelWindow.Incomplete.*;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class TravelWindowTest {
    @Test void aStepKeepsOnlyAServerBoundAimUntilItsOriginalDeadline() {
        for (double step : new double[]{.75, 2}) {
            var local = new TravelWindow(true, TravelPolicy.DEFAULT);
            local.observe(step * step);
            assertTrue(local.moved());
            assertNull(local.expired(41, 0, true, false));
            assertNull(local.expired(200, 0, false, true));
            assertEquals(DEPARTURE, local.expired(201, 1, false, true));
            var remote = new TravelWindow(false, TravelPolicy.DEFAULT);
            remote.observe(step * step);
            assertNull(remote.expired(40, 1, false, false));
            assertEquals(DEPARTURE, remote.expired(41, 1, false, false));
        }
    }

    @Test void aServerDestinationGetsExactlyOneWaitEvenAfterAStep() {
        var step = new TravelWindow(true, TravelPolicy.DEFAULT);
        step.observe(1);
        step.destination(147);
        step.destination(182);
        assertNull(step.expired(201, 54, false, true));
        step.observe(0);
        assertNull(step.expired(347, 200, false, true));
        assertEquals(DESTINATION_TIMEOUT, step.expired(348, 1, false, true));
        assertEquals(DESTINATION_TIMEOUT, step.expired(348, 0, false, false));
        step.observe(4.01);
        assertEquals(DEPARTURE, step.expired(349, 1, false, true));
    }

    @Test void serverSamplesAreNotWaitingForAClientPacket() {
        var nativeJob = new TravelWindow(true, TravelPolicy.DEFAULT);
        assertNull(nativeJob.expired(125, 124, true, false));
        assertNull(nativeJob.expired(200, 199, true, false));
        assertEquals(SURVEY_TIMEOUT, nativeJob.expired(201, 200, true, false));
        assertEquals(RESPONSE_TIMEOUT, nativeJob.expired(125, 124, false, false));
        var client = new TravelWindow(false, TravelPolicy.DEFAULT);
        assertEquals(RESPONSE_TIMEOUT, client.expired(102, 101, true, false));
    }

    @Test void noDeadlineCanBeBorrowedFromALateOrForeignProposal() {
        var late = new TravelWindow(true, TravelPolicy.DEFAULT);
        late.observe(1);
        late.destination(201);
        assertEquals(DEPARTURE, late.expired(201, 0, false, true));
        var client = new TravelWindow(false, TravelPolicy.DEFAULT);
        client.destination(30);
        client.observe(1);
        assertEquals(DEPARTURE, client.expired(41, 11, false, true));
    }

    @Test void aReturnCannotEraseADepartureOrBadSample() {
        for (double squared : new double[]{Math.nextUp(4.0), -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            var window = new TravelWindow(true, TravelPolicy.DEFAULT);
            window.observe(squared);
            window.observe(0);
            assertEquals(DEPARTURE, window.expired(41, 0, false, false));
        }
    }

    @Test void surveyAndDestinationClocksHaveSeparateOrigins() {
        var window = new TravelWindow(true, TravelPolicy.DEFAULT);
        window.observe(.25);
        assertFalse(window.moved());
        assertEquals(SURVEY_TIMEOUT, window.expired(201, 0, true, false));
        assertEquals(RESPONSE_TIMEOUT, window.expired(120, 101, false, false));
        assertNull(window.expired(275, 200, false, true));
        assertEquals(DESTINATION_TIMEOUT, window.expired(276, 201, false, true));
        var shortWait = new TravelWindow(true, new TravelPolicy(0, 16, 256, 4, 30, java.util.List.of()));
        shortWait.observe(1);
        assertEquals(DEPARTURE, shortWait.expired(31, 1, false, true));
    }
}
