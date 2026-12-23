package com.kerkfleet.aimbientmusic.remote;

import java.util.Arrays;
import java.util.Objects;

/**
 * Decoded HTTP response body with status and optional ETag.
 *
 * The response keeps the decoded body array and {@link #body()} returns that
 * same array. Callers must not modify it. Large audio responses are not copied
 * again, so a WAV under the audio size cap can be saved without extra heap
 * copies.
 */
public final class RemoteResponse {

    private final int statusCode;
    private final byte[] body;
    private final String etag;
    private final String retryAfter;

    /**
     * @param statusCode HTTP status
     * @param body       decoded body, never null
     * @param etag       response ETag, or null
     */
    public RemoteResponse(int statusCode, byte[] body, String etag) {
        this(statusCode, body, etag, null);
    }

    /**
     * @param statusCode HTTP status
     * @param body       decoded body, never null
     * @param etag       response ETag, or null
     * @param retryAfter {@code Retry-After} header, or null
     */
    public RemoteResponse(int statusCode, byte[] body, String etag, String retryAfter) {
        this.statusCode = statusCode;
        this.body = body == null ? new byte[0] : body;
        this.etag = etag;
        this.retryAfter = retryAfter;
    }

    public int statusCode() {
        return statusCode;
    }

    /**
     * Decoded body. The returned array is the response body and must not be
     * modified.
     *
     * @return body bytes
     */
    public byte[] body() {
        return body;
    }

    public String etag() {
        return etag;
    }

    /**
     * {@code Retry-After} header value, or null when the response omitted it.
     *
     * @return Retry-After header
     */
    public String retryAfter() {
        return retryAfter;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RemoteResponse that)) {
            return false;
        }
        return statusCode == that.statusCode
                && Arrays.equals(body, that.body)
                && Objects.equals(etag, that.etag)
                && Objects.equals(retryAfter, that.retryAfter);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                Integer.valueOf(statusCode),
                Integer.valueOf(Arrays.hashCode(body)),
                etag,
                retryAfter);
    }
}
