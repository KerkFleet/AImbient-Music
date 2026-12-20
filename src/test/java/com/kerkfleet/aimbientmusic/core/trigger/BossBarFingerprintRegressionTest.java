package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.gather.BossPresence;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Boss bar path stays wired, and the fingerprint records bar and entity identity.
 */
class BossBarFingerprintRegressionTest {

    private static final long SEED = 11L;

    @Test
    @DisplayName("Boss bar with no nearby boss entity still enters boss state")
    void bossBarWithoutEntityEntersBossState() {
        DirectorHarness harness = bossHarness();
        ContextSnapshot barOnly = Snapshots.builder()
                .bossBarVisible(true)
                .nearbyBossEntity(false)
                .bossEntityId("")
                .build();

        harness.observe(barOnly);
        harness.hold(barOnly, 5_000L);
        harness.completeEntryDelay();

        assertTrue(harness.director.settled() != null);
        assertTrue(lastRequest(harness).context().nearBoss());
        ContextFingerprint fingerprint = lastRequest(harness).context();
        assertTrue(fingerprint.bossBarActive());
        assertEquals("", fingerprint.bossEntityId());
        assertTrue(fingerprint.nearBoss());
    }

    @Test
    @DisplayName("Nearby boss entity sets boss_entity_id to its namespaced id")
    void nearbyBossEntitySetsNamespacedId() {
        DirectorHarness harness = bossHarness();
        ContextSnapshot withEntity = Snapshots.builder()
                .bossBarVisible(true)
                .nearbyBossEntity(true)
                .bossEntityId(BossPresence.WITHER)
                .build();

        harness.observe(withEntity);
        harness.hold(withEntity, 5_000L);
        harness.completeEntryDelay();

        ContextFingerprint fingerprint = lastRequest(harness).context();
        assertTrue(fingerprint.nearBoss());
        assertTrue(fingerprint.bossBarActive());
        assertEquals("minecraft:wither", fingerprint.bossEntityId());
    }

    @Test
    @DisplayName("Nearest boss helper returns the first recognized namespaced id")
    void nearestBossHelperReadsNamespacedId() {
        assertEquals("", BossPresence.nearestBossEntityId(java.util.List.of()));
        assertEquals(
                "minecraft:warden",
                BossPresence.nearestBossEntityId(
                        java.util.List.of("minecraft:warden", "minecraft:wither")));
        assertFalse(BossPresence.isBossEntityType("minecraft:zombie"));
    }

    private static DirectorHarness bossHarness() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        return harness;
    }

    private static TrackRequest lastRequest(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1);
    }
}
