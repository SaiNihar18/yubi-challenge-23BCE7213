package com.sai.bondengine.daycount;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Small helpers shared by the day counter classes in this package. */
final class DayCountSupport {

    private DayCountSupport() {
    }

    /** Rejects null dates and a start date after the end date. */
    static void requireOrdered(LocalDate start, LocalDate end) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("end " + end + " is before start " + start);
        }
    }

    /** Calendar days from start (included) to end (excluded). */
    static long actualDays(LocalDate start, LocalDate end) {
        return ChronoUnit.DAYS.between(start, end);
    }

    /** {@code numerator / denominator} with 34 significant digits. */
    static BigDecimal ratio(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), MathContext.DECIMAL128);
    }

    /** The 30/360 formula {@code 360(Y2-Y1) + 30(M2-M1) + (D2-D1)}, after the day rules are applied. */
    static long thirty360Days(LocalDate start, int d1, LocalDate end, int d2) {
        return 360L * (end.getYear() - start.getYear())
                + 30L * (end.getMonthValue() - start.getMonthValue())
                + (d2 - d1);
    }
}
