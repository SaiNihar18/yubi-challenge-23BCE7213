package com.bondforge.testsupport;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Seeded generator of random but valid bonds, for out-of-sample tests.
 *
 * <p>The same seed always gives the same bonds, so a failure can be reproduced. Each bond comes
 * with the number of periods its schedule must have, worked out from how the bond was built (not
 * from the schedule generator).
 *
 * <p>Covers every frequency, day count and business day convention, month ends with and without
 * the EOM rule, short and long first stubs, and maturities from 2001 to 2060.
 */
public final class RandomBonds {

    /** Calendar id used by every generated bond. */
    public static final String CALENDAR_ID = "RANDOM";

    /** A generated bond and the number of periods its schedule must have. */
    public record GeneratedBond(BondTerms terms, int expectedPeriods) {
    }

    private final Random random;

    public RandomBonds(long seed) {
        this.random = new Random(seed);
    }

    public GeneratedBond next(int index) {
        Frequency frequency = pick(Frequency.values());
        boolean endOfMonth = random.nextBoolean();
        LocalDate maturity = randomMaturity();
        int fullPeriods = random.nextInt(30 * frequency.periodsPerYear() + 1);
        LocalDate cycleDate = frequency.periodsBefore(maturity, fullPeriods, endOfMonth);
        LocalDate previousCycleDate = frequency.periodsBefore(maturity, fullPeriods + 1, endOfMonth);
        int periodDays = (int) ChronoUnit.DAYS.between(previousCycleDate, cycleDate);

        LocalDate issue;
        LocalDate firstCoupon = null;
        int expectedPeriods;
        if (random.nextInt(3) == 0) {
            // Explicit first coupon on the cycle date: short or long first period.
            firstCoupon = cycleDate;
            issue = cycleDate.minusDays(1 + random.nextInt(2 * periodDays));
            expectedPeriods = fullPeriods + 1;
        } else {
            // No first coupon date: issue on a cycle date (regular) or inside the period before it (short stub).
            int daysBefore = random.nextInt(periodDays);
            if (fullPeriods == 0 && daysBefore == 0) {
                daysBefore = 1;
            }
            issue = cycleDate.minusDays(daysBefore);
            expectedPeriods = daysBefore == 0 ? fullPeriods : fullPeriods + 1;
        }
        BondTerms terms = new BondTerms("R" + index, null, randomFace(), randomCoupon(), frequency,
                pick(DayCountConvention.values()), issue, maturity, firstCoupon,
                pick(BusinessDayConvention.values()), CALENDAR_ID, endOfMonth, random.nextInt(6));
        return new GeneratedBond(terms, expectedPeriods);
    }

    /** About 30 random weekday holidays a year between 1960 and 2062. */
    public Set<LocalDate> randomHolidays() {
        Set<LocalDate> holidays = new HashSet<>();
        LocalDate start = LocalDate.of(1960, 1, 1);
        int days = (int) ChronoUnit.DAYS.between(start, LocalDate.of(2062, 1, 1));
        for (int i = 0; i < 30 * 102; i++) {
            holidays.add(start.plusDays(random.nextInt(days)));
        }
        return holidays;
    }

    private LocalDate randomMaturity() {
        LocalDate firstOfMonth = LocalDate.of(2001 + random.nextInt(60), 1 + random.nextInt(12), 1);
        if (random.nextInt(3) == 0) {
            return firstOfMonth.withDayOfMonth(firstOfMonth.lengthOfMonth());
        }
        return firstOfMonth.withDayOfMonth(1 + random.nextInt(firstOfMonth.lengthOfMonth()));
    }

    private BigDecimal randomCoupon() {
        if (random.nextInt(10) == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(1 + random.nextInt(1500), 4);
    }

    private BigDecimal randomFace() {
        return pick(new BigDecimal[] {
            new BigDecimal("100"), new BigDecimal("1000"), new BigDecimal("100000"), new BigDecimal("1000000")});
    }

    private <T> T pick(T[] values) {
        return values[random.nextInt(values.length)];
    }
}
