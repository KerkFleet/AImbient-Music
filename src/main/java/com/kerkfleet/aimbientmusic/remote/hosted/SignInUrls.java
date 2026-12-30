package com.kerkfleet.aimbientmusic.remote.hosted;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;
import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Validates browser sign-in and account URLs against the configured server origin.
 */
public final class SignInUrls {

    static final String LINK_PATH = "/link";
    static final String ACCOUNT_PATH = "/account";

    private SignInUrls() {
    }

    /**
     * Accepts a verification URL whose origin matches {@code serverUrl} and
     * whose path is {@code /link}.
     *
     * @param raw       candidate URL
     * @param serverUrl configured hosted API origin
     * @return accepted URI, or empty when rejected
     */
    public static Optional<URI> parseLink(String raw, URI serverUrl) {
        return parse(raw, serverUrl, LINK_PATH);
    }

    /**
     * Accepts an account-page URL whose origin matches {@code serverUrl} and
     * whose path is {@code /account}.
     *
     * @param raw       candidate URL
     * @param serverUrl configured hosted API origin
     * @return accepted URI, or empty when rejected
     */
    public static Optional<URI> parseAccount(String raw, URI serverUrl) {
        return parse(raw, serverUrl, ACCOUNT_PATH);
    }

    /**
     * Builds {@code {server origin}/account} when that URL passes validation.
     *
     * @param serverUrl configured hosted API origin
     * @return account page URI, or empty when rejected
     */
    public static Optional<URI> accountPage(URI serverUrl) {
        if (serverUrl == null) {
            return Optional.empty();
        }
        String origin = originOf(serverUrl);
        if (origin == null) {
            return Optional.empty();
        }
        return parseAccount(origin + ACCOUNT_PATH, serverUrl);
    }

    /**
     * True when both verification URLs from a start response are acceptable.
     *
     * @param start     parsed start body
     * @param serverUrl configured hosted API origin
     * @return whether Open Browser and Copy Link may use the URLs
     */
    public static boolean startUrlsValid(DeviceFlowStart start, URI serverUrl) {
        if (start == null || serverUrl == null) {
            return false;
        }
        return parseLink(start.verificationUri(), serverUrl).isPresent()
                && parseLink(start.verificationUriComplete(), serverUrl).isPresent();
    }

    private static Optional<URI> parse(String raw, URI serverUrl, String expectedPath) {
        Objects.requireNonNull(expectedPath, "expectedPath cannot be null");
        if (raw == null || raw.isBlank() || serverUrl == null) {
            return Optional.empty();
        }
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        if (!isAllowed(uri, serverUrl, expectedPath)) {
            return Optional.empty();
        }
        return Optional.of(uri);
    }

    static boolean isAllowed(URI uri, URI serverUrl, String expectedPath) {
        if (uri == null || serverUrl == null || expectedPath == null) {
            return false;
        }
        if (uri.getScheme() == null || uri.getHost() == null || uri.getHost().isBlank()) {
            return false;
        }
        if (uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
            return false;
        }
        if (!expectedPath.equals(uri.getPath())) {
            return false;
        }
        if (!schemeAllowed(uri)) {
            return false;
        }
        return sameOrigin(uri, serverUrl);
    }

    private static boolean schemeAllowed(URI uri) {
        String scheme = AsciiText.lower(uri.getScheme());
        String host = uri.getHost();
        if (HostAllowlist.isLoopbackHost(host)) {
            if (!HostAllowlist.loopbackAllowed()) {
                return false;
            }
            return "https".equals(scheme) || "http".equals(scheme);
        }
        return "https".equals(scheme);
    }

    private static boolean sameOrigin(URI left, URI right) {
        if (left.getScheme() == null || right.getScheme() == null
                || left.getHost() == null || right.getHost() == null) {
            return false;
        }
        if (!AsciiText.lower(left.getScheme()).equals(AsciiText.lower(right.getScheme()))) {
            return false;
        }
        if (!AsciiText.lower(left.getHost()).equals(AsciiText.lower(right.getHost()))) {
            return false;
        }
        return effectivePort(left) == effectivePort(right);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        String scheme = uri.getScheme() == null ? "" : AsciiText.lower(uri.getScheme());
        if ("https".equals(scheme)) {
            return 443;
        }
        if ("http".equals(scheme)) {
            return 80;
        }
        return -1;
    }

    private static String originOf(URI serverUrl) {
        if (serverUrl.getScheme() == null || serverUrl.getHost() == null) {
            return null;
        }
        StringBuilder origin = new StringBuilder();
        origin.append(serverUrl.getScheme()).append("://").append(serverUrl.getHost());
        if (serverUrl.getPort() >= 0) {
            origin.append(':').append(serverUrl.getPort());
        }
        return origin.toString();
    }
}
