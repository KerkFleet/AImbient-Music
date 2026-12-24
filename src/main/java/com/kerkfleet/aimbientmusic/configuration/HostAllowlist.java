package com.kerkfleet.aimbientmusic.configuration;

import java.net.URI;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Hardcoded production hosts and default remote endpoints.
 *
 * Loopback hosts are accepted only when {@value #LOOPBACK_PROPERTY} is
 * {@code true}. Unit tests set that property. Production builds leave it unset.
 */
public final class HostAllowlist {

    /** Hosted API host. */
    public static final String API_HOST = "api.aimbientmusic.com";

    /** Signed download and Free Music Pack catalog host. */
    public static final String CDN_HOST = "cdn.aimbientmusic.com";

    /** BYOK Stability API host. */
    public static final String STABILITY_HOST = "api.stability.ai";

    /** BYOK LLM chat-completions host. */
    public static final String OPENAI_HOST = "api.openai.com";

    /** Default hosted API origin. */
    public static final URI DEFAULT_SERVER_URL = URI.create("https://api.aimbientmusic.com");

    /** Default Free Music Pack catalog URL. */
    public static final URI DEFAULT_FREE_PACK_CATALOG_URL =
            URI.create("https://cdn.aimbientmusic.com/free-pack/catalog.json");

    /** Default BYOK LLM chat-completions URL. */
    public static final URI DEFAULT_LLM_BASE_URL =
            URI.create("https://api.openai.com/v1/chat/completions");

    /** Default BYOK Stability API origin. */
    public static final URI DEFAULT_STABILITY_ORIGIN = URI.create("https://api.stability.ai");

    /** System property that permits loopback hosts in unit tests. */
    public static final String LOOPBACK_PROPERTY = "aimbientmusic.allowLoopback";

    private static final ThreadLocal<Boolean> LOOPBACK_OVERRIDE = new ThreadLocal<>();

    private HostAllowlist() {
    }

    /**
     * True when {@code host} is one of the four production hosts.
     *
     * @param host URI host, or null
     * @return whether the host is a hardcoded production host
     */
    public static boolean isProductionHost(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String folded = AsciiText.lower(host);
        return API_HOST.equals(folded)
                || CDN_HOST.equals(folded)
                || STABILITY_HOST.equals(folded)
                || OPENAI_HOST.equals(folded);
    }

    /**
     * True when {@code host} is a loopback name or address.
     *
     * @param host URI host, or null
     * @return whether the host is loopback
     */
    public static boolean isLoopbackHost(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String folded = AsciiText.lower(host);
        return "127.0.0.1".equals(folded)
                || "localhost".equals(folded)
                || "::1".equals(folded)
                || "[::1]".equals(folded);
    }

    /**
     * True when unit tests have enabled loopback hosts.
     *
     * @return whether loopback is allowed
     */
    public static boolean loopbackAllowed() {
        Boolean override = LOOPBACK_OVERRIDE.get();
        if (override != null) {
            return override.booleanValue();
        }
        return Boolean.parseBoolean(System.getProperty(LOOPBACK_PROPERTY, "false"));
    }

    /**
     * True when {@code host} may be contacted.
     *
     * Production hosts are always allowed. Loopback is allowed only in tests.
     *
     * @param host URI host, or null
     * @return whether remote calls may use this host
     */
    public static boolean isAllowedHost(String host) {
        if (isProductionHost(host)) {
            return true;
        }
        return loopbackAllowed() && isLoopbackHost(host);
    }

    /**
     * Overrides loopback handling for one test thread. Pass {@code null} to
     * clear the override.
     *
     * @param allowed {@code true} to allow loopback, {@code false} to reject it,
     *                or {@code null} to use the system property
     */
    public static void overrideLoopbackForTests(Boolean allowed) {
        if (allowed == null) {
            LOOPBACK_OVERRIDE.remove();
        } else {
            LOOPBACK_OVERRIDE.set(allowed);
        }
    }
}
