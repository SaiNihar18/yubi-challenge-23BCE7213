package com.bondforge.service;

import com.bondforge.batch.BatchPricingService;
import com.bondforge.batch.BatchResult;
import com.bondforge.batch.MarketContext;
import com.bondforge.batch.PricingRequest;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.persistence.NewRun;
import com.bondforge.persistence.PricingRun;
import com.bondforge.persistence.PricingRunRepository;
import com.bondforge.persistence.StoredResult;
import com.bondforge.pricing.PricingEngine;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * Prices a batch against stored bonds and curves and keeps the run for audit.
 *
 * <p>Idempotency: with a key, a repeat of the same requests returns the stored run without pricing
 * again. The same key with different requests is refused with CONFLICT. Two requests racing with
 * one key may both compute, but the database's unique constraint lets only one save; the other
 * then returns the winner's run. So there is exactly one run per key.
 */
@Service
public class BatchRunService {

    public static final int MAX_KEY_LENGTH = 64;
    public static final int MAX_HISTORY_LIMIT = 1_000;

    private final BatchPricingService pricing;
    private final PricingEngine engine;
    private final MarketLoader markets;
    private final PricingRunRepository runs;

    public BatchRunService(BatchPricingService pricing, PricingEngine engine, MarketLoader markets,
            PricingRunRepository runs) {
        this.pricing = pricing;
        this.engine = engine;
        this.markets = markets;
        this.runs = runs;
    }

    /** @param idempotencyKey optional caller key, at most 64 characters, null for none */
    public StoredRun price(String idempotencyKey, List<PricingRequest> requests) {
        checkKey(idempotencyKey);
        pricing.requireWithinLimit(requests.size());
        String hash = hash(requests);
        Optional<StoredRun> earlier = findByKey(idempotencyKey, hash);
        if (earlier.isPresent()) {
            return earlier.get();
        }
        BatchResult result = pricing.priceAll(requests, marketFor(requests));
        try {
            long runId = runs.save(newRun(idempotencyKey, hash, result), rows(requests, result));
            return load(runId, false);
        } catch (DuplicateKeyException race) {
            // Another request with this key saved first; its transaction won, ours rolled back.
            return findByKey(idempotencyKey, hash).orElseThrow(() -> race);
        }
    }

    /** Stores a batch that was priced elsewhere (the evaluation run), without an idempotency key. */
    public long record(List<PricingRequest> requests, BatchResult result) {
        return runs.save(newRun(null, hash(requests), result), rows(requests, result));
    }

    public StoredRun get(long runId) {
        return load(runId, false);
    }

    public List<StoredResult> history(String bondId, int limit) {
        if (limit < 1 || limit > MAX_HISTORY_LIMIT) {
            throw new IllegalArgumentException("limit must be from 1 to " + MAX_HISTORY_LIMIT);
        }
        return runs.historyForBond(bondId, limit);
    }

    private static void checkKey(String key) {
        if (key != null && (key.isBlank() || key.length() > MAX_KEY_LENGTH)) {
            throw new IllegalArgumentException("idempotency key must be 1 to " + MAX_KEY_LENGTH + " characters");
        }
    }

    private Optional<StoredRun> findByKey(String key, String hash) {
        if (key == null) {
            return Optional.empty();
        }
        return runs.findByIdempotencyKey(key).map(run -> {
            if (!run.requestHash().equals(hash)) {
                throw new BondForgeException(ErrorCode.CONFLICT,
                        "idempotency key " + key + " was already used with different requests");
            }
            return new StoredRun(run, runs.findResults(run.runId()), true);
        });
    }

    private StoredRun load(long runId, boolean replayed) {
        PricingRun run = runs.findById(runId)
                .orElseThrow(() -> new BondForgeException(ErrorCode.NOT_FOUND, "pricing run " + runId + " not found"));
        return new StoredRun(run, runs.findResults(runId), replayed);
    }

    private MarketContext marketFor(List<PricingRequest> requests) {
        return markets.load(
                requests.stream().map(PricingRequest::bondId).filter(Objects::nonNull).collect(Collectors.toSet()),
                requests.stream().map(PricingRequest::curveName).filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    private NewRun newRun(String key, String hash, BatchResult result) {
        return new NewRun(key, hash, result.successCount(), result.errorCount(), result.durationMillis(),
                engine.config().engineVersion());
    }

    private static List<StoredResult> rows(List<PricingRequest> requests, BatchResult result) {
        return result.items().stream()
                .map(item -> ResultRows.toRow(requests.get(item.index()), item))
                .toList();
    }

    /** SHA-256 of the text form of every request, in order. */
    static String hash(List<PricingRequest> requests) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (PricingRequest request : requests) {
                digest.update(request.toString().getBytes(StandardCharsets.UTF_8));
                digest.update((byte) '\n');
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
