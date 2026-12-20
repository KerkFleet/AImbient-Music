package com.kerkfleet.aimbientmusic.configuration;

import java.net.URI;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Accepts {@code https} URLs, plus {@code http} only for loopback test hosts.
 */
public final class ConnectionUrls {

    private ConnectionUrls() {
    }

    /**
     * Parses a connection URL. Blank values are treated as unset.
     *
     * @param raw configured URL
     * @return accepted URI, or empty when unset or rejected
     */
    public static Optional<URI> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        if (!isAllowed(uri)) {
            return Optional.empty();
        }
        return Optional.of(uri);
    }

    /**
     * True when the URI is https, or http to localhost / 127.0.0.1.
     *
     * @param uri candidate URI
     * @return whether remote calls may use this URI
     */
    public static boolean isAllowed(URI uri) {
        if (uri == null || uri.getScheme() == null || uri.getHost() == null || uri.getHost().isBlank()) {
            return false;
        }
        String scheme = AsciiText.lower(uri.getScheme());
        if ("https".equals(scheme)) {
            return true;
        }
        if (!"http".equals(scheme)) {
            return false;
        }
        String host = AsciiText.lower(uri.getHost());
        return "127.0.0.1".equals(host) || "localhost".equals(host);
    }
}
