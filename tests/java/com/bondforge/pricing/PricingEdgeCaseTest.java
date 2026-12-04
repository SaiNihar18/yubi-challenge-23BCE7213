package com.bondforge.pricing;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static com.bondforge.testsupport.Pricing.ENGINE;
import static com.bondforge.testsupport.Pricing.schedule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.domain.Frequency;
import com.bondforge.domain.PricingResult;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Edge cases from plan L3 and the safety invariant: bad input gives a clear error code. */
@Tag("edge")
class PricingEdgeCaseTest {

    private static final Schedule FIVE_YEAR = schedule(aBond().build());
    private static final LocalDate SETTLEMENT = LocalDate.of(2026, 3, 10);

    @Test
    @DisplayName("Impossible clean price (above the price at the lowest allowed yield) gives YIELD_OUT_OF_RANGE")
    void impossiblePrice() {
        // At the lowest yield, -50%, this bond is worth about 1,900, so 1,000 is still possible.
        assertThat(ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, new BigDecimal("1000")).yield()).isNegative();
        assertError(() -> ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, new BigDecimal("100000")),
                ErrorCode.YIELD_OUT_OF_RANGE, "needs a yield outside [-0.5, 2.0]");
        assertError(() -> ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, new BigDecimal("0.001")),
                ErrorCode.YIELD_OUT_OF_RANGE, "prices in that range go from");
    }

    @Test
    @DisplayName("Zero, negative or missing clean price gives INVALID_PRICE")
    void invalidPrice() {
        assertError(() -> ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, BigDecimal.ZERO), ErrorCode.INVALID_PRICE, "greater than 0");
        assertError(() -> ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, new BigDecimal("-5")), ErrorCode.INVALID_PRICE, "greater than 0");
        assertError(() -> ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, null), ErrorCode.INVALID_PRICE, "required");
    }

    @Test
    @DisplayName("Yield at or below -f, NaN or infinity gives YIELD_OUT_OF_RANGE")
    void invalidYield() {
        assertError(() -> ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, -2.0), ErrorCode.YIELD_OUT_OF_RANGE, "greater than -2");
        assertError(() -> ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, -3.0), ErrorCode.YIELD_OUT_OF_RANGE, "greater than -2");
        assertError(() -> ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, Double.NaN), ErrorCode.YIELD_OUT_OF_RANGE, "finite");
        assertError(() -> ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, Double.POSITIVE_INFINITY),
                ErrorCode.YIELD_OUT_OF_RANGE, "finite");
    }

    @Test
    @DisplayName("Yield just above -f still prices; a price too large to represent is an error, not infinity")
    void yieldNearMinusF() {
        assertThat(ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, -1.99).dirtyPrice()).isPositive();

        Schedule century = schedule(aBond().frequency(Frequency.ANNUAL).maturityDate(LocalDate.of(2126, 1, 15)).build());
        assertError(() -> ENGINE.priceFromYield(century, SETTLEMENT, -0.999999), ErrorCode.YIELD_OUT_OF_RANGE,
                "too large or too small");
    }

    @Test
    @DisplayName("30/360 settlement on the 30th before a last payment on the 31st: no time left, so no yield can be solved")
    void noTimeLeftUnderThirty360() {
        // Day 31 counts as day 30, so from 30 Mar to 31 Mar is 0 days: the last cash flow is not discounted.
        Schedule schedule = schedule(aBond().issueDate(LocalDate.of(2026, 3, 31)).maturityDate(LocalDate.of(2031, 3, 31)).build());
        LocalDate settlement = LocalDate.of(2031, 3, 30);

        PricingResult atFive = ENGINE.priceFromYield(schedule, settlement, 0.05);
        PricingResult atNine = ENGINE.priceFromYield(schedule, settlement, 0.09);

        assertThat(atFive.dirtyPrice()).isEqualByComparingTo("103").isEqualByComparingTo(atNine.dirtyPrice());
        assertThat(atFive.modifiedDuration()).isEqualByComparingTo("0");
        assertError(() -> ENGINE.priceFromCleanPrice(schedule, settlement, atFive.cleanPrice()),
                ErrorCode.YIELD_OUT_OF_RANGE, "does not depend on the yield");
    }

    @Test
    @DisplayName("Deep discount: a 30-year zero coupon at price 20 solves to a yield")
    void deepDiscount() {
        Schedule zero = schedule(aBond().couponRate("0").maturityDate(LocalDate.of(2056, 1, 15)).build());

        PricingResult result = ENGINE.priceFromCleanPrice(zero, LocalDate.of(2026, 1, 15), new BigDecimal("20"));

        // 100 / (1 + y/2)^60 = 20, so y = 2 x (5^(1/60) - 1)
        assertThat(result.yield().doubleValue()).isCloseTo(2 * (StrictMath.pow(5, 1.0 / 60) - 1), within(1e-8));
    }

    @Test
    @DisplayName("Very high yield (150%) and negative yield (-0.3%) both price and solve back")
    void extremeYields() {
        for (double y : new double[] {1.5, -0.003}) {
            PricingResult fromYield = ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, y);
            PricingResult fromPrice = ENGINE.priceFromCleanPrice(FIVE_YEAR, SETTLEMENT, fromYield.cleanPrice());

            assertThat(fromPrice.yield().doubleValue()).as("yield %s", y).isCloseTo(y, within(1e-6));
        }
        assertThat(ENGINE.priceFromYield(FIVE_YEAR, SETTLEMENT, -0.003).cleanPrice()).isGreaterThan(new BigDecimal("100"));
    }

    @Test
    @DisplayName("Premium bond: 12% coupon at a 6% yield is priced above par")
    void premiumBond() {
        Schedule premium = schedule(aBond().couponRate("0.12").build());

        assertThat(ENGINE.priceFromYield(premium, SETTLEMENT, 0.06).cleanPrice()).isGreaterThan(new BigDecimal("120"));
    }

    @Test
    @DisplayName("Settlement on issue date, on a coupon date and one day before maturity all price")
    void settlementEdges() {
        assertThat(ENGINE.priceFromYield(FIVE_YEAR, LocalDate.of(2026, 1, 15), 0.06).cleanPrice())
                .isEqualByComparingTo("100.000000");
        assertThat(ENGINE.priceFromYield(FIVE_YEAR, LocalDate.of(2028, 7, 15), 0.06).accruedInterest())
                .isEqualByComparingTo("0");

        PricingResult lastDay = ENGINE.priceFromYield(FIVE_YEAR, LocalDate.of(2031, 1, 14), 0.06);
        // 103 / 1.03^(1/180) = 102.983..., one day of discounting left.
        assertThat(lastDay.dirtyPrice().doubleValue()).isCloseTo(103 / StrictMath.pow(1.03, 1.0 / 180), within(1e-6));
        assertThat(lastDay.accruedInterest()).isEqualByComparingTo("2.983333");
        PricingResult lastDayBack = ENGINE.priceFromCleanPrice(FIVE_YEAR, LocalDate.of(2031, 1, 14), lastDay.cleanPrice());
        assertThat(lastDayBack.yield().doubleValue()).isCloseTo(0.06, within(1e-3));
    }

    @Test
    @DisplayName("Settlement on or after maturity, or before issue, gives INVALID_SETTLEMENT")
    void invalidSettlement() {
        assertError(() -> ENGINE.priceFromYield(FIVE_YEAR, LocalDate.of(2031, 1, 15), 0.06),
                ErrorCode.INVALID_SETTLEMENT, "before maturity");
        assertError(() -> ENGINE.priceFromCleanPrice(FIVE_YEAR, LocalDate.of(2025, 1, 1), BigDecimal.TEN),
                ErrorCode.INVALID_SETTLEMENT, "before issue");
    }

    @Test
    @DisplayName("Maturity on a weekend: payment moves, price does not (discounting uses unadjusted dates)")
    void maturityOnWeekend() {
        Schedule following = schedule(aBond().maturityDate(LocalDate.of(2031, 2, 15)).issueDate(LocalDate.of(2026, 2, 15)).build());
        Schedule unadjusted = schedule(aBond().maturityDate(LocalDate.of(2031, 2, 15)).issueDate(LocalDate.of(2026, 2, 15))
                .businessDayConvention(com.bondforge.calendar.BusinessDayConvention.UNADJUSTED).build());

        assertThat(following.cashFlows().get(9).paymentDate()).isEqualTo("2031-02-17");
        assertThat(ENGINE.priceFromYield(following, SETTLEMENT, 0.07))
                .isEqualTo(ENGINE.priceFromYield(unadjusted, SETTLEMENT, 0.07));
    }

    private static void assertError(ThrowingCallable call, ErrorCode code, String messagePart) {
        assertThatThrownBy(call)
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining(messagePart)
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(code);
    }
}
