package com.bondforge.api;

import com.bondforge.error.BondForgeException;
import com.bondforge.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import java.time.DateTimeException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every error into an RFC 7807 problem response with {@code code}, {@code title},
 * {@code detail} and a list of field {@code errors}. Internal details (SQL, stack traces) are
 * logged, never sent to the caller.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** The status for each error code. No default branch: a new code must be mapped here. */
    static HttpStatus statusOf(ErrorCode code) {
        return switch (code) {
            case INVALID_BOND_TERMS, INVALID_SETTLEMENT, INVALID_PRICE, INVALID_DEMAND_DATA, INVALID_INPUT_FILE,
                    BATCH_TOO_LARGE, INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
            case YIELD_OUT_OF_RANGE, SOLVER_DID_NOT_CONVERGE, STALE_CURVE, INVALID_CURVE ->
                    HttpStatus.UNPROCESSABLE_ENTITY;
            case BATCH_TIMED_OUT, DATABASE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    @ExceptionHandler(BondForgeException.class)
    ProblemDetail engineError(BondForgeException e) {
        return problem(statusOf(e.code()), e.code(), e.getMessage(), List.of());
    }

    @ExceptionHandler(DateTimeException.class)
    ProblemDetail dateError(DateTimeException e) {
        return problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, "a date is out of range", List.of());
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, TransientDataAccessException.class,
            CannotCreateTransactionException.class})
    ProblemDetail databaseError(RuntimeException e) {
        LOG.error("Database unavailable", e);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.DATABASE_UNAVAILABLE,
                "the database is not available", List.of());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception e) {
        LOG.error("Unexpected error", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                "an unexpected error occurred", List.of());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = e.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .toList();
        return validationResponse(errors);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldProblem(
                                fieldName(error, result.getMethodParameter().getParameterName()),
                                error.getDefaultMessage())))
                .toList();
        return validationResponse(errors);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST,
                readableMessage(e.getCause()), List.of());
        return ResponseEntity.badRequest().body(body);
    }

    /** Adds our code to the framework's own errors (unknown path, wrong method, and so on). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail detail) {
            ErrorCode code = status.value() == 404 ? ErrorCode.NOT_FOUND
                    : status.is4xxClientError() ? ErrorCode.INVALID_REQUEST : ErrorCode.INTERNAL_ERROR;
            detail.setProperty("code", code.name());
            detail.setProperty("errors", List.of());
        }
        return response;
    }

    private static ResponseEntity<Object> validationResponse(List<FieldProblem> errors) {
        String detail = errors.stream().map(p -> p.field() + " " + p.message()).collect(Collectors.joining("; "));
        return ResponseEntity.badRequest()
                .body(problem(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, detail, errors));
    }

    private static String fieldName(MessageSourceResolvable error, String parameter) {
        return error instanceof FieldError field ? field.getField() : parameter;
    }

    private static String readableMessage(Throwable cause) {
        if (cause instanceof UnrecognizedPropertyException unknown) {
            return "unknown field " + path(unknown);
        }
        if (cause instanceof InvalidFormatException invalid) {
            String allowed = invalid.getTargetType().isEnum()
                    ? ", allowed values are " + Arrays.toString(invalid.getTargetType().getEnumConstants()) : "";
            return "field " + path(invalid) + " has an invalid value" + allowed;
        }
        if (cause instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            return "field " + path(mapping) + " has the wrong type";
        }
        return "the request body is missing or is not valid JSON";
    }

    private static String path(JsonMappingException e) {
        return e.getPath().stream()
                .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : "[" + ref.getIndex() + "]")
                .collect(Collectors.joining("."));
    }

    private static ProblemDetail problem(HttpStatus status, ErrorCode code, String detail, List<FieldProblem> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code.name());
        problem.setProperty("errors", errors);
        return problem;
    }
}
