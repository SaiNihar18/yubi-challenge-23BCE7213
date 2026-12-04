package com.bondforge.api.dto;

/**
 * Shared validation patterns for request fields. Size limits on numbers (at most 30 digits each
 * side of the point) stop values like 1e999999999 before they reach any arithmetic.
 */
public final class Inputs {

    /** No control characters. A NUL byte, for example, would be refused by the database. */
    public static final String NO_CONTROL = "[^\\p{Cntrl}]*";
    public static final int DIGITS = 30;
    public static final int MAX_NAME = 64;

    private Inputs() {
    }
}
