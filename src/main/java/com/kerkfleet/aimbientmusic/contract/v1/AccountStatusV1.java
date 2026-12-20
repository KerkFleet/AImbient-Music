package com.kerkfleet.aimbientmusic.contract.v1;

/**
 * Hosted account status payload.
 *
 * {@code creditsRemaining} and {@code catalogUrl} may be {@code null}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record AccountStatusV1(
        int schemaVersion,
        AccountTier tier,
        boolean generationAllowed,
        Integer creditsRemaining,
        String catalogUrl) {
}
