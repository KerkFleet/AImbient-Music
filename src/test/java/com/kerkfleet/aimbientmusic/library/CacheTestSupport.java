package com.kerkfleet.aimbientmusic.library;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.contract.v1.ContractV1Codec;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;

/**
 * Shared helpers for cache download tests.
 */
public final class CacheTestSupport {

    private CacheTestSupport() {
    }

    public static String sha256Hex(byte[] body) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(body));
    }

    public static CatalogV1 parseFixture(String relativePath) throws Exception {
        String json = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
        return ContractV1Codec.parseCatalog(json);
    }

    public static CatalogTrackV1 rewrite(CatalogTrackV1 source, String url, String sha256) {
        return new CatalogTrackV1(
                source.trackId(),
                source.tier(),
                url,
                sha256,
                source.durationSec(),
                source.lengthBucket(),
                source.loopable(),
                source.fingerprint(),
                source.licenseSource());
    }

    public static LibraryTrack join(java.util.concurrent.CompletableFuture<java.util.Optional<LibraryTrack>> future) {
        return future.orTimeout(10, TimeUnit.SECONDS).join().orElseThrow();
    }

    static boolean joinEmpty(
            java.util.concurrent.CompletableFuture<java.util.Optional<LibraryTrack>> future) {
        return future.orTimeout(10, TimeUnit.SECONDS).join().isEmpty();
    }

    static void assertNoLocalLibraryWrites(Path aimbientRoot) throws Exception {
        Path tracks = aimbientRoot.resolve("tracks");
        Path index = tracks.resolve("library-index.json");
        if (Files.exists(index)) {
            throw new AssertionError("library-index.json must not be written by remote caches");
        }
        if (Files.isDirectory(tracks)) {
            try (var stream = Files.list(tracks)) {
                if (stream.findAny().isPresent()) {
                    throw new AssertionError("tracks/ must stay empty of free-pack or session files");
                }
            }
        }
    }
}
