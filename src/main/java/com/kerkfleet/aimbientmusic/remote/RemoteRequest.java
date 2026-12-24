package com.kerkfleet.aimbientmusic.remote;

import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;

/**
 * One remote HTTP call. Authorization tokens are held here and never logged.
 */
public final class RemoteRequest {

    private final URI uri;
    private final String method;
    private final String jsonBody;
    private final byte[] rawBody;
    private final String contentType;
    private final String accept;
    private final String bearerToken;
    private final boolean generationCall;
    private final int maxBytes;
    private final String expectedSha256;
    private final String ifNoneMatch;
    private final Duration timeout;

    private RemoteRequest(
            URI uri,
            String method,
            String jsonBody,
            byte[] rawBody,
            String contentType,
            String accept,
            String bearerToken,
            boolean generationCall,
            int maxBytes,
            String expectedSha256,
            String ifNoneMatch,
            Duration timeout) {
        this.uri = Objects.requireNonNull(uri, "uri cannot be null");
        this.method = method;
        this.jsonBody = jsonBody;
        this.rawBody = rawBody == null ? null : Arrays.copyOf(rawBody, rawBody.length);
        this.contentType = contentType;
        this.accept = accept;
        this.bearerToken = bearerToken;
        this.generationCall = generationCall;
        this.maxBytes = maxBytes;
        this.expectedSha256 = expectedSha256;
        this.ifNoneMatch = ifNoneMatch;
        this.timeout = timeout;
    }

    /**
     * GET with a decoded-size cap.
     *
     * @param uri      target
     * @param maxBytes decoded cap
     * @return request
     */
    public static RemoteRequest get(URI uri, int maxBytes) {
        return new RemoteRequest(
                uri, "GET", null, null, null, null, null, false, maxBytes, null, null, null);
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
     * Catalog JSON GET that sends {@code If-None-Match} when an ETag is stored.
     *
     * @param uri         catalog URL
     * @param ifNoneMatch stored ETag, or null/blank for a full GET
     * @return request
     */
    public static RemoteRequest catalog(URI uri, String ifNoneMatch) {
        return catalog(uri).withIfNoneMatch(ifNoneMatch);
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
                uri, "GET", null, null, null, null, null, false, RemoteLimits.AUDIO_MAX_BYTES,
                expectedSha256, null, null);
    }

    /**
     * Authenticated audio GET. Generation calls use the 120 s timeout and the
     * audio size cap. Stable Audio 3 polls use this when the result is WAV bytes.
     *
     * @param uri         result URL
     * @param bearerToken player API key
     * @return request
     */
    public static RemoteRequest authorizedAudioGet(URI uri, String bearerToken) {
        return new RemoteRequest(
                uri,
                "GET",
                null,
                null,
                null,
                "audio/*",
                bearerToken,
                true,
                RemoteLimits.AUDIO_MAX_BYTES,
                null,
                null,
                null);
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
        return new RemoteRequest(
                uri, "POST", jsonBody, null, "application/json", null, bearerToken, generationCall,
                maxBytes, null, null, null);
    }

    /**
     * Multipart POST. Generation calls use the 120 s timeout.
     *
     * @param uri            target
     * @param body           multipart body bytes
     * @param contentType    {@code multipart/form-data; boundary=...}
     * @param accept         Accept header, or null
     * @param bearerToken    optional bearer token
     * @param generationCall true for generation
     * @param maxBytes       decoded cap
     * @return request
     */
    public static RemoteRequest postMultipart(
            URI uri,
            byte[] body,
            String contentType,
            String accept,
            String bearerToken,
            boolean generationCall,
            int maxBytes) {
        return new RemoteRequest(
                uri,
                "POST",
                null,
                body,
                contentType,
                accept,
                bearerToken,
                generationCall,
                maxBytes,
                null,
                null,
                null);
    }

    /**
     * Copy with a bearer token. The token is not included in {@link #toString()}.
     *
     * @param token bearer token, or null
     * @return copy
     */
    public RemoteRequest withBearerToken(String token) {
        return copy(uri, token, ifNoneMatch, timeout);
    }

    /**
     * Copy that targets {@code next} instead of the original URI.
     *
     * @param next redirect or replacement URI
     * @return copy
     */
    public RemoteRequest withUri(URI next) {
        return copy(Objects.requireNonNull(next, "next cannot be null"), bearerToken, ifNoneMatch, timeout);
    }

    /**
     * Copy with a per-request timeout. A null or non-positive value keeps the
     * transport default for catalog versus generation calls.
     *
     * @param timeout request timeout, or null for the transport default
     * @return copy
     */
    public RemoteRequest withTimeout(Duration timeout) {
        Duration value = timeout == null || timeout.isZero() || timeout.isNegative() ? null : timeout;
        return copy(uri, bearerToken, ifNoneMatch, value);
    }

    /**
     * Copy with an {@code If-None-Match} validator.
     *
     * @param etag stored ETag, or null/blank to omit the header
     * @return copy
     */
    public RemoteRequest withIfNoneMatch(String etag) {
        String value = etag == null || etag.isBlank() ? null : etag;
        return copy(uri, bearerToken, value, timeout);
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

    /**
     * Raw POST body for multipart calls, or null for JSON/GET.
     *
     * @return body copy, or null
     */
    public byte[] rawBody() {
        return rawBody == null ? null : Arrays.copyOf(rawBody, rawBody.length);
    }

    /**
     * Content-Type for POST bodies.
     *
     * @return content type, or null
     */
    public String contentType() {
        return contentType;
    }

    /**
     * Accept header, or null when the call does not set one.
     *
     * @return Accept value
     */
    public String accept() {
        return accept;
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

    /**
     * Stored ETag for conditional GET, or null when this is a full request.
     *
     * @return If-None-Match value
     */
    public String ifNoneMatch() {
        return ifNoneMatch;
    }

    /**
     * Per-request timeout, or null when the transport default applies.
     *
     * @return timeout override
     */
    public Duration timeout() {
        return timeout;
    }

    @Override
    public String toString() {
        return method + " " + uri;
    }

    private RemoteRequest copy(URI target, String token, String etag, Duration timeoutOverride) {
        return new RemoteRequest(
                target,
                method,
                jsonBody,
                rawBody,
                contentType,
                accept,
                token,
                generationCall,
                maxBytes,
                expectedSha256,
                etag,
                timeoutOverride);
    }
}
