package com.bondforge.schedule;

import static com.bondforge.domain.BondTermsBuilder.aBond;
import static org.assertj.core.api.Assertions.assertThat;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.calendar.HolidayCalendar;
import com.bondforge.calendar.HolidayListCalendar;
import com.bondforge.calendar.WeekendCalendar;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.CashFlow;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import com.bondforge.domain.Schedule;
import com.bondforge.testsupport.ScheduleInvariants;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("unit")
class ScheduleGeneratorTest {

    private static final HolidayCalendar WEEKENDS = new WeekendCalendar();

    @Test
    @DisplayName("Worked example 7: month-end maturity with EOM keeps every coupon on a month end")
    void endOfMonthSchedule() {
        BondTerms bond = aBond().issueDate(d(2027, 8, 31)).maturityDate(d(2030, 8, 31)).endOfMonth(true).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);

        assertThat(accrualEnds(schedule)).containsExactly(d(2028, 2, 29), d(2028, 8, 31), d(2029, 2, 28),
                d(2029, 8, 31), d(2030, 2, 28), d(2030, 8, 31));
        assertThat(schedule.cashFlows()).noneMatch(CashFlow::stub);
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("Worked example 7: dates anchored on maturity 30 Aug do not drift to the 28th")
    void anchoredScheduleDoesNotDrift() {
        BondTerms bond = aBond().issueDate(d(2027, 8, 30)).maturityDate(d(2030, 8, 30)).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);

