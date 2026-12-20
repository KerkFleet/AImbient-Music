package com.kerkfleet.aimbientmusic.remote.catalog;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec;

/**
 * Parses Free Music Pack catalog JSON with the {@code v1} codec.
 *
 * Malformed JSON and unsupported {@code schema_version} values return empty
 * instead of throwing. Unusable entries are skipped by the codec.
 */
public final class CatalogParse {

    private CatalogParse() {
    }

    /**
     * Parses catalog JSON text.
     *
     * @param json UTF-8 catalog document, may be null
     * @return catalog, or empty when the document cannot be used
     */
    public static Optional<CatalogV1> parse(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(ContractV1Codec.parseCatalog(json));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    /**
     * Parses catalog JSON bytes as UTF-8.
     *
     * @param body decoded response body, may be null
     * @return catalog, or empty when the document cannot be used
     */
    public static Optional<CatalogV1> parse(byte[] body) {
        if (body == null || body.length == 0) {
            return Optional.empty();
        }
        return parse(new String(body, StandardCharsets.UTF_8));
    }
}
