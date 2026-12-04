package com.bondforge.daycount;

import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.ReferencePeriod;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Turns two dates into a day count and a fraction of a year, using one convention.
 *
 * <p>This is the strategy pattern: there is one small class per convention, and
 * {@link DayCounters#of} picks the right one. Adding a convention means adding one class and one
 * enum value.
 *
 * <p>Rules for all implementations:
 * <ul>
 *   <li>{@code start} must not be after {@code end}; otherwise an IllegalArgumentException.</li>
 *   <li>Year fractions are BigDecimal computed with {@code MathContext.DECIMAL128}.</li>
 *   <li>The reference period is only used by ACT/ACT ICMA. Others ignore it, and it may be null.</li>
 *   <li>Implementations are stateless, so one instance is shared by all threads.</li>
 * </ul>
 */
public interface DayCounter {

    DayCountConvention convention();

    long days(LocalDate start, LocalDate end);

    BigDecimal yearFraction(LocalDate start, LocalDate end, ReferencePeriod ref);
}
