package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Production host allowlist, off-allowlist rejection, and loopback test handling.
 */
class HostAllowlistTest {

    @AfterEach
    void clearLoopbackOverride() {
        HostAllowlist.overrideLoopbackForTests(null);
    }

    @Test
    @DisplayName("Production hosts are allowlisted over https")
    void productionHostsAreAllowed() {
        assertTrue(ConnectionUrls.isAllowed(URI.create("https://api.aimbientmusic.com/v1/generate")));
        assertTrue(ConnectionUrls.isAllowed(URI.create("https://cdn.aimbientmusic.com/free-pack/a.ogg")));
        assertTrue(ConnectionUrls.isAllowed(URI.create("https://api.stability.ai/v2beta/audio")));
        assertTrue(ConnectionUrls.isAllowed(URI.create("https://api.openai.com/v1/chat/completions")));
        assertTrue(HostAllowlist.isProductionHost("API.AIMBIENTMUSIC.COM"));
    }

    @Test
    @DisplayName("Off-allowlist hosts, http production URLs, and userinfo URLs are rejected")
    void offAllowlistHostsAreRejected() {
        assertFalse(ConnectionUrls.isAllowed(URI.create("https://evil.example/track.ogg")));
        assertFalse(ConnectionUrls.isAllowed(URI.create("https://api.aimbientmusic.com.evil.example/x")));
        assertFalse(ConnectionUrls.isAllowed(URI.create("http://api.aimbientmusic.com/v1/catalog")));
        assertFalse(ConnectionUrls.isAllowed(URI.create("https://user@cdn.aimbientmusic.com/a.ogg")));
        assertFalse(ConnectionUrls.parse("https://files.example.invalid/a.ogg").isPresent());
    }

    @Test
    @DisplayName("Loopback http is accepted while tests enable it")
    void loopbackIsAcceptedInTests() {
        HostAllowlist.overrideLoopbackForTests(Boolean.TRUE);
        assertTrue(ConnectionUrls.parse("http://127.0.0.1:9/catalog.json").isPresent());
        assertTrue(ConnectionUrls.parse("http://localhost:9/gen.ogg").isPresent());
        assertTrue(HostAllowlist.loopbackAllowed());
    }

    @Test
    @DisplayName("Loopback is rejected when test loopback handling is off")
    void loopbackIsRejectedOutsideTests() {
        HostAllowlist.overrideLoopbackForTests(Boolean.FALSE);
        assertFalse(HostAllowlist.loopbackAllowed());
        assertFalse(ConnectionUrls.parse("http://127.0.0.1:9/catalog.json").isPresent());
        assertFalse(ConnectionUrls.parse("http://localhost/gen.ogg").isPresent());
        assertTrue(ConnectionUrls.parse("https://cdn.aimbientmusic.com/a.ogg").isPresent());
    }
}
