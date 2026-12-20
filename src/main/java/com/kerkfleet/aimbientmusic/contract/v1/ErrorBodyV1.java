package com.kerkfleet.aimbientmusic.contract.v1;

/**
 * Structured {@code v1} error body.
 *
 * Unknown {@code error} codes are preserved so later HTTP handling can map
 * them without dropping the payload.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record ErrorBodyV1(int schemaVersion, String error, String message) {

    /**
     * Replaces a null message with an empty string.
     */
    public ErrorBodyV1 {
        message = message == null ? "" : message;
    }
}
