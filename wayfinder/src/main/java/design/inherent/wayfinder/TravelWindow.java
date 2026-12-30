package design.inherent.wayfinder;

/** Server ticks and squared eye displacement from the original aim. Neither clock restarts on movement. */
final class TravelWindow {
    enum Incomplete {
        DEPARTURE, SURVEY_TIMEOUT, RESPONSE_TIMEOUT, DESTINATION_TIMEOUT,
        CLIENT_COVERAGE, SURVEY_FAILED, FRAME_LIMIT, FOOTPRINT, REGION_EXHAUSTED, MISSING_PAGE
    }

    private static final int MOVING_TICKS = 40;
    private static final double STEP = 2.0;
    private final boolean nativeAim;
    private final int timeout;
    private double furthestSquared;
    private long destinationStart = -1;

    TravelWindow(boolean nativeAim, TravelPolicy settings) {
        this.nativeAim = nativeAim;
        timeout = settings.requestTimeoutTicks();
    }

    void observe(double squared) {
        furthestSquared = Double.isFinite(squared) && squared >= 0
                ? Math.max(furthestSquared, squared) : Double.POSITIVE_INFINITY;
    }

    // Admission consumes the remaining survey allowance. Only the first native
    // proposal can start a wait. Completing the load cannot reset it for another phase.
    void destination(long age) {
        if (nativeAim && destinationStart < 0 && age >= 0 && age <= timeout) destinationStart = age;
    }

    boolean moved() { return furthestSquared > .25; }

    Incomplete expired(long age, long idle, boolean sampling, boolean destination) {
        if (moved()) {
            if (!nativeAim || furthestSquared > STEP * STEP) {
                if (age > MOVING_TICKS) return Incomplete.DEPARTURE;
            } else if (destinationStart < 0) {
                if (age > timeout) return Incomplete.DEPARTURE;
            } else if (age > destinationStart + timeout) return Incomplete.DESTINATION_TIMEOUT;
        }
        if (sampling && nativeAim) return age > timeout ? Incomplete.SURVEY_TIMEOUT : null;
        if (destination && idle > timeout) return Incomplete.DESTINATION_TIMEOUT;
        if (!destination && idle > 100) return Incomplete.RESPONSE_TIMEOUT;
        return null;
    }
}
