package com.kerkfleet.aimbientmusic.client.notice;

/**
 * Posts exactly one client notice when the BYOK hourly cap or the
 * consecutive-failure breaker trips. Later observations of the same trip
 * post nothing. When a flag clears, a later trip can post again.
 */
public final class ByokPauseNotice {

    /** Chat key for the rolling-hour BYOK generation cap. */
    public static final String HOURLY_CAP_KEY = "aimbientmusic.notice.byokHourlyCap";

    /** Chat key for the consecutive-failure BYOK pause. */
    public static final String PAUSED_KEY = "aimbientmusic.notice.byokPaused";

    private boolean hourlyCapNotified;
    private boolean pausedNotified;

    /**
     * Observes the current cap and pause flags and posts at most one notice
     * per trip.
     *
     * @param hourlyCapped      true when another BYOK request now would be refused
     * @param generationPaused  true when BYOK is paused for the rest of the session
     * @param sink              notice sink, or null to skip posting
     */
    public void observe(boolean hourlyCapped, boolean generationPaused, NoticeSink sink) {
        if (!hourlyCapped) {
            hourlyCapNotified = false;
        } else if (!hourlyCapNotified) {
            post(sink, HOURLY_CAP_KEY);
            hourlyCapNotified = true;
        }
        if (!generationPaused) {
            pausedNotified = false;
        } else if (!pausedNotified) {
            post(sink, PAUSED_KEY);
            pausedNotified = true;
        }
    }

    /**
     * Clears trip memory so a new world session can post one notice again.
     */
    public void reset() {
        hourlyCapNotified = false;
        pausedNotified = false;
    }

    private static void post(NoticeSink sink, String langKey) {
        if (sink != null) {
            sink.post(langKey);
        }
    }
}
