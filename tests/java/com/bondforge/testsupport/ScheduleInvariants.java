package com.bondforge.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Schedule;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Checks the rules every schedule must follow (plan L2 item 8). Written without reusing the
 * generator's logic, so it can catch generator bugs.
 */
public final class ScheduleInvariants {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private ScheduleInvariants() {
    }

    public static void assertValid(Schedule schedule, HolidayCalendar calendar) {
        BondTerms terms = schedule.terms();
        List<CashFlow> flows = schedule.cashFlows();
        String bond = terms.toString();

        assertThat(flows.get(0).accrualStart()).as("first period starts on issue: %s", bond).isEqualTo(terms.issueDate());
        assertThat(flows.get(flows.size() - 1).accrualEnd()).as("last period ends on maturity: %s", bond)
                .isEqualTo(terms.maturityDate());
        if (terms.firstCouponDate() != null) {
            assertThat(flows.get(0).accrualEnd()).as("first coupon date: %s", bond).isEqualTo(terms.firstCouponDate());
        }

        BigDecimal totalPrincipal = BigDecimal.ZERO;
        for (int i = 0; i < flows.size(); i++) {
            CashFlow flow = flows.get(i);
            assertPeriod(flow, terms, calendar, i == 0, bond);
            if (i > 0) {
                CashFlow previous = flows.get(i - 1);
                assertThat(flow.accrualStart()).as("periods are contiguous: %s", bond).isEqualTo(previous.accrualEnd());
                assertThat(flow.paymentDate()).as("payment dates increase: %s", bond).isAfter(previous.paymentDate());
            }
            totalPrincipal = totalPrincipal.add(flow.principal());
        }
        assertThat(totalPrincipal).as("total principal is face: %s", bond).isEqualByComparingTo(HUNDRED);
        assertThat(flows.get(flows.size() - 1).principal()).as("principal on last period: %s", bond)
                .isEqualByComparingTo(HUNDRED);
    }

    private static void assertPeriod(CashFlow flow, BondTerms terms, HolidayCalendar calendar, boolean first, String bond) {
        assertThat(flow.accrualEnd()).as("accrual dates increase: %s", bond).isAfter(flow.accrualStart());
        assertThat(flow.reference().refEnd()).as("reference ends on coupon date: %s", bond).isEqualTo(flow.accrualEnd());
        assertThat(flow.coupon().signum()).as("coupon not negative: %s", bond).isGreaterThanOrEqualTo(0);
        assertPaymentDate(flow, terms, calendar, bond);
        if (first) {
            return;
        }
        assertThat(flow.stub()).as("only the first period can be a stub: %s", bond).isFalse();
        assertThat(flow.reference().refStart()).as("regular reference is the period: %s", bond)
                .isEqualTo(flow.accrualStart());
        LocalDate oneRegularPeriodLater = flow.accrualStart().plusMonths(terms.frequency().monthsPerPeriod());
        assertThat(Math.abs(ChronoUnit.DAYS.between(oneRegularPeriodLater, flow.accrualEnd())))
                .as("regular period is one coupon period long (month-end tolerance): %s", bond)
                .isLessThanOrEqualTo(3);
        if (terms.dayCount() == DayCountConvention.ACT_ACT_ICMA) {
            // 1/12 has no exact decimal form, so allow a difference in the 30th decimal place.
            BigDecimal regularCoupon = HUNDRED.multiply(terms.couponRate())
                    .divide(BigDecimal.valueOf(terms.frequency().periodsPerYear()), MathContext.DECIMAL128);
            assertThat(flow.coupon()).as("ICMA regular coupon is rate / f: %s", bond)
                    .isCloseTo(regularCoupon, within(new BigDecimal("1e-30")));
        }
    }

    private static void assertPaymentDate(CashFlow flow, BondTerms terms, HolidayCalendar calendar, String bond) {
        if (terms.businessDayConvention() == BusinessDayConvention.UNADJUSTED) {
            assertThat(flow.paymentDate()).as("unadjusted payment: %s", bond).isEqualTo(flow.accrualEnd());
            return;
        }
        assertThat(calendar.isBusinessDay(flow.paymentDate())).as("payment on a business day: %s", bond).isTrue();
        assertThat(Math.abs(ChronoUnit.DAYS.between(flow.accrualEnd(), flow.paymentDate())))
                .as("payment close to coupon date: %s", bond).isLessThan(10);
    }
}
