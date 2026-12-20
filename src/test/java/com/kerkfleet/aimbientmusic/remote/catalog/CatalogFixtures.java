package com.kerkfleet.aimbientmusic.remote.catalog;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Shared catalog JSON fixtures for parse and fetch tests.
 */
final class CatalogFixtures {

    private CatalogFixtures() {
    }

    static String validCatalog() throws Exception {
        return Files.readString(
                Path.of("contracts/v1/examples/catalog.free-pack.valid.json"), StandardCharsets.UTF_8);
    }

    static String skipUnusable() throws Exception {
        return Files.readString(
                Path.of("contracts/v1/examples/catalog.skip-unusable-entry.degraded.json"),
                StandardCharsets.UTF_8);
    }

    static String malformed() throws Exception {
        return Files.readString(
                Path.of("contracts/v1/examples/catalog.malformed.invalid.json"), StandardCharsets.UTF_8);
    }

    static String schemaVersion2() throws Exception {
        return Files.readString(
                Path.of("contracts/v1/examples/catalog.schema-version-2.invalid.json"),
                StandardCharsets.UTF_8);
    }

    static String localhostHttpCatalog() {
        return """
                {
                  "schema_version": 1,
                  "catalog_version": "localhost",
                  "generated_at": "2026-12-20T00:00:00Z",
                  "tracks": [
                    {
                      "track_id": "local-0001",
                      "tier": "free_pack",
                      "url": "http://127.0.0.1:9/free-pack/local-0001.ogg",
                      "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                      "duration_sec": 50.0,
                      "length_bucket": "SHORT",
                      "loopable": false,
                      "fingerprint": {
                        "schema_version": 1,
                        "dimension": "",
                        "biome": "",
                        "biome_tags": [],
                        "underground": false,
                        "time_of_day": "",
                        "weather": "",
                        "activity": "",
                        "in_combat": false,
                        "boss": false,
                        "structure_id": null
                      },
                      "license_source": "aimbient-generated"
                    }
                  ]
                }
                """;
    }
}
