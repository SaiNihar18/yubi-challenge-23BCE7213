package com.bondforge.schedule;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bondforge.calendar.WeekendCalendar;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.Schedule;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Tests for the settlement helpers on {@link Schedule}. Bond: 15 Jan 2026 to 15 Jan 2031, semi-annual. */
@Tag("unit")
class ScheduleTest {

    private static final Schedule SCHEDULE = ScheduleGenerator.generate(aBond().build(), new WeekendCalendar());

    @Test
    @DisplayName("Settlement inside a period finds that period and its remaining coupons")
    void insidePeriod() {
        LocalDate settlement = LocalDate.of(2026, 3, 10);

        assertThat(SCHEDULE.currentPeriod(settlement).accrualStart()).isEqualTo("2026-01-15");
        assertThat(SCHEDULE.remainingCashFlows(settlement)).hasSize(10);
    }

    @Test
    @DisplayName("Settlement on a coupon date belongs to the next period; that coupon goes to the seller")
    void onCouponDate() {
        LocalDate couponDate = LocalDate.of(2026, 7, 15);

        CashFlow current = SCHEDULE.currentPeriod(couponDate);

        assertThat(current.accrualStart()).isEqualTo(couponDate);
        assertThat(SCHEDULE.remainingCashFlows(couponDate)).hasSize(9);
        assertThat(SCHEDULE.remainingCashFlows(couponDate).get(0).accrualEnd()).isEqualTo("2027-01-15");
    }

    @Test
    @DisplayName("Settlement on the issue date is in the first period, the day before maturity in the last")
    void firstAndLastDay() {
        assertThat(SCHEDULE.currentPeriod(LocalDate.of(2026, 1, 15))).isEqualTo(SCHEDULE.cashFlows().get(0));
        List<CashFlow> lastDay = SCHEDULE.remainingCashFlows(LocalDate.of(2031, 1, 14));
        assertThat(lastDay).hasSize(1);
        assertThat(lastDay.get(0).total()).isEqualByComparingTo("103");
    }

    @Test
    @DisplayName("Every settlement date in the bond's life finds the period that contains it")
    void everyDayFindsItsPeriod() {
        for (LocalDate day = LocalDate.of(2026, 1, 15); day.isBefore(LocalDate.of(2031, 1, 15)); day = day.plusDays(1)) {
            CashFlow current = SCHEDULE.currentPeriod(day);
            assertThat(current.accrualStart()).isBeforeOrEqualTo(day);
            assertThat(current.accrualEnd()).isAfter(day);
        }
    }

    @Test
    @DisplayName("Settlement before issue, on maturity, after maturity or missing is rejected")
    void invalidSettlement() {
        assertInvalidSettlement(LocalDate.of(2026, 1, 14), "before issue date");
        assertInvalidSettlement(LocalDate.of(2031, 1, 15), "must be before maturity");
        assertInvalidSettlement(LocalDate.of(2032, 1, 1), "must be before maturity");
        assertInvalidSettlement(null, "required");
    }

    @Test
    @DisplayName("Amounts per 100 are scaled to the real face value")
    void scaleToFace() {
        Schedule million = ScheduleGenerator.generate(aBond().faceValue("1000000").build(), new WeekendCalendar());

        assertThat(million.forFace(million.cashFlows().get(0).coupon())).isEqualByComparingTo("30000");
        assertThat(SCHEDULE.forFace(new BigDecimal("3"))).isEqualByComparingTo("3");
    }

    private static void assertInvalidSettlement(LocalDate settlement, String messagePart) {
        assertThatThrownBy(() -> SCHEDULE.currentPeriod(settlement))
                .isInstanceOf(BondForgeException.class)
                .hasMessageContaining(messagePart)
                .extracting(e -> ((BondForgeException) e).code())
                .isEqualTo(ErrorCode.INVALID_SETTLEMENT);
    }
}
