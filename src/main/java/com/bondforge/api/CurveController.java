package com.bondforge.api;

import com.bondforge.api.dto.CurveDto;
import com.bondforge.curve.YieldCurve;
import com.bondforge.service.CurveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Zero curves. */
@RestController
@RequestMapping("/api/v1/curves")
@Tag(name = "Curves")
public class CurveController {

    private final CurveService curves;

    public CurveController(CurveService curves) {
        this.curves = curves;
    }

    /** 201 for a new curve, 200 if exactly this curve was already stored, 409 if it differs. */
    @Operation(summary = "Store a zero curve")
    @PostMapping
    public ResponseEntity<CurveDto> create(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(
                    examples = @ExampleObject(ApiExamples.CURVE)))
            @Valid @RequestBody CurveDto request) {
        YieldCurve curve = request.toCurve();
        HttpStatus status = curves.save(curve) ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(CurveDto.from(curve));
    }

    @Operation(summary = "Get a curve: the given date, or the latest")
    @GetMapping("/{name}")
    public CurveDto get(@PathVariable @Size(max = 32) String name,
            @RequestParam(required = false) LocalDate date) {
        return CurveDto.from(curves.get(name, date));
    }
}
