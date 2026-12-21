package com.kerkfleet.aimbientmusic.remote;

import java.time.Duration;

/**
 * Timeouts and size caps for remote HTTP.
 */
public final class RemoteLimits {

    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    public static final Duration GENERATION_TIMEOUT = Duration.ofSeconds(120);
    public static final Duration LLM_TIMEOUT = Duration.ofSeconds(5);

    public static final int CATALOG_JSON_MAX_BYTES = 5 * 1024 * 1024;
    public static final int AUDIO_MAX_BYTES = 100 * 1024 * 1024;
    public static final int LLM_JSON_MAX_BYTES = 64 * 1024;

    public static final int EXECUTOR_THREADS = 2;
    public static final int EXECUTOR_QUEUE_CAPACITY = 32;

    private RemoteLimits() {
    }

    /**
     * Request timeout for catalog/account/download versus generation.
     *
     * @param generationCall true for generation calls
     * @return timeout duration
     */
    public static Duration requestTimeout(boolean generationCall) {
        return generationCall ? GENERATION_TIMEOUT : REQUEST_TIMEOUT;
    }
}
