package com.kerkfleet.aimbientmusic.remote.hosted;

import com.kerkfleet.aimbientmusic.contract.v1.AccountStatusV1;
import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;

/**
 * In-memory hosted account view used for catalog choice and generation clamp.
 *
 * {@code creditsRemaining} stays {@code null} when the contract omitted a count.
 */
public record HostedAccountSnapshot(
        boolean authenticated,
        boolean tokenInvalid,
        AccountTier tier,
        boolean generationAllowed,
        Integer creditsRemaining,
        String catalogUrl,
        String statusLine,
        boolean paymentRequired) {

    /**
     * Free Music Pack snapshot used when no token is present.
     *
     * @return unauthenticated free snapshot
     */
    public static HostedAccountSnapshot unauthenticated() {
        return new HostedAccountSnapshot(
                false, false, AccountTier.FREE, false, null, null, "", false);
    }

    /**
     * Snapshot after {@code 401} on account status or generate.
     *
     * @return free snapshot with the invalid-token status line
     */
    public static HostedAccountSnapshot invalidToken() {
        return new HostedAccountSnapshot(
                false,
                true,
                AccountTier.FREE,
                false,
                null,
                null,
                "account token invalid",
                false);
    }

    /**
     * Builds a snapshot from a parsed account-status payload.
     *
     * @param status parsed status
     * @return snapshot
     */
    public static HostedAccountSnapshot fromStatus(AccountStatusV1 status) {
        AccountTier tier = status.tier() == null ? AccountTier.FREE : status.tier();
        String catalogUrl = tier == AccountTier.LIBRARY_PASS ? status.catalogUrl() : null;
        return new HostedAccountSnapshot(
                true,
                false,
                tier,
                status.generationAllowed(),
                status.creditsRemaining(),
                catalogUrl,
                "",
                false);
    }

    /**
     * Copy marked as free after a generate {@code 401}.
     *
     * @return invalid-token snapshot
     */
    public HostedAccountSnapshot asInvalidToken() {
        return invalidToken();
    }

    /**
     * Copy after {@code 402}. Generation stays clamped until a later status refresh.
     *
     * @param statusLine player-facing status
     * @return clamped snapshot
     */
    public HostedAccountSnapshot afterPaymentRequired(String statusLine) {
        return new HostedAccountSnapshot(
                authenticated,
                tokenInvalid,
                tier,
                false,
                creditsRemaining,
                catalogUrl,
                statusLine == null ? "" : statusLine,
                true);
    }

    /**
     * Copy with an updated remaining-credit count from a generate response.
     *
     * @param remaining credits remaining, may be null
     * @return snapshot
     */
    public HostedAccountSnapshot withCreditsRemaining(Integer remaining) {
        return new HostedAccountSnapshot(
                authenticated,
                tokenInvalid,
                tier,
                generationAllowed,
                remaining,
                catalogUrl,
                statusLine,
                paymentRequired);
    }

    /**
     * True when Library Pass should use the signed {@code catalog_url}.
     *
     * @return whether a Library Pass catalog URL is present
     */
    public boolean usesLibraryPassCatalog() {
        return authenticated
                && !tokenInvalid
                && tier == AccountTier.LIBRARY_PASS
                && catalogUrl != null
                && !catalogUrl.isBlank();
    }
}
