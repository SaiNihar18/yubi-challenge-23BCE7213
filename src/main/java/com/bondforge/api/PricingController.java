package com.bondforge.api;

import com.bondforge.api.dto.BatchRequest;
import com.bondforge.api.dto.CurvePriceRequest;
import com.bondforge.api.dto.PriceRequest;
import com.bondforge.api.dto.YieldRequest;
import com.bondforge.domain.PricingResult;
import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.SinglePricingService;
import com.bondforge.service.StoredRun;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pricing. The single price endpoints are pure computation and write nothing (low latency); batch
 * runs are stored for audit.
 */
@RestController
@RequestMapping("/api/v1/pricing")
@Tag(name = "Pricing")
public class PricingController {

    private final SinglePricingService pricing;
    private final BatchRunService runs;

    public PricingController(SinglePricingService pricing, BatchRunService runs) {
        this.pricing = pricing;
        this.runs = runs;
    }

    @Operation(summary = "Price from yield")
    @PostMapping("/price")
    public PricingResult price(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.PRICE)))
            @Valid @RequestBody PriceRequest request) {
        return pricing.fromYield(request.toRef(), request.yield().doubleValue());
    }

    @Operation(summary = "Yield from clean price")
    @PostMapping("/yield")
    public PricingResult yield(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.YIELD)))
            @Valid @RequestBody YieldRequest request) {
        return pricing.fromCleanPrice(request.toRef(), request.cleanPrice());
    }

    @Operation(summary = "Price from a stored curve, with a spread, or solve the z-spread of a market price")
    @PostMapping("/curve")
    public PricingResult curve(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.CURVE_PRICE)))
            @Valid @RequestBody CurvePriceRequest request) {
        if (request.spread() != null && request.cleanPrice() != null) {
            throw new BondForgeException(ErrorCode.INVALID_REQUEST, "give at most one of spread or cleanPrice");
        }
        if (request.cleanPrice() != null) {
            return pricing.fromCleanPrice(request.toRef(), request.cleanPrice());
        }
        double spread = request.spread() == null ? 0 : request.spread().doubleValue();
        return pricing.fromCurve(request.toRef(), spread);
    }

    @Operation(summary = "Price a batch in parallel and store the run. Send Idempotency-Key to make retries safe")
    @PostMapping("/batch")
    public StoredRun batch(
            @RequestHeader(name = "Idempotency-Key", required = false)
            @Size(min = 1, max = BatchRunService.MAX_KEY_LENGTH) @Pattern(regexp = ".*\\S.*") String idempotencyKey,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.BATCH)))
            @Valid @RequestBody BatchRequest request) {
        return runs.price(idempotencyKey, request.toPricingRequests());
    }

    @Operation(summary = "Get a stored batch run")
    @GetMapping("/runs/{runId}")
    public StoredRun run(@PathVariable long runId) {
        return runs.get(runId);
    }
}
