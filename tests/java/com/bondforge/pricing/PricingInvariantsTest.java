package com.bondforge.pricing;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static com.bondforge.testsupport.Pricing.ENGINE;
import static com.bondforge.testsupport.Pricing.accrued;
import static com.bondforge.testsupport.Pricing.dirty;
import static com.bondforge.testsupport.Pricing.schedule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.risk.RiskCalculator;
import com.bondforge.risk.RiskMeasures;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.schedule.TimedCashFlows;
import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.testsupport.Pricing;
import com.bondforge.testsupport.RandomBonds;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Random;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Plan invariants 2 to 7, 9, 10 and 11, on hand-made bonds and on 1,000 seeded random bonds. */
@Tag("invariant")
class PricingInvariantsTest {

    private static final long SEED = 20261206L;
    private static final int RANDOM_BONDS = 1_000;
    private static final YieldSolver SOLVER = new YieldSolver(-0.5, 2.0, new BracketedNewtonSolver());

    @ParameterizedTest
    @EnumSource(Frequency.class)
    @DisplayName("Invariant 2: coupon = yield on a coupon date gives clean 100 for 30/360, 30E/360 and ACT/ACT ICMA")
    void parOnCouponDate(Frequency frequency) {
        for (DayCountConvention dayCount : new DayCountConvention[] {DayCountConvention.THIRTY_360_BOND_BASIS,
                DayCountConvention.THIRTY_E_360, DayCountConvention.ACT_ACT_ICMA}) {
            for (String rate : new String[] {"0.03", "0.0725", "0.12"}) {
                Schedule schedule = schedule(aBond().frequency(frequency).dayCount(dayCount).couponRate(rate)
                        .maturityDate(LocalDate.of(2036, 1, 15)).build());
                LocalDate couponDate = LocalDate.of(2027, 1, 15);

                double clean = dirty(schedule, couponDate, Double.parseDouble(rate))
                        - accrued(schedule, couponDate).doubleValue();

                assertThat(clean).as("%s %s %s", frequency, dayCount, rate).isCloseTo(100, within(1e-9));
            }
        }
    }

    @Test
    @DisplayName("Invariants 3 and 4: price falls strictly as yield rises, and price is convex in yield")
    void monotonicAndConvex() {
        forRandomBonds((schedule, settlement) -> {
            TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
            double y = Pricing.randomYield(new Random(settlement.toEpochDay()));
            double h = 0.01;
            assertThat(flows.dirtyPrice(y + 0.0001)).as("monotonic %s", schedule.terms()).isLessThan(flows.dirtyPrice(y));
            double secondDifference = flows.dirtyPrice(y + h) + flows.dirtyPrice(y - h) - 2 * flows.dirtyPrice(y);
            assertThat(secondDifference).as("convex %s", schedule.terms()).isPositive();
        });
    }

    @Test
    @DisplayName("Invariant 5: yield to price to yield comes back within 1e-10")
    void yieldRoundTrip() {
        forRandomBonds((schedule, settlement) -> {
            double y = Pricing.randomYield(new Random(settlement.toEpochDay() * 31));
            TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
            BigDecimal accrued = accrued(schedule, settlement);
            BigDecimal clean = new BigDecimal(flows.dirtyPrice(y)).subtract(accrued);

            double solved = SOLVER.solve(flows, clean, accrued, YieldSolver.startingYield(schedule.terms())).root();

            assertThat(solved).as("round trip %s at %s", schedule.terms(), settlement).isCloseTo(y, within(1e-10));
        });
    }

    @Test
    @DisplayName("Invariant 6: dirty = clean + accrued exactly in every result, from yield and from price")
    void dirtyEqualsCleanPlusAccrued() {
        forRandomBonds((schedule, settlement) -> {
            PricingResult fromYield = ENGINE.priceFromYield(schedule, settlement, 0.07);
            PricingResult fromPrice = ENGINE.priceFromCleanPrice(schedule, settlement, fromYield.cleanPrice());

            for (PricingResult result : new PricingResult[] {fromYield, fromPrice}) {
                assertThat(result.dirtyPrice()).isEqualByComparingTo(result.cleanPrice().add(result.accruedInterest()));
                assertThat(result.dirtyPrice().scale()).isEqualTo(6);
            }
        });
    }

