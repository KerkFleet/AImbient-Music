package com.kerkfleet.aimbientmusic.remote;

import java.util.Arrays;
import java.util.Objects;

/**
 * Decoded HTTP response body with status and optional ETag.
 */
public final class RemoteResponse {

    private final int statusCode;
    private final byte[] body;
    private final String etag;

    /**
     * @param statusCode HTTP status
     * @param body       decoded body, never null
     * @param etag       response ETag, or null
     */
    public RemoteResponse(int statusCode, byte[] body, String etag) {
        this.statusCode = statusCode;
        this.body = body == null ? new byte[0] : Arrays.copyOf(body, body.length);
        this.etag = etag;
    }

    public int statusCode() {
        return statusCode;
    }

    /**
     * Copy of the decoded body.
     *
     * @return body bytes
     */
    public byte[] body() {
        return Arrays.copyOf(body, body.length);
    }

    public String etag() {
        return etag;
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
                && Objects.equals(etag, that.etag);
    }

    @Override
    public int hashCode() {
        return Objects.hash(Integer.valueOf(statusCode), Integer.valueOf(Arrays.hashCode(body)), etag);
    }
}
