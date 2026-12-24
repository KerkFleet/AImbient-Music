package com.kerkfleet.aimbientmusic.contract.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.configuration.HostAllowlist;

/**
 * Catalog {@code entry.url} and generate {@code download_url} honor the host allowlist.
 */
class ContractDownloadAllowlistTest {

    @AfterEach
    void clearLoopbackOverride() {
        HostAllowlist.overrideLoopbackForTests(null);
    }

    @Test
    @DisplayName("Allowlisted download_url and catalog entry.url parse")
    void allowlistedDownloadUrlsParse() {
        GenerateResponseV1 generated = ContractV1Codec.parseGenerateResponse(generateJson(
                "https://cdn.aimbientmusic.com/generated/gen-abc123.ogg"));
        assertEquals("https://cdn.aimbientmusic.com/generated/gen-abc123.ogg", generated.downloadUrl());

        CatalogV1 catalog = ContractV1Codec.parseCatalog(catalogJson(
                "https://cdn.aimbientmusic.com/free-pack/free-0001.ogg"));
        assertEquals(1, catalog.tracks().size());
        assertEquals("https://api.aimbientmusic.com/v1/audio/pass-0001",
                ContractV1Codec.parseCatalog(catalogJson(
                        "https://api.aimbientmusic.com/v1/audio/pass-0001")).tracks().get(0).url());
    }

    @Test
    @DisplayName("Off-allowlist download_url is rejected and catalog entries are skipped")
    void offAllowlistDownloadUrlsAreRejected() {
        assertThrows(ContractParseException.class, () -> ContractV1Codec.parseGenerateResponse(
                generateJson("https://evil.example/generated/gen-abc123.ogg")));
        CatalogV1 catalog = ContractV1Codec.parseCatalog(catalogJson("https://evil.example/free-pack/a.ogg"));
        assertTrue(catalog.tracks().isEmpty());
    }

    @Test
    @DisplayName("Loopback download URLs parse in tests and are rejected outside tests")
    void loopbackDownloadUrlsFollowTestHandling() {
        HostAllowlist.overrideLoopbackForTests(Boolean.TRUE);
        GenerateResponseV1 generated = ContractV1Codec.parseGenerateResponse(
                generateJson("http://127.0.0.1:9/gen-abc123.ogg"));
        assertEquals("http://127.0.0.1:9/gen-abc123.ogg", generated.downloadUrl());
        assertEquals(1, ContractV1Codec.parseCatalog(catalogJson("http://localhost:9/a.ogg")).tracks().size());

        HostAllowlist.overrideLoopbackForTests(Boolean.FALSE);
        assertThrows(ContractParseException.class, () -> ContractV1Codec.parseGenerateResponse(
                generateJson("http://127.0.0.1:9/gen-abc123.ogg")));
        assertTrue(ContractV1Codec.parseCatalog(catalogJson("http://127.0.0.1:9/a.ogg")).tracks().isEmpty());
    }

    private static String generateJson(String downloadUrl) {
        return """
                {
                  "schema_version": 1,
                  "track_id": "gen-abc123",
                  "download_url": "%s",
                  "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                  "duration_sec": 58.2,
                  "length_bucket": "SHORT",
                  "loopable": true,
                  "fingerprint": {
                    "schema_version": 1,
                    "dimension": "minecraft:overworld",
                    "biome": "minecraft:cherry_grove",
                    "biome_tags": [],
                    "underground": false,
                    "time_of_day": "dusk",
                    "weather": "clear",
                    "activity": "exploring",
                    "in_combat": false,
                    "boss": false,
                    "structure_id": null
                  },
                  "credits_remaining": 41
                }
                """.formatted(downloadUrl);
    }

    private static String catalogJson(String url) {
        return """
                {
                  "schema_version": 1,
                  "catalog_version": "allowlist",
                  "generated_at": "2026-12-20T00:00:00Z",
                  "tracks": [
                    {
                      "track_id": "free-0001",
                      "tier": "free_pack",
                      "url": "%s",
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
                      "license_source": "generated"
                    }
                  ]
                }
                """.formatted(url);
    }
}
