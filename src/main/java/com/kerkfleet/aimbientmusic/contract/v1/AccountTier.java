package com.kerkfleet.aimbientmusic.contract.v1;

/**
 * Hosted account tier from {@code GET /v1/account/status}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum AccountTier {

    /** Unauthenticated or free account. */
    FREE("FREE"),

    /** Paid Library Pass account. */
    LIBRARY_PASS("LIBRARY_PASS");

    private final String wireValue;

    AccountTier(String wireValue) {
        this.wireValue = wireValue;
    }

    /**
     * Returns the JSON value.
     *
     * @return wire value
     */
    public String wireValue() {
        return wireValue;
    }
}
