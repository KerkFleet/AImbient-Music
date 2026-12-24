package com.kerkfleet.aimbientmusic.configuration;

import java.net.URI;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Accepts {@code https} URLs on the hardcoded production allowlist, plus
 * loopback {@code http} or {@code https} only when unit tests enable it.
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
     * True when the URI is https on an allowlisted production host, or a
     * loopback URL while unit tests allow loopback.
     *
     * @param uri candidate URI
     * @return whether remote calls may use this URI
     */
    public static boolean isAllowed(URI uri) {
        if (uri == null || uri.getScheme() == null || uri.getHost() == null || uri.getHost().isBlank()) {
            return false;
        }
        if (uri.getRawUserInfo() != null) {
            return false;
        }
        String host = uri.getHost();
        if (!HostAllowlist.isAllowedHost(host)) {
            return false;
        }
        String scheme = AsciiText.lower(uri.getScheme());
        if (HostAllowlist.isProductionHost(host)) {
            return "https".equals(scheme);
        }
        return "https".equals(scheme) || "http".equals(scheme);
    }
}
