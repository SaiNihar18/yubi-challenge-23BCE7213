package com.bondforge.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.pricing.AccruedInterestCalculator;
import com.bondforge.pricing.YieldSolver;
import com.bondforge.schedule.TimedCashFlows;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Plan invariants 2 to 8 for one bond at one settlement date and yield, each where it applies.
 * Used by the stress test on 10,000 random bonds.
 */
public final class BondInvariants {

    private static final YieldSolver SOLVER = new YieldSolver(-0.5, 2.0, new BracketedNewtonSolver());

    private BondInvariants() {
    }

    public static void assertAll(Schedule schedule, HolidayCalendar calendar, LocalDate settlement, double y) {
        String label = schedule.terms() + " at " + settlement + ", y=" + y;
        ScheduleInvariants.assertValid(schedule, calendar);                       // 8
        TimedCashFlows flows = TimedCashFlows.of(schedule, settlement);
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        double price = flows.dirtyPrice(y);
        if (flows.dependsOnYield()) {
            assertThat(flows.dirtyPrice(y + 0.0001)).as("3 monotonic: %s", label).isLessThan(price);
            assertThat(flows.dirtyPrice(y + 0.01) + flows.dirtyPrice(y - 0.01) - 2 * price)
                    .as("4 convex: %s", label).isPositive();
            double solved = SOLVER.solve(flows, new BigDecimal(price).subtract(accrued), accrued,
                    YieldSolver.startingYield(schedule.terms())).root();
            assertThat(solved).as("5 round trip: %s", label).isCloseTo(y, within(1e-10));
        } else {
            // No time left (30/360, 30th to 31st): invariants 3 to 5 do not apply, and solving must refuse.
            assertThat(flows.dirtyPrice(y + 0.01)).as("flat price: %s", label).isEqualTo(price);
            assertThatThrownBy(() -> SOLVER.solve(flows, new BigDecimal(price).subtract(accrued), accrued, 0.05))
                    .as("solve refuses: %s", label).isInstanceOf(BondForgeException.class)
                    .hasMessageContaining("does not depend on the yield");
        }

        PricingResult result = Pricing.ENGINE.priceFromYield(schedule, settlement, y);
        assertThat(result.dirtyPrice()).as("6 consistency: %s", label)
                .isEqualByComparingTo(result.cleanPrice().add(result.accruedInterest()));

        CashFlow current = schedule.currentPeriod(settlement);
        assertThat(accrued.signum()).as("7 accrued not negative: %s", label).isGreaterThanOrEqualTo(0);
        assertThat(accrued).as("7 accrued at most one coupon: %s", label).isLessThanOrEqualTo(current.coupon());
        assertParWhereItApplies(schedule, settlement, label);
    }

    /**
     * Invariant 2 applies on a coupon date after the first period of an ACT/ACT ICMA bond with a
     * coupon: every remaining coupon is then exactly rate / f, so coupon = yield gives clean 100.
     * (30/360 is left out because of February month ends, DECISIONS D7.)
     */
    private static void assertParWhereItApplies(Schedule schedule, LocalDate settlement, String label) {
        CashFlow current = schedule.currentPeriod(settlement);
        boolean onCouponDate = settlement.equals(current.accrualStart()) && !current.stub()
                && current != schedule.cashFlows().get(0);
        if (schedule.terms().dayCount() != DayCountConvention.ACT_ACT_ICMA || !onCouponDate
                || schedule.terms().isZeroCoupon()) {
            return;
        }
        double rate = schedule.terms().couponRate().doubleValue();
        assertThat(TimedCashFlows.of(schedule, settlement).dirtyPrice(rate)).as("2 par: %s", label)
                .isCloseTo(100, within(1e-9));
    }
}
