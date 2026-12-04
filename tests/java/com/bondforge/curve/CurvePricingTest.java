package com.bondforge.curve;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static com.bondforge.testsupport.Pricing.ENGINE;
import static com.bondforge.testsupport.Pricing.schedule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.PricingMethod;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.numeric.BracketedNewtonSolver;
import com.bondforge.schedule.ScheduleGenerator;
import com.bondforge.testsupport.Pricing;
import com.bondforge.testsupport.RandomBonds;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class CurvePricingTest {

    private static final LocalDate SETTLEMENT = LocalDate.of(2026, 12, 7);
    private static final YieldCurve FLAT = flat(0.07, LocalDate.of(2026, 12, 4));
    private static final ZSpreadSolver Z_SPREAD = new ZSpreadSolver(new BracketedNewtonSolver());

    private static YieldCurve flat(double rate, LocalDate date) {
        return new YieldCurve("FLAT", date, List.of(new CurvePoint(1, rate), new CurvePoint(30, rate)));
    }

    @Test
    @DisplayName("Flat curve sanity: the price is the sum of CF x exp(-r x days/365) over remaining payments")
    void flatCurveByHand() {
        Schedule schedule = schedule(aBond().build());

        double expected = 0;
        for (CashFlow flow : schedule.remainingCashFlows(SETTLEMENT)) {
            double t = ChronoUnit.DAYS.between(SETTLEMENT, flow.paymentDate()) / 365.0;
            expected += flow.total().doubleValue() * StrictMath.exp(-0.07 * t);
        }

        assertThat(CurvePricer.of(schedule, SETTLEMENT, FLAT).dirtyPrice(0)).isCloseTo(expected, within(1e-12));
    }

    @Test
    @DisplayName("Zero coupon off a flat curve is 100 x exp(-r x t), and a spread adds to the rate")
    void zeroCouponFlatCurve() {
        Schedule zero = schedule(aBond().couponRate("0").build());
        double t = ChronoUnit.DAYS.between(SETTLEMENT, LocalDate.of(2031, 1, 15)) / 365.0;
        CurvePricer pricer = CurvePricer.of(zero, SETTLEMENT, FLAT);

        assertThat(pricer.dirtyPrice(0)).isCloseTo(100 * StrictMath.exp(-0.07 * t), within(1e-12));
        assertThat(pricer.dirtyPrice(0.01)).isCloseTo(100 * StrictMath.exp(-0.08 * t), within(1e-12));
    }

    @Test
    @DisplayName("Curve pricing uses adjusted payment dates: a later payment date gives a lower price")
    void usesAdjustedPaymentDates() {
        // 15 Feb 2031 is a Saturday. With a holiday on Monday 17 Feb, FOLLOWING pays on Tuesday 18 Feb.
        BondTerms bond = aBond().issueDate(LocalDate.of(2026, 2, 15)).maturityDate(LocalDate.of(2031, 2, 15)).build();
        HolidayCalendar calendar = new HolidayListCalendar("T", java.util.Set.of(LocalDate.of(2031, 2, 17)));
        Schedule adjusted = ScheduleGenerator.generate(bond, calendar);
        Schedule unadjusted = schedule(aBond().issueDate(LocalDate.of(2026, 2, 15)).maturityDate(LocalDate.of(2031, 2, 15))
                .businessDayConvention(BusinessDayConvention.UNADJUSTED).build());

        double later = CurvePricer.of(adjusted, SETTLEMENT, FLAT).dirtyPrice(0);
        double onTime = CurvePricer.of(unadjusted, SETTLEMENT, FLAT).dirtyPrice(0);

        assertThat(adjusted.cashFlows().get(9).paymentDate()).isEqualTo("2031-02-18");
        assertThat(later).isLessThan(onTime);
    }

    @Test
    @DisplayName("Spread derivative matches a finite difference")
    void slope() {
        CurvePricer pricer = CurvePricer.of(schedule(aBond().build()), SETTLEMENT, FLAT);
        double h = 1e-6;

        double numeric = (pricer.dirtyPrice(0.01 + h) - pricer.dirtyPrice(0.01 - h)) / (2 * h);

        assertThat(pricer.dirtyPriceAndSlope(0.01).slope()).isCloseTo(numeric, within(1e-5));
    }

    @Test
    @DisplayName("Invariant 12: price with spread s, solve for the spread, get s back within 1e-8 (1,000 random bonds)")
    void zSpreadRoundTrip() {
        RandomBonds bonds = new RandomBonds(20261206L);
        HolidayCalendar calendar = new HolidayListCalendar(RandomBonds.CALENDAR_ID, bonds.randomHolidays());
        Random random = new Random(7);
        for (int i = 0; i < 1_000; i++) {
            BondTerms terms = bonds.next(i).terms();
            LocalDate settlement = Pricing.randomSettlement(terms, random);
            YieldCurve curve = flat(0.03 + 0.05 * random.nextDouble(), settlement);
            CurvePricer pricer = CurvePricer.of(ScheduleGenerator.generate(terms, calendar), settlement, curve);
            double spread = -0.02 + 0.07 * random.nextDouble();

            double solved = Z_SPREAD.solve(pricer, pricer.dirtyPrice(spread)).root();

            assertThat(solved).as("%s at %s", terms, settlement).isCloseTo(spread, within(1e-8));
        }
    }

    @Test
    @DisplayName("A price no spread in [-500, 10000] bps can give is rejected")
    void zSpreadOutOfRange() {
        CurvePricer pricer = CurvePricer.of(schedule(aBond().build()), SETTLEMENT, FLAT);

        assertThatThrownBy(() -> Z_SPREAD.solve(pricer, 500))
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining("z-spread outside")
                .extracting(e -> ((BondForgeException) e).code()).isEqualTo(ErrorCode.YIELD_OUT_OF_RANGE);
        assertThatThrownBy(() -> pricer.dirtyPrice(Double.NaN)).isInstanceOf(BondForgeException.class);
    }

    @Test
    @DisplayName("Engine: price from curve reports the curve used, the spread and the implied yield")
    void engineFromCurve() {
        Schedule schedule = schedule(aBond().build());

        PricingResult result = ENGINE.priceFromCurve(schedule, SETTLEMENT, FLAT, 0.0125);

        assertThat(result.method()).isEqualTo(PricingMethod.FROM_CURVE);
        assertThat(result.curve().curveName()).isEqualTo("FLAT");
        assertThat(result.curve().curveDate()).isEqualTo("2026-12-04");
        assertThat(result.curve().zSpreadBps()).isEqualByComparingTo("125.0000");
        assertThat(result.dirtyPrice()).isEqualByComparingTo(result.cleanPrice().add(result.accruedInterest()));
        assertThat(result.dirtyPrice().doubleValue()).isLessThan(result.curve().curveDirtyPrice().doubleValue());
        PricingResult back = ENGINE.priceFromYield(schedule, SETTLEMENT, result.yield().doubleValue());
        assertThat(back.dirtyPrice().doubleValue()).isCloseTo(result.dirtyPrice().doubleValue(), within(1e-5));
    }

    @Test
    @DisplayName("Engine: a market price with a curve gives the z-spread that reproduces it")
    void engineZSpread() {
        Schedule schedule = schedule(aBond().build());
        PricingResult fromCurve = ENGINE.priceFromCurve(schedule, SETTLEMENT, FLAT, 0.02);

        PricingResult fromPrice = ENGINE.priceFromCleanPrice(schedule, SETTLEMENT, fromCurve.cleanPrice(), FLAT);
        PricingResult fromYield = ENGINE.priceFromYield(schedule, SETTLEMENT, fromCurve.yield().doubleValue(), FLAT);

        assertThat(fromPrice.curve().zSpreadBps().doubleValue()).isCloseTo(200, within(0.01));
        assertThat(fromYield.curve().zSpreadBps().doubleValue()).isCloseTo(200, within(0.01));
        assertThat(ENGINE.priceFromYield(schedule, SETTLEMENT, 0.07).curve()).isNull();
    }

    @Test
    @DisplayName("Engine: a stale curve is refused for every pricing method")
    void engineRejectsStaleCurve() {
        Schedule schedule = schedule(aBond().build());
        YieldCurve old = flat(0.07, LocalDate.of(2026, 11, 1));

        for (Runnable call : List.<Runnable>of(
                () -> ENGINE.priceFromCurve(schedule, SETTLEMENT, old, 0),
                () -> ENGINE.priceFromYield(schedule, SETTLEMENT, 0.07, old),
                () -> ENGINE.priceFromCleanPrice(schedule, SETTLEMENT, BigDecimal.valueOf(99), old))) {
            assertThatThrownBy(call::run).extracting(e -> ((BondForgeException) e).code()).isEqualTo(ErrorCode.STALE_CURVE);
        }
    }
}
