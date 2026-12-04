package com.bondforge.marketdata;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import com.bondforge.error.BondForgeException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Loads {@code bonds.csv}. Every row becomes a validated {@link BondTerms}, or an error with its
 * line number.
 *
 * <p>Optional columns: {@code isin}, {@code first_coupon_date}, {@code end_of_month} (default
 * false) and {@code settlement_lag_days} (default 1, T+1). A repeated {@code bond_id} is an error.
 */
public final class BondLoader {

    public static final Set<String> REQUIRED_COLUMNS = Set.of("bond_id", "face_value", "coupon_rate", "frequency",
            "day_count", "issue_date", "maturity_date", "business_day_convention", "calendar_id");
    public static final int DEFAULT_SETTLEMENT_LAG_DAYS = 1;

    private BondLoader() {
    }

    public static LoadResult<BondTerms> load(Path path) {
        CsvFile file = CsvReader.read(path, REQUIRED_COLUMNS);
        List<BondTerms> bonds = new ArrayList<>();
        List<LoadError> errors = new ArrayList<>(file.errors());
        Set<String> seenIds = new HashSet<>();
        for (CsvRow row : file.rows()) {
            try {
                BondTerms bond = parse(row);
                if (!seenIds.add(bond.bondId())) {
                    errors.add(new LoadError(file.name(), row.line(), "duplicate bond_id " + bond.bondId()));
                    continue;
                }
                bonds.add(bond);
            } catch (BondForgeException e) {
                errors.add(new LoadError(file.name(), row.line(), e.getMessage()));
            }
        }
        return new LoadResult<>(bonds, errors);
    }

    static BondTerms parse(CsvRow row) {
        String firstCoupon = row.optional("first_coupon_date");
        String endOfMonth = row.optional("end_of_month");
        String lag = row.optional("settlement_lag_days");
        return new BondTerms(
                row.required("bond_id"),
                row.optional("isin"),
                Fields.decimal("face_value", row.required("face_value")),
                Fields.decimal("coupon_rate", row.required("coupon_rate")),
                Fields.choice("frequency", row.required("frequency"), Frequency.class),
                Fields.choice("day_count", row.required("day_count"), DayCountConvention.class),
                Fields.date("issue_date", row.required("issue_date")),
                Fields.date("maturity_date", row.required("maturity_date")),
                firstCoupon == null ? null : Fields.date("first_coupon_date", firstCoupon),
                Fields.choice("business_day_convention", row.required("business_day_convention"),
                        BusinessDayConvention.class),
                row.required("calendar_id"),
                endOfMonth != null && Fields.bool("end_of_month", endOfMonth),
                lag == null ? DEFAULT_SETTLEMENT_LAG_DAYS : Fields.integer("settlement_lag_days", lag));
    }
}
