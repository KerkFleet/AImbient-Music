package com.kerkfleet.aimbientmusic.client.notice;

/**
 * Posts exactly one client notice when Hosted generation is refused by the
 * rate limit or the monthly spend cap. Later observations of the same trip
 * post nothing. When a flag clears, a later trip can post again.
 */
public final class HostedLimitNotice {

    /** Chat key for a Hosted generate {@code 429 rate_limited} trip. */
    public static final String RATE_LIMITED_KEY = "aimbientmusic.notice.hostedRateLimited";

    /** Chat key for a Hosted generate {@code 402 spend_cap_reached} trip. */
    public static final String SPEND_CAP_KEY = "aimbientmusic.notice.hostedSpendCap";

    private boolean rateLimitedNotified;
    private boolean spendCapNotified;

    /**
     * Observes the current Hosted limit flags and posts at most one notice
     * per trip.
     *
     * @param rateLimited     true while Hosted {@code Retry-After} is active
     * @param spendCapReached true while Hosted generation is spend-capped
     * @param sink            notice sink, or null to skip posting
     */
    public void observe(boolean rateLimited, boolean spendCapReached, NoticeSink sink) {
        if (!rateLimited) {
            rateLimitedNotified = false;
        } else if (!rateLimitedNotified) {
            post(sink, RATE_LIMITED_KEY);
            rateLimitedNotified = true;
        }
        if (!spendCapReached) {
            spendCapNotified = false;
        } else if (!spendCapNotified) {
            post(sink, SPEND_CAP_KEY);
            spendCapNotified = true;
        }
    }

    /**
     * Clears trip memory so a new world session can post one notice again.
     */
    public void reset() {
        rateLimitedNotified = false;
        spendCapNotified = false;
    }

    private static void post(NoticeSink sink, String langKey) {
        if (sink != null) {
            sink.post(langKey);
        }
    }
}
