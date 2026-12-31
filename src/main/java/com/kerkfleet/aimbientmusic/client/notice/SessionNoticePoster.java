package com.kerkfleet.aimbientmusic.client.notice;

import java.util.Objects;

import com.kerkfleet.aimbientmusic.domain.models.SessionErrorHub;

/**
 * Posts pending session error notices through a {@link NoticeSink}.
 *
 * Title-screen errors stay pending until the player is in a world.
 */
public final class SessionNoticePoster {

    private SessionNoticePoster() {
    }

    /**
     * Posts each pending session error once.
     *
     * @param hub           game-session error memory
     * @param playerInWorld true when the local player can receive chat
     * @param sink          notice sink, or null to skip posting
     */
    public static void flush(SessionErrorHub hub, boolean playerInWorld, NoticeSink sink) {
        if (hub == null || sink == null) {
            return;
        }
        for (String key : hub.drainPending(playerInWorld)) {
            sink.post(key);
        }
    }

    /**
     * Chat line with the {@code [AImbient]} prefix and no translation args.
     *
     * @param translated localized message body
     * @return prefixed chat line
     */
    public static String prefixed(String translated) {
        String body = translated == null ? "" : translated;
        return SessionErrorHub.CHAT_PREFIX + body;
    }

    /**
     * Sink that records type 8 keys on the shared hub instead of posting chat.
     *
     * @param hub game-session error memory
     * @return sink
     */
    public static NoticeSink existingAlertSink(SessionErrorHub hub) {
        Objects.requireNonNull(hub, "hub cannot be null");
        return hub::markExistingAlert;
    }
}
