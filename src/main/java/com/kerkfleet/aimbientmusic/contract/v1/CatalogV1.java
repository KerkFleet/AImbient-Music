package com.kerkfleet.aimbientmusic.contract.v1;

import java.util.List;

/**
 * Static catalog document shared by the Free Music Pack and Library Pass.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public record CatalogV1(
        int schemaVersion,
        String catalogVersion,
        String generatedAt,
        List<CatalogTrackV1> tracks) {

    /**
     * Copies {@code tracks} and replaces null strings with empty values.
     */
    public CatalogV1 {
        catalogVersion = catalogVersion == null ? "" : catalogVersion;
        generatedAt = generatedAt == null ? "" : generatedAt;
        tracks = tracks == null ? List.of() : List.copyOf(tracks);
    }
}
