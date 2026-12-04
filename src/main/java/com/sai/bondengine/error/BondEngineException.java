package com.sai.bondengine.error;

import java.util.Objects;

/**
 * The single exception type for bad input and failed calculations.
 *
 * <p>It carries an {@link ErrorCode} so callers can tell errors apart without parsing text. The
 * message is written for a human and says what was wrong and, where possible, how to fix it.
 *
 * <p>Programming mistakes inside the engine (for example passing dates in the wrong order to a day
 * counter) use the standard {@link IllegalArgumentException} instead, because they are bugs, not
 * bad user input.
 */
public class BondEngineException extends RuntimeException {

    private final ErrorCode code;

    public BondEngineException(ErrorCode code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
    }

    public ErrorCode code() {
        return code;
    }
}
