package design.inherent.skyweavecompat.fishing;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Display precision never changes saved values or record comparisons. Units are supplied by translated labels. */
public final class FishMeasurementFormat {
    private FishMeasurementFormat() {}
    public static String number(double value) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Measurement must be finite and nonnegative");
        if (value > 0 && value < .01)
            return BigDecimal.valueOf(value).round(new MathContext(3)).toPlainString();
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
