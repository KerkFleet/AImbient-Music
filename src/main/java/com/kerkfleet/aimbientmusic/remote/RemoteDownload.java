package com.kerkfleet.aimbientmusic.remote;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Result of a verified download written through a {@code .part} file.
 */
public final class RemoteDownload {

    private final Path file;
    private final String sha256;
    private final long bytes;

    /**
     * @param file   final destination
     * @param sha256 hex digest of the written bytes
     * @param bytes  decoded size
     */
    public RemoteDownload(Path file, String sha256, long bytes) {
        this.file = Objects.requireNonNull(file, "file cannot be null");
        this.sha256 = sha256;
        this.bytes = bytes;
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
}
