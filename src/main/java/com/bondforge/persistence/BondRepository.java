package com.bondforge.persistence;

import com.bondforge.calendar.BusinessDayConvention;
import com.bondforge.domain.BondTerms;
import com.bondforge.domain.DayCountConvention;
import com.bondforge.domain.Frequency;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes bond terms with explicit SQL. Stored bonds are never updated. */
@Repository
public class BondRepository {

    private static final String COLUMNS = "bond_id, isin, face_value, coupon_rate, frequency, day_count, "
            + "issue_date, maturity_date, first_coupon_date, business_day_convention, calendar_id, "
            + "end_of_month, settlement_lag_days";

    private final JdbcClient jdbc;

    public BondRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Inserts the bond unless the id already exists. Returns true if a row was inserted.
     * {@code ON CONFLICT DO NOTHING} makes this safe when two requests store the same bond at once.
     */
    public boolean insertIfAbsent(BondTerms bond) {
        int rows = jdbc.sql("INSERT INTO bond (" + COLUMNS + ") VALUES (:bondId, :isin, :faceValue, :couponRate, "
                        + ":frequency, :dayCount, :issueDate, :maturityDate, :firstCouponDate, :convention, "
                        + ":calendarId, :endOfMonth, :lag) ON CONFLICT (bond_id) DO NOTHING")
                .param("bondId", bond.bondId())
                .param("isin", bond.isin(), java.sql.Types.VARCHAR)
                .param("faceValue", bond.faceValue())
                .param("couponRate", bond.couponRate())
                .param("frequency", bond.frequency().name())
                .param("dayCount", bond.dayCount().name())
                .param("issueDate", bond.issueDate())
                .param("maturityDate", bond.maturityDate())
                .param("firstCouponDate", bond.firstCouponDate(), java.sql.Types.DATE)
                .param("convention", bond.businessDayConvention().name())
                .param("calendarId", bond.calendarId())
                .param("endOfMonth", bond.endOfMonth())
                .param("lag", bond.settlementLagDays())
                .update();
        return rows == 1;
    }

    public Optional<BondTerms> findById(String bondId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM bond WHERE bond_id = :bondId")
                .param("bondId", bondId)
                .query((rs, row) -> map(rs))
                .optional();
    }

    /** The bonds with these ids, in one query. Unknown ids are simply absent. */
    public List<BondTerms> findByIds(Collection<String> bondIds) {
        if (bondIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT " + COLUMNS + " FROM bond WHERE bond_id IN (:ids)")
                .param("ids", bondIds)
                .query((rs, row) -> map(rs))
                .list();
    }

    public List<BondTerms> findAll(int limit) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM bond ORDER BY bond_id LIMIT :limit")
                .param("limit", limit)
                .query((rs, row) -> map(rs))
                .list();
    }

    private static BondTerms map(ResultSet rs) throws SQLException {
        return new BondTerms(
                rs.getString("bond_id"),
                rs.getString("isin"),
                rs.getBigDecimal("face_value"),
                rs.getBigDecimal("coupon_rate"),
                Frequency.valueOf(rs.getString("frequency")),
                DayCountConvention.valueOf(rs.getString("day_count")),
                rs.getObject("issue_date", LocalDate.class),
                rs.getObject("maturity_date", LocalDate.class),
                rs.getObject("first_coupon_date", LocalDate.class),
                BusinessDayConvention.valueOf(rs.getString("business_day_convention")),
                rs.getString("calendar_id"),
                rs.getBoolean("end_of_month"),
                rs.getInt("settlement_lag_days"));
    }
}
