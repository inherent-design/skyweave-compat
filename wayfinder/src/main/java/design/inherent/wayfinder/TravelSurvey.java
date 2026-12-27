package design.inherent.wayfinder;

import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

/** A complete natural column, scoped to one running generator. Never a landing authorization. */
public interface TravelSurvey {
    boolean active();
    IntPredicate column(int x, int y, int z);

    record Batch(int clear, boolean hit) {}

    /** Worker owns the copy. The server replays these cells against live chunks before consuming a hit. */
    default Batch sample(SightRay ray, double start, double end, int budget, BooleanSupplier running) {
        if (budget < 1 || budget > 2048) throw new IllegalArgumentException("Invalid travel budget");
        var cursor = ray.cursor(new SightRay.Interval(start, end));
        IntPredicate column = null;
        int x = 0, z = 0, clear = 0;
        boolean hit = false;
        while (!cursor.complete() && clear < budget) {
            if (!running.getAsBoolean() || !active()) throw new CancellationException();
            if (column == null || x != cursor.x() || z != cursor.z()) {
                x = cursor.x();
                z = cursor.z();
                column = column(x, cursor.y(), z);
            }
            if (column.test(cursor.y())) {
                hit = true;
                break;
            }
            cursor.advance();
            clear++;
        }
        if (!active() || !running.getAsBoolean()) throw new CancellationException();
        return new Batch(clear, hit);
    }
}
