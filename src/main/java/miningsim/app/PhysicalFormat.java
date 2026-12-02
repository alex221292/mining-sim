package miningsim.app;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.function.LongSupplier;

/** Display rounding is never used for physical calculations. */
public final class PhysicalFormat {
    private PhysicalFormat() { }
    private static String value(long n, long unit, String suffix) {
        BigDecimal v = BigDecimal.valueOf(n).divide(BigDecimal.valueOf(unit), 3, RoundingMode.HALF_UP);
        if (n > 0 && v.signum() == 0) return "<0.001 " + suffix;
        return v.stripTrailingZeros().toPlainString() + " " + suffix;
    }
    public static String mass(long mg) {
        if (mg < 0) throw new IllegalArgumentException("Negative mass");
        return mg >= 1_000_000_000L ? value(mg, 1_000_000_000L, "t")
                : mg >= 1_000_000L ? value(mg, 1_000_000L, "kg") : value(mg, 1_000L, "g");
    }
    public static String volume(long mm3) {
        if (mm3 < 0) throw new IllegalArgumentException("Negative volume");
        return mm3 >= 1_000_000_000L ? value(mm3, 1_000_000_000L, "m³") : value(mm3, 1_000_000L, "L");
    }
    public static String massOrOverflow(LongSupplier value) {
        try { return mass(value.getAsLong()); } catch (ArithmeticException ex) { return "mass overflow"; }
    }
    public static String volumeOrOverflow(LongSupplier value) {
        try { return volume(value.getAsLong()); } catch (ArithmeticException ex) { return "volume overflow"; }
    }
}
