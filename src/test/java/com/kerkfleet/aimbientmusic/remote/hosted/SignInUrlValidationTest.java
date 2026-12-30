package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;

/**
 * Sign-in URL checks for {@code /link} and {@code /account} against the configured origin.
 */
class SignInUrlValidationTest {

    private static final URI PRODUCTION = URI.create("https://api.aimbientmusic.com");

    @AfterEach
    void clearLoopbackOverride() {
        HostAllowlist.overrideLoopbackForTests(null);
    }

    @Test
    @DisplayName("Production https /link and /account URLs on the configured origin are accepted")
    void productionUrlsAreAccepted() {
        assertTrue(SignInUrls.parseLink("https://api.aimbientmusic.com/link", PRODUCTION).isPresent());
        assertTrue(SignInUrls.parseLink(
                "https://api.aimbientmusic.com/link?code=BCDF-GHJK", PRODUCTION).isPresent());
        assertTrue(SignInUrls.parseAccount("https://api.aimbientmusic.com/account", PRODUCTION).isPresent());
        assertTrue(SignInUrls.accountPage(PRODUCTION).isPresent());
    }

    @Test
    @DisplayName("http, other hosts, userinfo, wrong path, fragments, and malformed URIs are rejected")
    void unsafeUrlsAreRejected() {
        assertFalse(SignInUrls.parseLink("http://api.aimbientmusic.com/link", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseLink("https://cdn.aimbientmusic.com/link", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseLink("https://evil.example/link", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseLink("https://user@api.aimbientmusic.com/link", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseLink("https://api.aimbientmusic.com/account", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseLink("https://api.aimbientmusic.com/link#frag", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseLink("https://[not-a-host", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseAccount("http://api.aimbientmusic.com/account", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseAccount("https://cdn.aimbientmusic.com/account", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseAccount(
                "https://user@api.aimbientmusic.com/account", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseAccount("https://api.aimbientmusic.com/link", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseAccount(
                "https://api.aimbientmusic.com/account#frag", PRODUCTION).isPresent());
        assertFalse(SignInUrls.parseAccount("not a uri", PRODUCTION).isPresent());
    }

    @Test
    @DisplayName("Loopback http is accepted only while loopback is allowed")
    void loopbackHttpRequiresAllowFlag() {
        URI loopback = URI.create("http://127.0.0.1:9");
        HostAllowlist.overrideLoopbackForTests(Boolean.TRUE);
        assertTrue(SignInUrls.parseLink("http://127.0.0.1:9/link", loopback).isPresent());
        assertTrue(SignInUrls.parseAccount("http://127.0.0.1:9/account", loopback).isPresent());

        HostAllowlist.overrideLoopbackForTests(Boolean.FALSE);
        assertFalse(SignInUrls.parseLink("http://127.0.0.1:9/link", loopback).isPresent());
        assertFalse(SignInUrls.parseAccount("http://127.0.0.1:9/account", loopback).isPresent());
        assertTrue(SignInUrls.parseLink("https://api.aimbientmusic.com/link", PRODUCTION).isPresent());
    }
}
