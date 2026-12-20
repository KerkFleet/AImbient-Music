package com.kerkfleet.aimbientmusic.contract.v1;

/**
 * Thrown when a {@code v1} payload cannot be used by the client codec.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class ContractParseException extends IllegalArgumentException {

    /**
     * Creates an exception with a client-safe message.
     *
     * @param message reason the payload was rejected
     */
    public ContractParseException(String message) {
        super(message);
    }

    /**
     * Creates an exception that wraps a lower-level parse failure.
     *
     * @param message reason the payload was rejected
     * @param cause original failure
     */
    public ContractParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
