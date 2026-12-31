package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.util.Objects;

import com.kerkfleet.aimbientmusic.configuration.ConnectionUrls;

/**
 * Builds hosted {@code v1} URLs from {@code connection.server_url}.
 */
final class HostedUris {

    private HostedUris() {
    }

    static URI accountStatus(URI serverUrl) {
        return resolve(serverUrl, "/v1/account/status");
    }

    static URI generate(URI serverUrl) {
        return resolve(serverUrl, "/v1/generate");
    }

    static URI deviceStart(URI serverUrl) {
        return resolve(serverUrl, "/v1/auth/device/start");
    }

    static URI devicePoll(URI serverUrl) {
        return resolve(serverUrl, "/v1/auth/device/poll");
    }

    static URI tokenRevoke(URI serverUrl) {
        return resolve(serverUrl, "/v1/auth/token/revoke");
    }

    static URI flag(URI serverUrl, String trackId) {
        return resolve(serverUrl, "/v1/tracks/" + trackId + "/flag");
    }

    static URI parseAllowed(String raw) {
        return ConnectionUrls.parse(raw).orElse(null);
    }

    private static URI resolve(URI serverUrl, String path) {
        Objects.requireNonNull(serverUrl, "serverUrl cannot be null");
        String base = serverUrl.toString();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return URI.create(base + path);
    }
}
