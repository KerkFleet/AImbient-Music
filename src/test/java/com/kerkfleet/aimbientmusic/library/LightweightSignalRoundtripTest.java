package com.kerkfleet.aimbientmusic.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.contract.v1.ContextFingerprintV1;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.remote.hosted.HostedTrackStore;
import com.kerkfleet.aimbientmusic.remote.stability.StabilityTrackStore;

/**
 * Save-and-reload roundtrip for settlement, raid, danger, and moon tags.
 */
class LightweightSignalRoundtripTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Hosted, BYOK, cache, index, and tag parser reload the five new signals")
    void saveAndReloadKeepsLightweightSignals() throws Exception {
        ContextFingerprint tags = signalTags();

        Path hostedDir = tempDir.resolve("hosted");
        Files.createDirectories(hostedDir);
        Path hostedAudio = hostedDir.resolve("hosted.ogg");
        Files.write(hostedAudio, new byte[] {1, 2, 3, 4});
        HostedTrackStore hosted = new HostedTrackStore(hostedDir);
        assertTrue(hosted.persistSidecar(hostedAudio, ContextFingerprintV1.fromDomain(tags)));
        ContextFingerprint hostedReload = TagParser.fromJsonFile(hostedDir.resolve("hosted.json"));
        assertSignals(hostedReload);

        Path byokDir = tempDir.resolve("byok");
        StabilityTrackStore byok = new StabilityTrackStore(byokDir);
        Path wav = byok.persist(SyntheticWav.bytes(8_000L), tags, TrackLengthBucket.MEDIUM);
        assertTrue(wav != null && Files.isRegularFile(wav));
        Path wavName = wav.getFileName();
        assertTrue(wavName != null);
        Path sidecar = wav.resolveSibling(TagParser.stripExtension(wavName.toString()) + ".json");
        ContextFingerprint byokReload = TagParser.fromJsonFile(sidecar);
        assertSignals(byokReload);

        Path cacheDir = tempDir.resolve("cache");
        Files.createDirectories(cacheDir);
        Path cacheAudio = cacheDir.resolve("cached.ogg");
        Files.write(cacheAudio, new byte[] {9, 9, 9, 9});
        CachedTrackSupport.CachedTrack cached = new CachedTrackSupport.CachedTrack(
                "cached",
                cacheAudio,
                "abc",
                90_000L,
                TrackLengthBucket.MEDIUM,
                tags,
                4L,
                0,
                0L);
        Path indexFile = cacheDir.resolve(CachedTrackSupport.INDEX_FILE_NAME);
        CachedTrackSupport.writeIndex(indexFile, List.of(cached));
        List<CachedTrackSupport.CachedTrack> cacheReload = CachedTrackSupport.readIndex(cacheDir, indexFile);
        assertEquals(1, cacheReload.size());
        assertSignals(cacheReload.get(0).tags);

        Path tracks = tempDir.resolve("library");
        Files.createDirectories(tracks);
        Path libraryAudio = tracks.resolve("library.ogg");
        Files.write(libraryAudio, new byte[] {5, 5, 5, 5});
        TrackIndex index = new TrackIndex(tracks);
        index.put(new IndexedTrack(
                "library",
                libraryAudio,
                90_000L,
                TrackLengthBucket.MEDIUM,
                tags,
                false,
                true,
                4L,
                0L,
                0,
                0L));
        assertTrue(index.save());
        TrackIndex reloaded = new TrackIndex(tracks);
        assertTrue(reloaded.loadIfPresent());
        assertSignals(reloaded.get("library").orElseThrow().tags());

        assertSignals(TagParser.fromJsonFile(hostedDir.resolve("hosted.json")));
    }

    private static ContextFingerprint signalTags() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                false,
                "night",
                "clear",
                "exploring",
                false,
                true,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_SURFACE,
                null,
                "",
                true,
                false,
                false,
                false,
                true,
                true,
                true,
                "low_health",
                Integer.valueOf(0));
    }

    private static void assertSignals(ContextFingerprint tags) {
        assertTrue(tags.nearSettlement());
        assertTrue(tags.raidActive());
        assertTrue(tags.inDanger());
        assertEquals("low_health", tags.dangerReason());
        assertEquals(Integer.valueOf(0), tags.moonPhase());
    }
}
