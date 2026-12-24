package com.kerkfleet.aimbientmusic.client.notice;

/**
 * Posts exactly one client notice when Hosted mode still needs Free Music
 * Pack download consent. Later observations of the same pending choice post
 * nothing.
 */
public final class FreePackConsentNotice {

    /** Chat key for the first-run Free Music Pack download notice. */
    public static final String NOTICE_KEY = "aimbientmusic.notice.freePackConsent";

    private boolean notified;

    /**
     * Observes whether consent is still pending and posts at most one notice.
     *
     * @param pending true while Hosted mode is waiting for consent
     * @param sink    notice sink, or null to skip posting
     */
    public void observe(boolean pending, NoticeSink sink) {
        if (!pending) {
            notified = false;
            return;
        }
        if (notified) {
            return;
        }
        if (sink != null) {
            sink.post(NOTICE_KEY);
        }
        notified = true;
    }

    /**
     * Clears notice memory so a new world session can post one notice again.
     */
    public void reset() {
        notified = false;
    }
}
