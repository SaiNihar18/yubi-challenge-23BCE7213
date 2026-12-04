package com.bondforge.pricing;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static com.bondforge.testsupport.Pricing.ENGINE;
import static com.bondforge.testsupport.Pricing.schedule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.PricingMethod;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.numeric.Rounding;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Plan worked examples 1 to 4, each checked to 6 decimals. */
@Tag("unit")
class WorkedExamplesTest {

    @Test
    @DisplayName("Example 1: 8% annual 3-year bond at 10% is 95.026296, Macaulay 2.777356, modified 2.524869")
    void discountBond() {
        Schedule schedule = schedule(aBond().couponRate("0.08").frequency(Frequency.ANNUAL)
                .issueDate(d(2026, 1, 15)).maturityDate(d(2029, 1, 15)).build());

        PricingResult result = ENGINE.priceFromYield(schedule, d(2026, 1, 15), 0.10);

        // 8/1.1 + 8/1.21 + 108/1.331
        assertThat(result.dirtyPrice()).isEqualByComparingTo("95.026296");
        assertThat(result.cleanPrice()).isEqualByComparingTo("95.026296");
        assertThat(result.accruedInterest()).isEqualByComparingTo("0");
        assertThat(result.macaulayDuration()).isEqualByComparingTo("2.777356");
        assertThat(result.modifiedDuration()).isEqualByComparingTo("2.524869");
        assertThat(result.yield()).isEqualByComparingTo("0.10");
        assertThat(result.method()).isEqualTo(PricingMethod.FROM_YIELD);
        assertThat(result.solverIterations()).isZero();
        assertThat(result.engineVersion()).isEqualTo("test");
    }

    @Test
    @DisplayName("Example 1 reversed: price 95.026296 solves back to a 10% yield")
    void discountBondYield() {
        Schedule schedule = schedule(aBond().couponRate("0.08").frequency(Frequency.ANNUAL)
                .issueDate(d(2026, 1, 15)).maturityDate(d(2029, 1, 15)).build());

        PricingResult result = ENGINE.priceFromCleanPrice(schedule, d(2026, 1, 15), new BigDecimal("95.026296"));

        assertThat(result.yield().doubleValue()).isCloseTo(0.10, within(1e-8));
        assertThat(result.method()).isEqualTo(PricingMethod.FROM_PRICE);
        assertThat(result.solverIterations()).isPositive();
        assertThat(result.dirtyPrice()).isEqualByComparingTo("95.026296");
    }

    @Test
    @DisplayName("Example 2: 10% semi-annual bond at a 10% yield on a coupon date is priced at par")
    void parBond() {
        Schedule schedule = schedule(aBond().couponRate("0.10").build());

        PricingResult result = ENGINE.priceFromYield(schedule, d(2026, 7, 15), 0.10);

        assertThat(result.cleanPrice()).isEqualByComparingTo("100.000000");
        assertThat(result.accruedInterest()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Example 3: accrued interest is 0.916667 under 30/360 and 0.887671 under ACT/365F")
    void accruedInterest() {
        LocalDate settlement = d(2026, 3, 10);
        Schedule thirty = schedule(aBond().build());
        Schedule actual = schedule(aBond().dayCount(DayCountConvention.ACT_365_FIXED).build());

        assertThat(Rounding.price(AccruedInterestCalculator.accruedPer100(thirty, settlement)))
                .isEqualByComparingTo("0.916667");
        assertThat(Rounding.price(AccruedInterestCalculator.accruedPer100(actual, settlement)))
                .isEqualByComparingTo("0.887671");
        assertThat(ENGINE.priceFromYield(thirty, settlement, 0.06).accruedInterest()).isEqualByComparingTo("0.916667");
    }

    @Test
    @DisplayName("Example 3 for a real face value: 1,000,000 face accrues 9,166.666667, not 0.916667 x 10,000")
    void accruedForFace() {
        Schedule schedule = schedule(aBond().faceValue("1000000").build());
        LocalDate settlement = d(2026, 3, 10);

        PricingResult result = ENGINE.priceFromYield(schedule, settlement, 0.06);

        // 1,000,000 x 0.06 x 55 / 360
        assertThat(result.accruedAmount()).isEqualByComparingTo("9166.666667");
        assertThat(result.settlementAmount().doubleValue())
                .isCloseTo(com.bondforge.testsupport.Pricing.dirty(schedule, settlement, 0.06) * 10_000, within(1e-6));
    }

    @Test
    @DisplayName("Example 4: zero coupon 4 semi-annual periods before maturity at 8% is 100 / 1.04^4 = 85.480419")
    void zeroCoupon() {
        Schedule schedule = schedule(aBond().couponRate("0").build());

        PricingResult result = ENGINE.priceFromYield(schedule, d(2029, 1, 15), 0.08);

        assertThat(result.dirtyPrice()).isEqualByComparingTo("85.480419");
        assertThat(result.cleanPrice()).isEqualByComparingTo("85.480419");
        assertThat(result.macaulayDuration()).isEqualByComparingTo("2.000000");
    }

    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }
}
