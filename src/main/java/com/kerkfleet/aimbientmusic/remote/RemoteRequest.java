package com.kerkfleet.aimbientmusic.remote;

import java.net.URI;
import java.util.Objects;

/**
 * One remote HTTP call. Authorization tokens are held here and never logged.
 */
public final class RemoteRequest {

    private final URI uri;
    private final String method;
    private final String jsonBody;
    private final String bearerToken;
    private final boolean generationCall;
    private final int maxBytes;
    private final String expectedSha256;

    private RemoteRequest(
            URI uri,
            String method,
            String jsonBody,
            String bearerToken,
            boolean generationCall,
            int maxBytes,
            String expectedSha256) {
        this.uri = Objects.requireNonNull(uri, "uri cannot be null");
        this.method = method;
        this.jsonBody = jsonBody;
        this.bearerToken = bearerToken;
        this.generationCall = generationCall;
        this.maxBytes = maxBytes;
        this.expectedSha256 = expectedSha256;
    }

    /**
     * GET with a decoded-size cap.
     *
     * @param uri      target
     * @param maxBytes decoded cap
     * @return request
     */
    public static RemoteRequest get(URI uri, int maxBytes) {
        return new RemoteRequest(uri, "GET", null, null, false, maxBytes, null);
    }

    /**
     * Catalog JSON GET using the catalog size cap.
     *
     * @param uri catalog URL
     * @return request
     */
    public static RemoteRequest catalog(URI uri) {
        return get(uri, RemoteLimits.CATALOG_JSON_MAX_BYTES);
    }

    /**
     * Audio GET using the audio size cap.
     *
     * @param uri            audio URL
     * @param expectedSha256 hex digest, or null to skip verification
     * @return request
     */
    public static RemoteRequest audio(URI uri, String expectedSha256) {
        return new RemoteRequest(
                uri, "GET", null, null, false, RemoteLimits.AUDIO_MAX_BYTES, expectedSha256);
    }

    /**
     * JSON POST. Generation calls use the 120 s timeout.
     *
     * @param uri            target
     * @param jsonBody       UTF-8 JSON
     * @param bearerToken    optional bearer token
     * @param generationCall true for generation
     * @param maxBytes       decoded cap
     * @return request
     */
    public static RemoteRequest postJson(
            URI uri, String jsonBody, String bearerToken, boolean generationCall, int maxBytes) {
        return new RemoteRequest(uri, "POST", jsonBody, bearerToken, generationCall, maxBytes, null);
    }

    /**
     * Copy with a bearer token. The token is not included in {@link #toString()}.
     *
     * @param token bearer token, or null
     * @return copy
     */
    public RemoteRequest withBearerToken(String token) {
        return new RemoteRequest(uri, method, jsonBody, token, generationCall, maxBytes, expectedSha256);
    }

    public URI uri() {
        return uri;
    }

    public String method() {
        return method;
    }

    public String jsonBody() {
        return jsonBody;
    }

    String bearerToken() {
        return bearerToken;
    }

    public boolean generationCall() {
        return generationCall;
    }

    public int maxBytes() {
        return maxBytes;
    }

    public String expectedSha256() {
        return expectedSha256;
    }

    @Override
    public String toString() {
        return method + " " + uri;
    }
}
