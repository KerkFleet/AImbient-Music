package com.kerkfleet.aimbientmusic.remote.stability;

import java.net.URI;

import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;

/**
 * Stability text-to-audio endpoint helpers.
 */
public final class StabilityUris {

    /** Stable Audio 2.5 text-to-audio path. The response body is the WAV. */
    public static final String TEXT_TO_AUDIO_PATH = "/v2beta/audio/stable-audio-2/text-to-audio";

    /** Default Stable Audio 3 text-to-audio path. The response is a generation id. */
    public static final String STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH = "/v2beta/audio/stable-audio/text-to-audio";

    /** Prefix for {@code GET /v2beta/audio/results/{id}}. */
    public static final String AUDIO_RESULTS_PREFIX = "/v2beta/audio/results/";

    /** Default BYOK model. Generation starts with HTTP 202, then the client polls. */
    public static final String MODEL_STABLE_AUDIO_3 = "stable-audio-3";

    /** Optional BYOK model. The text-to-audio call returns WAV bytes directly. */
    public static final String MODEL_STABLE_AUDIO_2_5 = "stable-audio-2.5";

    /** Production Stability API origin. */
    public static final URI PRODUCTION_ORIGIN = HostAllowlist.DEFAULT_STABILITY_ORIGIN;

    private StabilityUris() {
    }

    /**
     * Resolves the Stable Audio 2.5 text-to-audio URI against {@code baseUrl}.
     *
     * @param baseUrl Stability API origin, or a full text-to-audio URL
     * @return request URI
     */
    public static URI textToAudio(URI baseUrl) {
        return textToAudio(baseUrl, MODEL_STABLE_AUDIO_2_5);
    }

    /**
     * Resolves the text-to-audio URI for {@code model}.
     *
     * {@link #MODEL_STABLE_AUDIO_2_5} uses the synchronous Stable Audio 2 path.
     * Every other model, including the default, uses the Stable Audio 3 path.
     *
     * @param baseUrl Stability API origin, or a full text-to-audio URL
     * @param model   configured model id
     * @return request URI
     */
    public static URI textToAudio(URI baseUrl, String model) {
        if (baseUrl == null) {
            throw new IllegalArgumentException("baseUrl cannot be null");
        }
        String path = MODEL_STABLE_AUDIO_2_5.equals(model)
                ? TEXT_TO_AUDIO_PATH
                : STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH;
        String raw = baseUrl.toString();
        if (raw.endsWith(path)) {
            return baseUrl;
        }
        return URI.create(origin(baseUrl) + path);
    }

    /**
     * Poll URI for one Stable Audio 3 generation id.
     *
     * @param baseUrl      Stability API origin, or a full text-to-audio URL
     * @param generationId id from the HTTP 202 body
     * @return result URI
     */
    public static URI audioResult(URI baseUrl, String generationId) {
        if (baseUrl == null) {
            throw new IllegalArgumentException("baseUrl cannot be null");
        }
        if (generationId == null || generationId.isBlank()) {
            throw new IllegalArgumentException("generationId cannot be blank");
        }
        return URI.create(origin(baseUrl) + AUDIO_RESULTS_PREFIX + generationId);
    }

    private static String origin(URI baseUrl) {
        String raw = stripTrailingSlash(baseUrl.toString());
        raw = stripSuffix(raw, TEXT_TO_AUDIO_PATH);
        raw = stripSuffix(raw, STABLE_AUDIO_3_TEXT_TO_AUDIO_PATH);
        return stripTrailingSlash(raw);
    }

    private static String stripSuffix(String value, String suffix) {
        if (value.endsWith(suffix)) {
            return value.substring(0, value.length() - suffix.length());
        }
        return value;
    }

    private static String stripTrailingSlash(String value) {
        if (value.endsWith("/")) {
            return value.substring(0, value.length() - 1);
        }
        return value;
    }
}
