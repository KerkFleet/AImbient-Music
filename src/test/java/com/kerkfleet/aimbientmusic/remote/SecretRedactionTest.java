package com.kerkfleet.aimbientmusic.remote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.LogCapture;

/**
 * Tokens, keys, and Authorization headers never appear in logs or exceptions (Spec DW-19).
 */
class SecretRedactionTest {

    private static final String TOKEN = "super-secret-bearer-token-xyz";
    private static final String API_KEY = "stability-api-key-abc123";
    private static final String LLM_KEY = "llm-api-key-dummy-xyz";

    @Test
    @DisplayName("Redactor strips Authorization headers, bearer tokens, and API keys")
    void redactorStripsCredentialPatterns() {
        String raw = "Authorization: Bearer " + TOKEN + " X-API-Key: " + API_KEY
                + " api_key=" + API_KEY + " llm_api_key=" + LLM_KEY;
        String redacted = SecretRedactor.redact(raw, List.of(TOKEN, API_KEY, LLM_KEY));
        assertFalse(redacted.contains(TOKEN));
        assertFalse(redacted.contains(API_KEY));
        assertFalse(redacted.contains(LLM_KEY));
        assertTrue(redacted.contains("[redacted]"));
        assertFalse(SecretRedactor.redact("llm_api_key: " + LLM_KEY).contains(LLM_KEY));
        String deviceCode = "device-code-secret-value";
        assertFalse(SecretRedactor.redact("device_code: " + deviceCode).contains(deviceCode));
        assertFalse(SecretRedactor.redact("{\"device_code\":\"" + deviceCode + "\"}").contains(deviceCode));
        assertEquals("Remote request failed: closed",
                SecretRedactor.redact("Remote request failed: closed"));
    }

    @Test
    @DisplayName("Success and failure paths never log tokens or Authorization headers")
    void logsAndExceptionsOmitSecrets() throws Exception {
        try (LocalHttpFixture server = LocalHttpFixture.start();
                LogCapture logs = LogCapture.attach(RemoteHttpTransport.class)) {
            AtomicReference<String> authorization = new AtomicReference<>();
            server.recordAuth("/ok", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8), authorization);
            server.bytes("/fail", 500, "nope".getBytes(StandardCharsets.UTF_8));
            RemoteHttpTransport transport = new RemoteHttpTransport(
                    new RemoteExecutor(),
                    Duration.ofSeconds(2),
                    Duration.ofSeconds(5),
                    Duration.ofSeconds(5));
            try {
                RemoteResponse ok = transport.send(
                        RemoteRequest.get(URI.create(server.url("/ok")), 1024).withBearerToken(TOKEN))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(200, ok.statusCode());
                assertEquals("Bearer " + TOKEN, authorization.get());

                RemoteResponse failed = transport.send(
                        RemoteRequest.postJson(
                                URI.create(server.url("/fail")),
                                "{\"api_key\":\"" + API_KEY + "\"}",
                                TOKEN,
                                false,
                                1024))
                        .orTimeout(5, TimeUnit.SECONDS)
                        .join();
                assertEquals(500, failed.statusCode());
                String captured = logs.joined();
                assertFalse(captured.contains(TOKEN));
                assertFalse(captured.contains(API_KEY));
                assertFalse(captured.contains("Authorization: Bearer " + TOKEN));
            } finally {
                transport.close();
            }
        }
    }

    @Test
    @DisplayName("Connection failures redact bearer tokens from exception messages")
    void connectionFailureOmitsToken() {
        RemoteHttpTransport transport = new RemoteHttpTransport(
                new RemoteExecutor(),
                Duration.ofMillis(200),
                Duration.ofMillis(400),
                Duration.ofMillis(400));
        try (LogCapture logs = LogCapture.attach(RemoteHttpTransport.class)) {
            CompletionException error = assertThrows(CompletionException.class, () -> transport.send(
                    RemoteRequest.get(URI.create("http://127.0.0.1:1/missing"), 1024)
                            .withBearerToken(TOKEN))
                    .orTimeout(5, TimeUnit.SECONDS)
                    .join());
            String captured = logs.joined() + "\n" + error.getCause().getMessage();
            assertFalse(captured.contains(TOKEN));
            assertFalse(captured.contains("Bearer " + TOKEN));
        } finally {
            transport.close();
        }
    }
}
