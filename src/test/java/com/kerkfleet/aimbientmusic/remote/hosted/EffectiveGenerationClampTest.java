package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.library.LocalTrackLibrary;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-12: in-memory Generation Frequency clamp that does not rewrite YAML.
 */
class EffectiveGenerationClampTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Unauthenticated, free, disallowed, zero credits, and 402 clamp to 0% without rewriting YAML")
    void clampDoesNotRewriteSavedYamlFrequency() throws Exception {
        Path yaml = tempDir.resolve("aimbient-music.yml");
        Files.writeString(yaml, """
                music_system:
                  player_settings:
                    generation_frequency: 75
                """, StandardCharsets.UTF_8);
        String before = Files.readString(yaml, StandardCharsets.UTF_8);

        assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(
                75, HostedAccountSnapshot.unauthenticated()));
        assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(
                75, HostedAccountSnapshot.fromStatus(
                        com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec.parseAccountStatus(
                                HostedTestSupport.freeStatus()))));
        assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(
                75, HostedAccountSnapshot.fromStatus(
                        com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec.parseAccountStatus("""
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": false,
                                  "credits_remaining": 9,
                                  "catalog_url": "https://api.aimbientmusic.com/v1/catalog"
                                }
                                """))));
        assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(
                75, HostedAccountSnapshot.fromStatus(
                        com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec.parseAccountStatus("""
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": true,
                                  "credits_remaining": 0,
                                  "catalog_url": "https://api.aimbientmusic.com/v1/catalog"
                                }
                                """))));
        HostedAccountSnapshot paid = HostedAccountSnapshot.fromStatus(
                com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec.parseAccountStatus("""
                        {
                          "schema_version": 1,
                          "tier": "LIBRARY_PASS",
                          "generation_allowed": true,
                          "credits_remaining": null,
                          "catalog_url": "https://api.aimbientmusic.com/v1/catalog"
                        }
                        """));
        assertEquals(75, EffectiveGenerationClamp.effectiveFrequency(75, paid));
        assertEquals(0, EffectiveGenerationClamp.effectiveFrequency(
                75, paid.afterPaymentRequired("insufficient credits")));

        assertNoGenerateRequests("", HostedTestSupport.freeStatus(), "unauthenticated");
        assertNoGenerateRequests(HostedTestSupport.TOKEN, HostedTestSupport.freeStatus(), "free-tier");
        assertNoGenerateRequests(HostedTestSupport.TOKEN, """
                {
                  "schema_version": 1,
                  "tier": "LIBRARY_PASS",
                  "generation_allowed": false,
                  "credits_remaining": 9,
                  "catalog_url": null
                }
                """, "generation-disallowed");
        assertNoGenerateRequests(HostedTestSupport.TOKEN, """
                {
                  "schema_version": 1,
                  "tier": "LIBRARY_PASS",
                  "generation_allowed": true,
                  "credits_remaining": 0,
                  "catalog_url": null
                }
                """, "zero-credits");
        assertNoGenerateRequestsAfterPaymentRequired();

        assertEquals(before, Files.readString(yaml, StandardCharsets.UTF_8));
        assertTrue(before.contains("generation_frequency: 75"));
    }

    private void assertNoGenerateRequests(String token, String statusJson, String requestId)
            throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.json("/v1/account/status", 200, statusJson);
            server.json("/v1/generate", 200, "{}");
            Path tracks = tempDir.resolve("tracks-" + requestId);
            LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedGenerationPort port = new HostedGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    token,
                    tracks,
                    library,
                    clock,
                    clock);
            try {
                port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(0, port.effectiveGenerationFrequency(75));
                port.requestAsync(HostedTestSupport.canonicalRequest(), requestId);
                HostedTestSupport.await(port, requestId);
                assertEquals(0, server.generateRequests.get());
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }
    }

    private void assertNoGenerateRequestsAfterPaymentRequired() throws Exception {
        try (HostedHttpFixture server = HostedHttpFixture.start()) {
            server.on("/v1/account/status", exchange -> {
                String body = server.generateRequests.get() > 0
                        ? """
                                {
                                  "schema_version": 1,
                                  "tier": "LIBRARY_PASS",
                                  "generation_allowed": true,
                                  "credits_remaining": 0,
                                  "catalog_url": "%s"
                                }
                                """.formatted(server.url("/pass.json"))
                        : HostedTestSupport.libraryPassStatus(server.url("/pass.json"));
                HostedHttpFixture.write(exchange, 200, "application/json", HostedHttpFixture.utf8(body), null);
            });
            server.json("/v1/generate", 402, HostedTestSupport.fixture(
                    "contracts/v1/examples/error.insufficient-credits.valid.json"));
            Path tracks = tempDir.resolve("tracks-402");
            LocalTrackLibrary library = HostedTestSupport.newLibrary(tracks);
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FakeHostedClock clock = new FakeHostedClock(1_700_000_000_000L);
            HostedGenerationPort port = new HostedGenerationPort(
                    transport,
                    URI.create(server.baseUrl()),
                    HostedTestSupport.TOKEN,
                    tracks,
                    library,
                    clock,
                    clock);
            try {
                port.startSession().orTimeout(5, TimeUnit.SECONDS).join();
                port.requestAsync(HostedTestSupport.canonicalRequest(), "pay-402");
                HostedTestSupport.await(port, "pay-402");
                port.accounts().refreshAfterPaymentRequired().orTimeout(5, TimeUnit.SECONDS).join();
                assertEquals(0, port.effectiveGenerationFrequency(75));
                assertEquals(1, server.generateRequests.get());
                port.requestAsync(HostedTestSupport.canonicalRequest(), "pay-402-again");
                HostedTestSupport.await(port, "pay-402-again");
                assertEquals(1, server.generateRequests.get());
            } finally {
                port.close();
                library.close();
                transport.close();
            }
        }
    }
}
