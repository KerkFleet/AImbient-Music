package com.kerkfleet.aimbientmusic.remote;

import java.net.URI;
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
            String ifNoneMatch) {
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
    }

    /**
     * GET with a decoded-size cap.
     *
     * @param uri      target
     * @param maxBytes decoded cap
     * @return request
     */
    public static RemoteRequest get(URI uri, int maxBytes) {
        return new RemoteRequest(uri, "GET", null, null, null, null, null, false, maxBytes, null, null);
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
                expectedSha256, null);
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
                maxBytes, null, null);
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
                null);
    }

    /**
     * Copy with a bearer token. The token is not included in {@link #toString()}.
     *
     * @param token bearer token, or null
     * @return copy
     */
    public RemoteRequest withBearerToken(String token) {
        return copy(token, ifNoneMatch);
    }

    /**
     * Copy with an {@code If-None-Match} validator.
     *
     * @param etag stored ETag, or null/blank to omit the header
     * @return copy
     */
    public RemoteRequest withIfNoneMatch(String etag) {
        String value = etag == null || etag.isBlank() ? null : etag;
        return copy(bearerToken, value);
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

    @Override
    public String toString() {
        return method + " " + uri;
    }

    private RemoteRequest copy(String token, String etag) {
        return new RemoteRequest(
                uri,
                method,
                jsonBody,
                rawBody,
                contentType,
                accept,
                token,
                generationCall,
                maxBytes,
                expectedSha256,
                etag);
    }
}
