package com.bondforge.persistence;

import com.bondforge.curve.CurvePoint;
import com.bondforge.curve.YieldCurve;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Reads and writes zero curves. A curve and its points are saved in one transaction. */
@Repository
public class CurveRepository {

    private static final String SELECT = "SELECT c.curve_id, c.name, c.curve_date, p.tenor_years, p.zero_rate "
            + "FROM yield_curve c JOIN curve_point p ON p.curve_id = c.curve_id ";

    private final JdbcClient jdbc;
    private final NamedParameterJdbcTemplate batch;

    public CurveRepository(JdbcClient jdbc, NamedParameterJdbcTemplate batch) {
        this.jdbc = jdbc;
        this.batch = batch;
    }

    /** Inserts the curve unless one with the same name and date exists. Returns true if inserted. */
    @Transactional
    public boolean insertIfAbsent(YieldCurve curve) {
        Optional<Long> curveId = jdbc.sql("INSERT INTO yield_curve (name, curve_date) VALUES (:name, :date) "
                        + "ON CONFLICT (name, curve_date) DO NOTHING RETURNING curve_id")
                .param("name", curve.name())
                .param("date", curve.curveDate())
                .query(Long.class)
                .optional();
        if (curveId.isEmpty()) {
            return false;
        }
        SqlParameterSource[] points = curve.points().stream()
                .map(point -> new MapSqlParameterSource()
                        .addValue("curveId", curveId.get())
                        .addValue("tenor", BigDecimal.valueOf(point.tenorYears()))
                        .addValue("rate", BigDecimal.valueOf(point.zeroRate())))
                .toArray(SqlParameterSource[]::new);
        batch.batchUpdate("INSERT INTO curve_point (curve_id, tenor_years, zero_rate) "
                + "VALUES (:curveId, :tenor, :rate)", points);
        return true;
    }

    public Optional<YieldCurve> findByNameAndDate(String name, LocalDate date) {
        return query(SELECT + "WHERE c.name = :name AND c.curve_date = :date ORDER BY p.tenor_years",
                Map.of("name", name, "date", date)).stream().findFirst();
    }

    /** The most recent curve with this name. */
    public Optional<YieldCurve> findLatest(String name) {
        return query(SELECT + "WHERE c.curve_id = (SELECT curve_id FROM yield_curve WHERE name = :name "
                        + "ORDER BY curve_date DESC LIMIT 1) ORDER BY p.tenor_years",
                Map.of("name", name)).stream().findFirst();
    }

    /** All curves (every date) with these names, for pricing a batch. */
    public List<YieldCurve> findByNames(Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return query(SELECT + "WHERE c.name IN (:names) ORDER BY c.curve_id, p.tenor_years", Map.of("names", names));
    }

    /** One joined row: a curve and one of its points. */
    private record Row(long curveId, String name, LocalDate date, double tenor, double rate) {
    }

    private List<YieldCurve> query(String sql, Map<String, ?> parameters) {
        List<Row> rows = jdbc.sql(sql)
                .params(parameters)
                .query((rs, n) -> new Row(rs.getLong("curve_id"), rs.getString("name"),
                        rs.getObject("curve_date", LocalDate.class), rs.getBigDecimal("tenor_years").doubleValue(),
                        rs.getBigDecimal("zero_rate").doubleValue()))
                .list();
        Map<Long, List<Row>> byCurve = new LinkedHashMap<>();
        for (Row row : rows) {
            byCurve.computeIfAbsent(row.curveId(), id -> new ArrayList<>()).add(row);
        }
        return byCurve.values().stream()
                .map(group -> new YieldCurve(group.get(0).name(), group.get(0).date(),
                        group.stream().map(row -> new CurvePoint(row.tenor(), row.rate())).toList()))
                .toList();
    }
}
