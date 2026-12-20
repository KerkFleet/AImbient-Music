package com.kerkfleet.aimbientmusic.foundation.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IAudioTrack;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;
import com.kerkfleet.aimbientmusic.domain.models.StoredAudioTrack;

/**
 * Tests local track storage and reload.
 *
 * @author KerkFleet
 */
class LocalTrackFileManagerTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Should save a StoredAudioTrack with source context and reload it")
    void shouldRoundTripSourceContext() throws IOException {
        LocalTrackFileManager manager = new LocalTrackFileManager(tempDir);
        byte[] wav = new LocalFixtureServerConnector().generateTrack(null, 1).join();
        IGameContext context = mock(IGameContext.class);
        when(context.getBiomeCategory()).thenReturn(BiomeCategory.FOREST);
        when(context.getWeather()).thenReturn("rain");
        when(context.getTimeOfDay()).thenReturn("night");
        when(context.getDimension()).thenReturn("overworld");
        when(context.isUnderground()).thenReturn(true);
        when(context.getCurrentActivity()).thenReturn("mining");
        when(context.getHeightBand()).thenReturn("deep");
        when(context.getNearbyStructure()).thenReturn("mineshaft");
        when(context.isInCombat()).thenReturn(false);
        when(context.isNearBoss()).thenReturn(true);
        when(context.getHealthLevel()).thenReturn("low");

        IAudioTrack saved = manager.saveTrack(wav, "forest-rain", "wav", context).join();

        StoredAudioTrack stored = assertInstanceOf(StoredAudioTrack.class, saved);
        assertEquals(BiomeCategory.FOREST, stored.getBiomeCategory());
        assertEquals("rain", stored.getWeather());
        assertEquals("night", stored.getTimeOfDay());
        assertEquals("overworld", stored.getDimension());
        assertTrue(stored.isUnderground());
        assertEquals("mining", stored.getCurrentActivity());
        assertEquals("deep", stored.getHeightBand());
        assertEquals("mineshaft", stored.getNearbyStructure());
        assertFalse(stored.isInCombat());
        assertTrue(stored.isNearBoss());
        assertEquals("low", stored.getHealthLevel());
        assertEquals("wav", stored.getFormat());
        assertEquals(1000L, stored.getDurationMillis());
        assertTrue(Files.isRegularFile(Path.of(stored.getAudioPath())));
        assertTrue(manager.trackExists(stored.getId()));
        assertEquals(stored.getId(), manager.loadTrack(stored.getId()).orElseThrow().getId());
        assertEquals(1, manager.getTrackCount());
        assertTrue(manager.getTotalStorageSize() > 0L);
        assertEquals(stored.getDurationMillis(),
                manager.getTrackMetadata(stored.getId()).orElseThrow().getDurationMillis());

        List<IAudioTrack> loaded = manager.loadAllTracks();
        assertEquals(1, loaded.size());
        assertInstanceOf(StoredAudioTrack.class, loaded.get(0));
        assertTrue(manager.deleteTrack(stored.getId()));
        assertFalse(manager.trackExists(stored.getId()));
        assertTrue(manager.loadTrack("missing").isEmpty());
    }

    @Test
    @DisplayName("Should back up, clean, and restore local tracks")
    void shouldBackupCleanupAndRestore() throws IOException {
        LocalTrackFileManager manager = new LocalTrackFileManager(tempDir.resolve("tracks"));
        byte[] wav = new LocalFixtureServerConnector().generateTrack(null, 1).join();
        IAudioTrack saved = manager.saveTrack(wav, "tone", "wav").join();
        Path audio = Path.of(saved.getAudioPath());
        Files.setLastModifiedTime(audio, FileTime.fromMillis(System.currentTimeMillis() - 48L * 3_600_000L));

        Path backup = tempDir.resolve("backup");
        manager.createBackup(backup).join();
        assertTrue(manager.cleanupOldTracks(1, 1) >= 1);
        assertEquals(0, manager.getTrackCount());

        manager.restoreFromBackup(backup).join();
        assertEquals(1, manager.getTrackCount());
        assertEquals(tempDir.resolve("tracks").toAbsolutePath().normalize(), manager.getTracksDirectory());
        assertEquals(manager.getTracksDirectory().resolve("cache"), manager.getCacheDirectory());
    }
}
