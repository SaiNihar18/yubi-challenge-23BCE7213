package com.bondforge.persistence;

import com.bondforge.domain.PricingMethod;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves batch runs and reads them back.
 *
 * <p>{@link #save} writes the run row and every result row in one transaction: all or nothing. If
 * another request saved the same idempotency key first, the unique constraint makes the run insert
 * fail with {@code DuplicateKeyException}, and the transaction rolls back.
 */
@Repository
public class PricingRunRepository {

    private static final String INSERT_RESULT = "INSERT INTO pricing_result (run_id, item_index, request_id, "
            + "bond_id, settlement_date, method, curve_id, clean_price, accrued_interest, dirty_price, yield, "
            + "macaulay_duration, modified_duration, convexity, dv01, yield_elasticity, curve_dirty_price, "
            + "z_spread_bps, error_code, error_message) VALUES (:runId, :itemIndex, :requestId, :bondId, "
            + ":settlementDate, :method, "
            + "(SELECT curve_id FROM yield_curve WHERE name = :curveName AND curve_date = :curveDate), "
            + ":cleanPrice, :accruedInterest, :dirtyPrice, :yield, :macaulayDuration, :modifiedDuration, "
            + ":convexity, :dv01, :yieldElasticity, :curveDirtyPrice, :zSpreadBps, :errorCode, :errorMessage)";

    private static final String SELECT_RUN = "SELECT run_id, idempotency_key, request_hash, requested_at, "
            + "item_count, success_count, error_count, duration_ms, engine_version FROM pricing_run ";

    private static final String SELECT_RESULT = "SELECT r.run_id, r.item_index, r.request_id, r.bond_id, "
            + "r.settlement_date, r.method, c.name AS curve_name, c.curve_date, r.clean_price, r.accrued_interest, "
            + "r.dirty_price, r.yield, r.macaulay_duration, r.modified_duration, r.convexity, r.dv01, "
            + "r.yield_elasticity, r.curve_dirty_price, r.z_spread_bps, r.error_code, r.error_message, r.created_at "
            + "FROM pricing_result r LEFT JOIN yield_curve c ON c.curve_id = r.curve_id ";

    private final JdbcClient jdbc;
    private final NamedParameterJdbcTemplate batch;

    public PricingRunRepository(JdbcClient jdbc, NamedParameterJdbcTemplate batch) {
        this.jdbc = jdbc;
        this.batch = batch;
    }

    /** Saves the run and its results; returns the new run id. */
    @Transactional
    public long save(NewRun run, List<StoredResult> results) {
        long runId = jdbc.sql("INSERT INTO pricing_run (idempotency_key, request_hash, item_count, success_count, "
                        + "error_count, duration_ms, engine_version) VALUES (:key, :hash, :items, :successes, "
                        + ":errors, :duration, :version) RETURNING run_id")
                .param("key", run.idempotencyKey(), Types.VARCHAR)
                .param("hash", run.requestHash())
                .param("items", results.size())
                .param("successes", run.successCount())
                .param("errors", run.errorCount())
                .param("duration", run.durationMillis())
                .param("version", run.engineVersion())
                .query(Long.class)
                .single();
        SqlParameterSource[] rows = results.stream()
                .map(result -> parameters(runId, result))
                .toArray(SqlParameterSource[]::new);
        batch.batchUpdate(INSERT_RESULT, rows);
        return runId;
    }

    public Optional<PricingRun> findById(long runId) {
        return jdbc.sql(SELECT_RUN + "WHERE run_id = :runId").param("runId", runId)
                .query((rs, n) -> mapRun(rs)).optional();
    }

    public Optional<PricingRun> findByIdempotencyKey(String key) {
        return jdbc.sql(SELECT_RUN + "WHERE idempotency_key = :key").param("key", key)
                .query((rs, n) -> mapRun(rs)).optional();
    }

    /** All results of a run, in input order. */
    public List<StoredResult> findResults(long runId) {
        return jdbc.sql(SELECT_RESULT + "WHERE r.run_id = :runId ORDER BY r.item_index")
                .param("runId", runId)
                .query((rs, n) -> mapResult(rs))
                .list();
    }

    /** Latest stored results for one bond, newest first. Uses the (bond_id, created_at) index. */
    public List<StoredResult> historyForBond(String bondId, int limit) {
        return jdbc.sql(SELECT_RESULT + "WHERE r.bond_id = :bondId ORDER BY r.created_at DESC, r.result_id DESC "
                        + "LIMIT :limit")
                .param("bondId", bondId)
                .param("limit", limit)
                .query((rs, n) -> mapResult(rs))
                .list();
    }

    /** Explicit SQL types, so PostgreSQL knows the type of a parameter even when it is null. */
    private static SqlParameterSource parameters(long runId, StoredResult r) {
        return new MapSqlParameterSource()
                .addValue("runId", runId)
                .addValue("itemIndex", r.itemIndex())
                .addValue("requestId", r.requestId())
                .addValue("bondId", r.bondId(), Types.VARCHAR)
                .addValue("settlementDate", r.settlementDate(), Types.DATE)
                .addValue("method", r.method().name())
                .addValue("curveName", r.curveName(), Types.VARCHAR)
                .addValue("curveDate", r.curveDate(), Types.DATE)
                .addValue("cleanPrice", r.cleanPrice(), Types.NUMERIC)
                .addValue("accruedInterest", r.accruedInterest(), Types.NUMERIC)
                .addValue("dirtyPrice", r.dirtyPrice(), Types.NUMERIC)
                .addValue("yield", r.yield(), Types.NUMERIC)
                .addValue("macaulayDuration", r.macaulayDuration(), Types.NUMERIC)
                .addValue("modifiedDuration", r.modifiedDuration(), Types.NUMERIC)
                .addValue("convexity", r.convexity(), Types.NUMERIC)
                .addValue("dv01", r.dv01(), Types.NUMERIC)
                .addValue("yieldElasticity", r.yieldElasticity(), Types.NUMERIC)
                .addValue("curveDirtyPrice", r.curveDirtyPrice(), Types.NUMERIC)
                .addValue("zSpreadBps", r.zSpreadBps(), Types.NUMERIC)
                .addValue("errorCode", r.errorCode(), Types.VARCHAR)
                .addValue("errorMessage", r.errorMessage(), Types.VARCHAR);
    }

    private static PricingRun mapRun(ResultSet rs) throws SQLException {
        return new PricingRun(rs.getLong("run_id"), rs.getString("idempotency_key"), rs.getString("request_hash"),
                rs.getObject("requested_at", OffsetDateTime.class).toInstant(), rs.getInt("item_count"),
                rs.getInt("success_count"), rs.getInt("error_count"), rs.getLong("duration_ms"),
                rs.getString("engine_version"));
    }

    private static StoredResult mapResult(ResultSet rs) throws SQLException {
        return new StoredResult(rs.getLong("run_id"), rs.getInt("item_index"), rs.getString("request_id"),
                rs.getString("bond_id"), rs.getObject("settlement_date", LocalDate.class),
                PricingMethod.valueOf(rs.getString("method")), rs.getString("curve_name"),
                rs.getObject("curve_date", LocalDate.class), rs.getBigDecimal("clean_price"),
                rs.getBigDecimal("accrued_interest"), rs.getBigDecimal("dirty_price"), rs.getBigDecimal("yield"),
                rs.getBigDecimal("macaulay_duration"), rs.getBigDecimal("modified_duration"),
                rs.getBigDecimal("convexity"), rs.getBigDecimal("dv01"), rs.getBigDecimal("yield_elasticity"),
                rs.getBigDecimal("curve_dirty_price"), rs.getBigDecimal("z_spread_bps"), rs.getString("error_code"),
                rs.getString("error_message"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
