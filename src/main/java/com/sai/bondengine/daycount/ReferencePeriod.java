package com.sai.bondengine.daycount;

import com.sai.bondengine.domain.Frequency;
import java.time.LocalDate;
import java.util.Objects;

/**
 * The regular coupon period that a date range belongs to. Only ACT/ACT ICMA uses it.
 *
 * <p>For a regular period it is the coupon period itself. For an irregular first period (a stub)
 * it is the notional regular period that ends on the stub's end date.
 *
 * <p>{@code endOfMonth} is the bond's end-of-month flag. ACT/ACT ICMA needs it to count further
 * notional periods back from {@code refEnd} for a long stub.
 *
 * <p>The period must be shorter than two coupon periods. This keeps the long stub calculation in
 * ACT/ACT ICMA well defined.
 *
 * @param refStart   start of the reference period
 * @param refEnd     end of the reference period, after {@code refStart}
 * @param frequency  coupon frequency of the bond
 * @param endOfMonth the bond's end-of-month flag
 */
public record ReferencePeriod(LocalDate refStart, LocalDate refEnd, Frequency frequency, boolean endOfMonth) {

    public ReferencePeriod {
        Objects.requireNonNull(refStart, "refStart");
        Objects.requireNonNull(refEnd, "refEnd");
        Objects.requireNonNull(frequency, "frequency");
        if (!refEnd.isAfter(refStart)) {
            throw new IllegalArgumentException("refEnd " + refEnd + " must be after refStart " + refStart);
        }
        if (!refStart.isAfter(frequency.periodsBefore(refEnd, 2, endOfMonth))) {
            throw new IllegalArgumentException("Reference period " + refStart + " to " + refEnd
                    + " must be shorter than two " + frequency + " periods");
        }
    }
}
