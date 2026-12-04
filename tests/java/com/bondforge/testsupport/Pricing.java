package com.bondforge.testsupport;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.WeekendCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.Schedule;
import com.bondforge.pricing.AccruedInterestCalculator;
import com.bondforge.pricing.PricingConfig;
import com.bondforge.pricing.PricingEngine;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.schedule.TimedCashFlows;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Random;

/** Shortcuts used by pricing tests. */
public final class Pricing {

    public static final PricingEngine ENGINE = new PricingEngine(PricingConfig.withDefaults("test"));
    public static final HolidayCalendar WEEKENDS = new WeekendCalendar();

    private Pricing() {
    }

    public static Schedule schedule(BondTerms terms) {
        return ScheduleGenerator.generate(terms, WEEKENDS);
    }

    /** Dirty price per 100 at full precision. */
    public static double dirty(Schedule schedule, LocalDate settlement, double yield) {
        return TimedCashFlows.of(schedule, settlement).dirtyPrice(yield);
    }

    /** Clean price per 100 at full precision. */
    public static double clean(Schedule schedule, LocalDate settlement, double yield) {
        return dirty(schedule, settlement, yield) - accrued(schedule, settlement).doubleValue();
    }

    public static BigDecimal accrued(Schedule schedule, LocalDate settlement) {
        return AccruedInterestCalculator.accruedPer100(schedule, settlement);
    }

    /** A random settlement date from issue up to the day before maturity. */
    public static LocalDate randomSettlement(BondTerms terms, Random random) {
        long lifeDays = ChronoUnit.DAYS.between(terms.issueDate(), terms.maturityDate());
        return terms.issueDate().plusDays((long) (random.nextDouble() * lifeDays));
    }

    /** A random yield between -1% and 20%. */
    public static double randomYield(Random random) {
        return -0.01 + 0.21 * random.nextDouble();
    }
}
