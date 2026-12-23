package design.inherent.skyweaveprison;

import java.util.function.BooleanSupplier;

/** Capture only native callback failures. Crossing-scope integrity remains outside this boundary. */
final class PrisonNativeMove {
    record Result(boolean accepted,RuntimeException failure) {}
    static Result run(BooleanSupplier move) {
        try { return new Result(move.getAsBoolean(),null); }
        catch(RuntimeException failure) { return new Result(false,failure); }
    }
}
