package com.bondforge.api;

import com.bondforge.api.dto.BondDto;
import com.bondforge.api.dto.CashflowResponse;
import com.bondforge.api.dto.Inputs;
import com.bondforge.domain.BondTerms;
import com.bondforge.persistence.StoredResult;
import com.bondforge.service.BatchRunService;
import com.bondforge.service.BondRef;
import com.bondforge.service.BondService;
import com.bondforge.service.SinglePricingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Stored bonds: terms, cash flows and pricing history. */
@RestController
@RequestMapping("/api/v1/bonds")
@Tag(name = "Bonds")
public class BondController {

    private final BondService bonds;
    private final SinglePricingService pricing;
    private final BatchRunService runs;

    public BondController(BondService bonds, SinglePricingService pricing, BatchRunService runs) {
        this.bonds = bonds;
        this.pricing = pricing;
        this.runs = runs;
    }

    /** 201 for a new bond, 200 if exactly these terms were already stored, 409 if they differ. */
    @Operation(summary = "Store bond terms")
    @PostMapping
    public ResponseEntity<BondDto> create(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.BOND)))
            @Valid @RequestBody BondDto request) {
        BondTerms terms = request.toTerms();
        if (bonds.save(terms)) {
            return ResponseEntity.created(URI.create("/api/v1/bonds/" + encode(terms.bondId())))
                    .body(BondDto.from(terms));
        }
        return ResponseEntity.ok(BondDto.from(terms));
    }

    @Operation(summary = "Get bond terms")
    @GetMapping("/{bondId}")
    public BondDto get(@PathVariable @Size(max = BondTerms.MAX_BOND_ID_LENGTH) String bondId) {
        return BondDto.from(bonds.get(bondId));
    }

    @Operation(summary = "List bonds")
    @GetMapping
    public List<BondDto> list(@RequestParam(defaultValue = "50") @Min(1) @Max(BondService.MAX_LIST_LIMIT) int limit) {
        return bonds.list(limit).stream().map(BondDto::from).toList();
    }

    @Operation(summary = "Cash flow schedule, with remaining payments when a trade date is given")
    @GetMapping("/{bondId}/cashflows")
    public CashflowResponse cashflows(@PathVariable @Size(max = BondTerms.MAX_BOND_ID_LENGTH) String bondId,
            @RequestParam(required = false) LocalDate tradeDate) {
        if (tradeDate == null) {
            return CashflowResponse.of(pricing.scheduleOf(bondId), null);
        }
        var prepared = pricing.prepare(new BondRef(bondId, null, tradeDate, null, null));
        return CashflowResponse.of(prepared.schedule(), prepared.settlement());
    }

    @Operation(summary = "Stored batch results for a bond, newest first")
    @GetMapping("/{bondId}/pricing-history")
    public List<StoredResult> history(@PathVariable @Size(max = Inputs.MAX_NAME) String bondId,
            @RequestParam(defaultValue = "50") @Min(1) @Max(BatchRunService.MAX_HISTORY_LIMIT) int limit) {
        return runs.history(bondId, limit);
    }

    private static String encode(String bondId) {
        return org.springframework.web.util.UriUtils.encodePathSegment(bondId, java.nio.charset.StandardCharsets.UTF_8);
    }
}
