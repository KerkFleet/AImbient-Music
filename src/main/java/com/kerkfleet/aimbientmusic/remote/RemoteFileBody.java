package com.kerkfleet.aimbientmusic.remote;

import java.nio.file.Path;
import java.util.Objects;

/**
 * HTTP response whose decoded body was streamed to a file.
 */
public final class RemoteFileBody {

    private final int statusCode;
    private final Path file;
    private final String sha256;
    private final long bytes;
    private final String etag;
    private final String retryAfter;

    /**
     * @param statusCode HTTP status
     * @param file       decoded body file
     * @param sha256     hex digest of the decoded bytes
     * @param bytes      decoded size
     * @param etag       response ETag, or null
     * @param retryAfter {@code Retry-After} header, or null
     */
    public RemoteFileBody(
            int statusCode,
            Path file,
            String sha256,
            long bytes,
            String etag,
            String retryAfter) {
        this.statusCode = statusCode;
        this.file = Objects.requireNonNull(file, "file cannot be null");
        this.sha256 = sha256;
        this.bytes = bytes;
        this.etag = etag;
        this.retryAfter = retryAfter;
    }

    public int statusCode() {
        return statusCode;
    }

    public Path file() {
        return file;
    }

    public String sha256() {
        return sha256;
    }

    public long bytes() {
        return bytes;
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
}
