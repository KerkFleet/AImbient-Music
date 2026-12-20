package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.CatalogTier;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogTrackV1;
import com.kerkfleet.aimbientmusic.contract.v1.CatalogV1;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.remote.RemoteHttpTransport;

/**
 * Spec DW-8b: catalog {@code tier} routing against {@code contracts/v1/} fixtures.
 */
class CatalogTierRoutingTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("tier free_pack and library_pass route to the matching cache")
    void explicitTiersRouteToMatchingCaches() throws Exception {
        byte[] freeAudio = SyntheticOgg.bytes(112_400L, 120);
        byte[] passAudio = SyntheticOgg.bytes(58_200L, 120);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, freeAudio);
            server.bytes("/pass-0001.ogg", 200, passAudio);
            CatalogTrackV1 free = rewrite(
                    "contracts/v1/examples/catalog.free-pack.valid.json",
                    server.url("/free-0001.ogg"),
                    freeAudio);
            CatalogTrackV1 pass = rewrite(
                    "contracts/v1/examples/catalog.library-pass.valid.json",
                    server.url("/pass-0001.ogg"),
                    passAudio);
            Harness harness = Harness.open(tempDir);
            try {
                assertEquals(CatalogTier.FREE_PACK, harness.router.resolveTier(free, CatalogSource.FREE_PACK));
                assertEquals(CatalogTier.LIBRARY_PASS,
                        harness.router.resolveTier(pass, CatalogSource.LIBRARY_PASS));
                LibraryTrack freeStored = CacheTestSupport.join(
                        harness.router.download(free, CatalogSource.FREE_PACK, harness.transport));
                LibraryTrack passStored = CacheTestSupport.join(
                        harness.router.download(pass, CatalogSource.LIBRARY_PASS, harness.transport));
                assertTrue(freeStored.file().startsWith(harness.freePack.cacheDirectory()));
                assertTrue(passStored.file().startsWith(harness.session.cacheDirectory()));
                assertTrue(Files.isRegularFile(harness.freePack.cacheDirectory().resolve("free-0001.ogg")));
                assertTrue(Files.isRegularFile(harness.session.cacheDirectory().resolve("pass-0001.ogg")));
                assertFalse(Files.exists(harness.session.cacheDirectory().resolve("free-0001.ogg")));
                assertFalse(Files.exists(harness.freePack.cacheDirectory().resolve("pass-0001.ogg")));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Missing tier defaults by source catalog")
    void missingTierDefaultsBySourceCatalog() throws Exception {
        byte[] audio = SyntheticOgg.bytes(100_000L, 80);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0002.ogg", 200, audio);
            CatalogTrackV1 missing = rewrite(
                    "contracts/v1/examples/catalog.missing-tier.degraded.json",
                    server.url("/free-0002.ogg"),
                    audio);
            assertTrue(missing.tier() == null);
            Harness harness = Harness.open(tempDir);
            try {
                assertEquals(CatalogTier.FREE_PACK,
                        harness.router.resolveTier(missing, CatalogSource.FREE_PACK));
                assertEquals(CatalogTier.LIBRARY_PASS,
                        harness.router.resolveTier(missing, CatalogSource.LIBRARY_PASS));
                LibraryTrack stored = CacheTestSupport.join(
                        harness.router.download(missing, CatalogSource.FREE_PACK, harness.transport));
                assertTrue(stored.file().startsWith(harness.freePack.cacheDirectory()));
                assertFalse(Files.exists(harness.session.cacheDirectory().resolve("free-0002.ogg")));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("Unknown tier is session-only")
    void unknownTierIsSessionOnly() throws Exception {
        byte[] audio = SyntheticOgg.bytes(90_000L, 80);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/mystery-0001.ogg", 200, audio);
            CatalogTrackV1 unknown = rewrite(
                    "contracts/v1/examples/catalog.unknown-tier.degraded.json",
                    server.url("/mystery-0001.ogg"),
                    audio);
            assertEquals(CatalogTier.LIBRARY_PASS, unknown.tier());
            Harness harness = Harness.open(tempDir);
            try {
                assertEquals(CatalogTier.LIBRARY_PASS,
                        harness.router.resolveTier(unknown, CatalogSource.FREE_PACK));
                LibraryTrack stored = CacheTestSupport.join(
                        harness.router.download(unknown, CatalogSource.FREE_PACK, harness.transport));
                assertTrue(stored.file().startsWith(harness.session.cacheDirectory()));
                assertFalse(Files.exists(harness.freePack.cacheDirectory().resolve("mystery-0001.ogg")));
            } finally {
                harness.close();
            }
        }
    }

    @Test
    @DisplayName("A persisted free-pack track is not duplicated into the session cache")
    void persistedFreePackIsNotDuplicatedIntoSession() throws Exception {
        byte[] audio = SyntheticOgg.bytes(112_400L, 120);
        try (CacheHttpFixture server = CacheHttpFixture.start()) {
            server.bytes("/free-0001.ogg", 200, audio);
            CatalogTrackV1 free = rewrite(
                    "contracts/v1/examples/catalog.free-pack.valid.json",
                    server.url("/free-0001.ogg"),
                    audio);
            CatalogTrackV1 asPass = new CatalogTrackV1(
                    free.trackId(),
                    CatalogTier.LIBRARY_PASS,
                    free.url(),
                    free.sha256(),
                    free.durationSec(),
                    free.lengthBucket(),
                    free.loopable(),
                    free.fingerprint(),
                    free.licenseSource());
            Harness harness = Harness.open(tempDir);
            try {
                CacheTestSupport.join(
                        harness.router.download(free, CatalogSource.FREE_PACK, harness.transport));
                int requestsAfterFree = server.requests.get();
                LibraryTrack reused = CacheTestSupport.join(
                        harness.router.download(asPass, CatalogSource.LIBRARY_PASS, harness.transport));
                assertTrue(reused.file().startsWith(harness.freePack.cacheDirectory()));
                assertFalse(Files.exists(harness.session.cacheDirectory().resolve("free-0001.ogg")));
                assertEquals(requestsAfterFree, server.requests.get());
            } finally {
                harness.close();
            }
        }
    }

    private static CatalogTrackV1 rewrite(String fixture, String url, byte[] audio) throws Exception {
        CatalogV1 catalog = CacheTestSupport.parseFixture(fixture);
        return CacheTestSupport.rewrite(catalog.tracks().get(0), url, CacheTestSupport.sha256Hex(audio));
    }

    private static final class Harness implements AutoCloseable {
        final RemoteHttpTransport transport;
        final FreePackTrackCache freePack;
        final SessionTrackCache session;
        final CatalogTierRouter router;

        private Harness(
                RemoteHttpTransport transport,
                FreePackTrackCache freePack,
                SessionTrackCache session,
                CatalogTierRouter router) {
            this.transport = transport;
            this.freePack = freePack;
            this.session = session;
            this.router = router;
        }

        static Harness open(Path configDir) {
            MutableCacheClock clock = new MutableCacheClock(Instant.parse("2026-12-20T00:00:00Z"));
            RemoteHttpTransport transport = new RemoteHttpTransport();
            FreePackTrackCache freePack = new FreePackTrackCache(
                    FreePackTrackCache.cacheDirectory(configDir), 250, clock);
            SessionTrackCache session = new SessionTrackCache(
                    SessionTrackCache.cacheDirectory(configDir), 200, clock);
            freePack.start();
            session.start();
            return new Harness(transport, freePack, session, new CatalogTierRouter(freePack, session));
        }

        @Override
        public void close() {
            session.endSession();
            freePack.endSession();
            transport.close();
        }
    }
}