    @Test
    @DisplayName("Invariant 7: accrued is 0 on a coupon date and between 0 and the period's coupon inside it")
    void accruedBounds() {
        forRandomBonds((schedule, settlement) -> {
            CashFlow current = schedule.currentPeriod(settlement);
            BigDecimal accrued = accrued(schedule, settlement);

            assertThat(accrued.signum()).isGreaterThanOrEqualTo(0);
            assertThat(accrued).isLessThanOrEqualTo(current.coupon());
            if (settlement.equals(current.accrualStart())) {
                assertThat(accrued).isEqualByComparingTo("0");
            }
        });
        Schedule schedule = schedule(aBond().build());
        assertThat(accrued(schedule, LocalDate.of(2027, 7, 15))).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Invariant 9: as settlement nears maturity, the dirty price moves toward the final cash flow")
    void pullToPar() {
        Schedule schedule = schedule(aBond().build());
        LocalDate maturity = schedule.terms().maturityDate();
        double previousGap = Double.MAX_VALUE;
        for (int daysLeft : new int[] {150, 90, 30, 10, 1}) {
            double gap = StrictMath.abs(dirty(schedule, maturity.minusDays(daysLeft), 0.09) - 103);
            assertThat(gap).as("%d days left", daysLeft).isLessThan(previousGap);
            previousGap = gap;
        }
        // One day left: only 1/180 of a period of discounting at 9% remains.
        assertThat(dirty(schedule, maturity.minusDays(1), 0.09)).isCloseTo(103 / StrictMath.pow(1.045, 1.0 / 180), within(1e-9));
    }

    @Test
    @DisplayName("Invariant 10: zero coupon price matches 100 / (1 + y/f)^t, on and between coupon dates")
    void zeroCouponClosedForm() {
        Schedule schedule = schedule(aBond().couponRate("0").build());

        // On a coupon date: 4 periods left. Mid-period (30/360): 90 of 180 days to the next date, then 3 more periods.
        assertThat(dirty(schedule, LocalDate.of(2029, 1, 15), 0.08)).isCloseTo(100 / StrictMath.pow(1.04, 4), within(1e-12));
        assertThat(dirty(schedule, LocalDate.of(2029, 4, 15), 0.08)).isCloseTo(100 / StrictMath.pow(1.04, 3.5), within(1e-12));
        assertThat(dirty(schedule, LocalDate.of(2026, 1, 15), 0.05)).isCloseTo(100 / StrictMath.pow(1.025, 10), within(1e-12));
    }

    @Test
    @DisplayName("Invariant 11: analytic duration and convexity match finite differences")
    void durationAndConvexityMatchFiniteDifferences() {
        forRandomBonds((schedule, settlement) -> {
            TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
            double y = Pricing.randomYield(new Random(settlement.toEpochDay() * 7));
            RiskMeasures risk = RiskCalculator.calculate(flows, y);
            double price = flows.dirtyPrice(y);

            double h = 1e-6;
            double numericDuration = (flows.dirtyPrice(y - h) - flows.dirtyPrice(y + h)) / (2 * h * price);
            assertThat(relativeError(risk.modifiedDuration(), numericDuration)).as("duration %s", schedule.terms())
                    .isLessThan(1e-6);

            double k = 1e-4;
            double numericConvexity = (flows.dirtyPrice(y + k) + flows.dirtyPrice(y - k) - 2 * price) / (price * k * k);
            assertThat(relativeError(risk.convexity(), numericConvexity)).as("convexity %s", schedule.terms())
                    .isLessThan(1e-4);
            assertThat(risk.dirtyPrice()).isEqualTo(price);
        });
    }

    @Test
    @DisplayName("Pricing the same input twice gives identical results")
    void deterministic() {
        forRandomBonds((schedule, settlement) ->
                assertThat(ENGINE.priceFromYield(schedule, settlement, 0.065))
                        .isEqualTo(ENGINE.priceFromYield(schedule, settlement, 0.065)));
    }

    private static double relativeError(double actual, double expected) {
        return StrictMath.abs(actual - expected) / StrictMath.abs(expected);
    }

    /** Runs a check on 1,000 random bonds, each at a random settlement date. */
    private static void forRandomBonds(BiConsumer<Schedule, LocalDate> check) {
        RandomBonds bonds = new RandomBonds(SEED);
        HolidayCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, bonds.randomHolidays());
        Random random = new Random(SEED);
        for (int i = 0; i < RANDOM_BONDS; i++) {
            BondTerms terms = bonds.next(i).terms();
            check.accept(ScheduleGenerator.generate(terms, calendar), Pricing.randomSettlement(terms, random));
        }
    }
}
