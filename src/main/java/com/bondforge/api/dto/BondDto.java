package com.bondforge.api.dto;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Bond terms as JSON, for requests and responses. Rules about values (coupon at most 1, maturity
 * after issue, and so on) are checked by {@link BondTerms}, the same as for CSV files.
 *
 * <p>{@code endOfMonth} defaults to false and {@code settlementLagDays} to 1 (T+1).
 */
public record BondDto(
        @NotBlank @Size(max = BondTerms.MAX_BOND_ID_LENGTH) @Pattern(regexp = Inputs.NO_CONTROL) String bondId,
        @Size(max = BondTerms.MAX_ISIN_LENGTH) @Pattern(regexp = Inputs.NO_CONTROL) String isin,
        @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal faceValue,
        @NotNull @Digits(integer = Inputs.DIGITS, fraction = Inputs.DIGITS) BigDecimal couponRate,
        @NotNull Frequency frequency,
        @NotNull DayCountConvention dayCount,
        @NotNull LocalDate issueDate,
        @NotNull LocalDate maturityDate,
        LocalDate firstCouponDate,
        @NotNull BusinessDayConvention businessDayConvention,
        @NotBlank @Size(max = BondTerms.MAX_CALENDAR_ID_LENGTH) @Pattern(regexp = Inputs.NO_CONTROL) String calendarId,
        Boolean endOfMonth,
        Integer settlementLagDays) {

    private static final int DEFAULT_LAG = 1;

    public BondTerms toTerms() {
        return new BondTerms(bondId, isin, faceValue, couponRate, frequency, dayCount, issueDate, maturityDate,
                firstCouponDate, businessDayConvention, calendarId, Boolean.TRUE.equals(endOfMonth),
                settlementLagDays == null ? DEFAULT_LAG : settlementLagDays);
    }

    public static BondDto from(BondTerms t) {
        return new BondDto(t.bondId(), t.isin(), t.faceValue(), t.couponRate(), t.frequency(), t.dayCount(),
                t.issueDate(), t.maturityDate(), t.firstCouponDate(), t.businessDayConvention(), t.calendarId(),
                t.endOfMonth(), t.settlementLagDays());
    }
}
