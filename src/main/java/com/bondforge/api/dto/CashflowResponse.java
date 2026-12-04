package com.bondforge.api.dto;

import com.bondforge.domain.CashFlow;
import com.bondforge.domain.Schedule;
import com.bondforge.numeric.Rounding;
import com.bondforge.pricing.AccruedInterestCalculator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A bond's schedule, with amounts both per 100 face and for the bond's real face value. With a
 * settlement date it also shows accrued interest and which payments are still due.
 *
 * @param settlementDate  null when no trade date was given
 * @param accruedInterest accrued per 100 face at settlement, null without a settlement date
 * @param accruedAmount   accrued for the real face value, null without a settlement date
 */
public record CashflowResponse(String bondId, LocalDate settlementDate, BigDecimal accruedInterest,
        BigDecimal accruedAmount, List<Period> periods) {

    /** One coupon period. {@code remaining} is null without a settlement date. */
    public record Period(LocalDate accrualStart, LocalDate accrualEnd, LocalDate paymentDate, boolean stub,
            BigDecimal couponPer100, BigDecimal principalPer100, BigDecimal couponAmount,
            BigDecimal principalAmount, Boolean remaining) {
    }

    public static CashflowResponse of(Schedule schedule, LocalDate settlement) {
        List<Period> periods = schedule.cashFlows().stream()
                .map(flow -> period(schedule, flow, settlement))
                .toList();
        if (settlement == null) {
            return new CashflowResponse(schedule.terms().bondId(), null, null, null, periods);
        }
        BigDecimal accrued = AccruedInterestCalculator.accruedPer100(schedule, settlement);
        return new CashflowResponse(schedule.terms().bondId(), settlement, Rounding.price(accrued),
                Rounding.price(schedule.forFace(accrued)), periods);
    }

    private static Period period(Schedule schedule, CashFlow flow, LocalDate settlement) {
        return new Period(flow.accrualStart(), flow.accrualEnd(), flow.paymentDate(), flow.stub(),
                Rounding.price(flow.coupon()), Rounding.price(flow.principal()),
                Rounding.price(schedule.forFace(flow.coupon())), Rounding.price(schedule.forFace(flow.principal())),
                settlement == null ? null : flow.accrualEnd().isAfter(settlement));
    }
}