        assertThat(accrualEnds(schedule)).containsExactly(d(2028, 2, 29), d(2028, 8, 30), d(2029, 2, 28),
                d(2029, 8, 30), d(2030, 2, 28), d(2030, 8, 30));
        assertThat(schedule.cashFlows().get(3).accrualStart()).isEqualTo(d(2029, 2, 28));
        assertThat(schedule.cashFlows().get(3).reference().refStart()).isEqualTo(d(2029, 2, 28));
    }

    @Test
    @DisplayName("Regular 5-year 6% semi-annual 30/360 bond: 10 coupons of 3 and principal 100 at the end")
    void regularBond() {
        Schedule schedule = ScheduleGenerator.generate(aBond().build(), WEEKENDS);
        List<CashFlow> flows = schedule.cashFlows();

        assertThat(flows).hasSize(10);
        assertThat(flows).allSatisfy(flow -> assertThat(flow.coupon()).isEqualByComparingTo("3"));
        assertThat(flows.get(9).principal()).isEqualByComparingTo("100");
        assertThat(flows.get(9).total()).isEqualByComparingTo("103");
        assertThat(flows.subList(0, 9)).allSatisfy(flow -> assertThat(flow.principal()).isZero());
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("Short first stub: issue 1 Mar 2026, first coupon 15 Jul 2026 pays 134 days of 30/360")
    void shortFirstStub() {
        BondTerms bond = aBond().issueDate(d(2026, 3, 1)).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);
        CashFlow first = schedule.cashFlows().get(0);

        assertThat(schedule.cashFlows()).hasSize(10);
        assertThat(first.stub()).isTrue();
        assertThat(first.accrualStart()).isEqualTo(d(2026, 3, 1));
        assertThat(first.accrualEnd()).isEqualTo(d(2026, 7, 15));
        assertThat(first.reference().refStart()).isEqualTo(d(2026, 1, 15));
        assertThat(first.coupon()).isEqualByComparingTo(ratio(6 * 134, 360));
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("A first coupon date on the regular cycle gives the same schedule as no first coupon date")
    void explicitShortStubMatchesImplicit() {
        BondTerms implicit = aBond().issueDate(d(2026, 3, 1)).build();
        BondTerms explicit = aBond().issueDate(d(2026, 3, 1)).firstCouponDate(d(2026, 7, 15)).build();

        assertThat(ScheduleGenerator.generate(explicit, WEEKENDS).cashFlows())
                .isEqualTo(ScheduleGenerator.generate(implicit, WEEKENDS).cashFlows());
    }

    @Test
    @DisplayName("Long first stub: issue 1 Nov 2025, first coupon 15 Jul 2026 under ACT/ACT ICMA")
    void longFirstStub() {
        BondTerms bond = aBond().dayCount(DayCountConvention.ACT_ACT_ICMA)
                .issueDate(d(2025, 11, 1)).firstCouponDate(d(2026, 7, 15)).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);
        CashFlow first = schedule.cashFlows().get(0);

        assertThat(schedule.cashFlows()).hasSize(10);
        assertThat(first.stub()).isTrue();
        assertThat(first.accrualStart()).isEqualTo(d(2025, 11, 1));
        assertThat(first.reference().refStart()).isEqualTo(d(2026, 1, 15));
        // 6 x (0.5 + 75 / (2 x 184)): one full notional half year plus 75 days of the one before.
        BigDecimal expected = new BigDecimal("6").multiply(new BigDecimal("0.5").add(ratio(75, 368)));
        assertThat(first.coupon()).isCloseTo(expected, org.assertj.core.api.Assertions.within(new BigDecimal("1e-30")));
        assertThat(schedule.cashFlows().get(1).coupon()).isEqualByComparingTo("3");
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("First period is regular, not a stub, when issue falls on a cycle date")
    void issueOnCycleIsRegular() {
        Schedule schedule = ScheduleGenerator.generate(aBond().build(), WEEKENDS);

        assertThat(schedule.cashFlows().get(0).stub()).isFalse();
        assertThat(schedule.cashFlows().get(0).reference().refStart()).isEqualTo(d(2026, 1, 15));
    }

    @ParameterizedTest(name = "{0}: {1} periods in two years")
    @CsvSource({"ANNUAL, 2", "SEMI_ANNUAL, 4", "QUARTERLY, 8", "MONTHLY, 24"})
    @DisplayName("Every frequency gives the right number of regular periods")
    void everyFrequency(Frequency frequency, int periods) {
        BondTerms bond = aBond().frequency(frequency).maturityDate(d(2028, 1, 15)).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);

        assertThat(schedule.cashFlows()).hasSize(periods);
        assertThat(schedule.cashFlows()).noneMatch(CashFlow::stub);
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("A 30-year monthly bond has 360 periods")
    void thirtyYearMonthly() {
        BondTerms bond = aBond().frequency(Frequency.MONTHLY).maturityDate(d(2056, 1, 15)).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);

        assertThat(schedule.cashFlows()).hasSize(360);
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("Zero coupon bond: every coupon is 0, only principal 100 at maturity")
    void zeroCoupon() {
        Schedule schedule = ScheduleGenerator.generate(aBond().couponRate("0").build(), WEEKENDS);

        assertThat(schedule.cashFlows()).allSatisfy(flow -> assertThat(flow.coupon()).isZero());
        assertThat(schedule.cashFlows().get(9).total()).isEqualByComparingTo("100");
        ScheduleInvariants.assertValid(schedule, WEEKENDS);
    }

    @Test
    @DisplayName("Payment dates move off weekends and holidays, accrual dates and coupons do not")
    void paymentDatesAdjusted() {
        HolidayCalendar calendar = new HolidayListCalendar("TEST", Set.of(d(2027, 2, 15)));
        BondTerms bond = aBond().issueDate(d(2026, 2, 15)).maturityDate(d(2027, 2, 15)).build();

        List<CashFlow> flows = ScheduleGenerator.generate(bond, calendar).cashFlows();

        // 15 Aug 2026 is a Saturday; 15 Feb 2027 is a Monday made a holiday here.
        assertThat(flows.get(0).accrualEnd()).isEqualTo(d(2026, 8, 15));
        assertThat(flows.get(0).paymentDate()).isEqualTo(d(2026, 8, 17));
        assertThat(flows.get(1).accrualEnd()).isEqualTo(d(2027, 2, 15));
        assertThat(flows.get(1).paymentDate()).isEqualTo(d(2027, 2, 16));
        assertThat(flows).allSatisfy(flow -> assertThat(flow.coupon()).isEqualByComparingTo("3"));
    }

    @Test
    @DisplayName("Each business day convention is applied to payment dates")
    void businessDayConventions() {
        BondTerms preceding = aBond().issueDate(d(2026, 2, 15)).maturityDate(d(2027, 2, 15))
                .businessDayConvention(BusinessDayConvention.PRECEDING).build();
        BondTerms unadjusted = aBond().issueDate(d(2026, 2, 15)).maturityDate(d(2027, 2, 15))
                .businessDayConvention(BusinessDayConvention.UNADJUSTED).build();
        // Maturity Sunday 31 Jan 2027: modified following stays in January.
        BondTerms modified = aBond().issueDate(d(2026, 1, 31)).maturityDate(d(2027, 1, 31)).endOfMonth(true)
                .businessDayConvention(BusinessDayConvention.MODIFIED_FOLLOWING).build();

        assertThat(ScheduleGenerator.generate(preceding, WEEKENDS).cashFlows().get(0).paymentDate())
                .isEqualTo(d(2026, 8, 14));
        assertThat(ScheduleGenerator.generate(unadjusted, WEEKENDS).cashFlows().get(0).paymentDate())
                .isEqualTo(d(2026, 8, 15));
        assertThat(ScheduleGenerator.generate(modified, WEEKENDS).cashFlows().get(1).paymentDate())
                .isEqualTo(d(2027, 1, 29));
    }

    @Test
    @DisplayName("Leap day maturity 29 Feb 2032 with EOM gives month-end coupons")
    void leapDayMaturity() {
        BondTerms bond = aBond().issueDate(d(2030, 2, 28)).maturityDate(d(2032, 2, 29)).endOfMonth(true).build();

        Schedule schedule = ScheduleGenerator.generate(bond, WEEKENDS);

        assertThat(accrualEnds(schedule)).containsExactly(d(2030, 8, 31), d(2031, 2, 28), d(2031, 8, 31), d(2032, 2, 29));
        assertThat(schedule.cashFlows().get(0).stub()).isFalse();
    }

    @Test
    @DisplayName("ACT/365F coupons vary with the number of days in the period")
    void actual365CouponsVary() {
        BondTerms bond = aBond().dayCount(DayCountConvention.ACT_365_FIXED).maturityDate(d(2027, 1, 15)).build();

        List<CashFlow> flows = ScheduleGenerator.generate(bond, WEEKENDS).cashFlows();

        assertThat(flows.get(0).coupon()).isEqualByComparingTo(ratio(6 * 181, 365));
        assertThat(flows.get(1).coupon()).isEqualByComparingTo(ratio(6 * 184, 365));
    }

    private static List<LocalDate> accrualEnds(Schedule schedule) {
        return schedule.cashFlows().stream().map(CashFlow::accrualEnd).toList();
    }

    private static BigDecimal ratio(long numerator, long denominator) {
        return BigDecimal.valueOf(numerator).divide(BigDecimal.valueOf(denominator), MathContext.DECIMAL128);
    }

    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }
}
