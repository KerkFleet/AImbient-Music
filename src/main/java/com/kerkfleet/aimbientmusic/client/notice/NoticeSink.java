package com.kerkfleet.aimbientmusic.client.notice;

/**
 * Posts one player-facing notice. Tests record keys; the client posts chat.
 */
@FunctionalInterface
public interface NoticeSink {

    /**
     * Posts the notice identified by {@code langKey}.
     *
     * @param langKey translation key
     */
    void post(String langKey);
}
