package com.kerkfleet.aimbientmusic.remote.stability;

import java.net.URI;

/**
 * Stability text-to-audio endpoint helpers.
 */
public final class StabilityUris {

    /** Production Stability Stable Audio 2 text-to-audio path. */
    public static final String TEXT_TO_AUDIO_PATH = "/v2beta/audio/stable-audio-2/text-to-audio";

    /** Production Stability API origin used when YAML has no override. */
    public static final URI PRODUCTION_ORIGIN = URI.create("https://api.stability.ai");

    private StabilityUris() {
    }

    /**
     * Resolves the text-to-audio URI against {@code baseUrl}.
     *
     * @param baseUrl Stability API origin, or a full text-to-audio URL
     * @return request URI
     */
    public static URI textToAudio(URI baseUrl) {
        if (baseUrl == null) {
            throw new IllegalArgumentException("baseUrl cannot be null");
        }
        String raw = baseUrl.toString();
        if (raw.endsWith(TEXT_TO_AUDIO_PATH)) {
            return baseUrl;
        }
        String trimmed = raw.endsWith("/") ? raw.substring(0, raw.length() - 1) : raw;
        return URI.create(trimmed + TEXT_TO_AUDIO_PATH);
    }
}
