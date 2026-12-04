package com.bondforge.api;

/** One invalid field in a request, listed in the error response. */
public record FieldProblem(String field, String message) {
}
