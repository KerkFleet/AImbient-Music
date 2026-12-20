package com.kerkfleet.aimbientmusic.contract.v1;

/**
 * Catalog entry storage tier. Separate from the account {@code FREE} /
 * {@code LIBRARY_PASS} tier.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public enum CatalogTier {

    /** Persistent free-pack cache. */
    FREE_PACK("free_pack"),

    /** Session-only Library Pass cache. */
    LIBRARY_PASS("library_pass");

    private final String wireValue;

    CatalogTier(String wireValue) {
        this.wireValue = wireValue;
    }

    /**
     * Returns the {@code snake_case} JSON value.
     *
     * @return wire value
     */
    public String wireValue() {
        return wireValue;
    }
}
