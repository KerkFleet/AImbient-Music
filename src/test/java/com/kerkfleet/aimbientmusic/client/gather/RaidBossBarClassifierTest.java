package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Raid versus boss classification from boss-bar name and color.
 */
class RaidBossBarClassifierTest {

    @Test
    @DisplayName("Raid bar name or color sets raid_active and keeps the boss lane")
    void raidBarIsRaidAndBossLane() {
        assertTrue(RaidBossBarClassifier.raidActive("Raid", "red"));
        assertTrue(RaidBossBarClassifier.raidActive("event.minecraft.raid", "white"));
        assertTrue(RaidBossBarClassifier.raidActive("", "red"));

        ContextFingerprint raid = bossFingerprint(true);
        TrackRequest request = new TrackRequest(
                raid, TrackLengthBucket.MEDIUM, PlaybackPriority.BOSS, true);
        assertTrue(raid.raidActive());
        assertTrue(raid.nearBoss());
        assertEquals(PlaybackPriority.BOSS, request.priority());
    }

    @Test
    @DisplayName("Dragon, wither, and unknown modded bars are not raids and stay boss")
    void dragonWitherAndUnknownStayBossWithoutRaid() {
        assertFalse(RaidBossBarClassifier.raidActive("Ender Dragon", "pink"));
        assertFalse(RaidBossBarClassifier.raidActive("Wither", "purple"));
        assertFalse(RaidBossBarClassifier.raidActive("Example Guardian", "blue"));
        assertFalse(RaidBossBarClassifier.raidActive("Example Guardian", "red"));

        ContextFingerprint dragon = bossFingerprint(false);
        TrackRequest request = new TrackRequest(
                dragon, TrackLengthBucket.MEDIUM, PlaybackPriority.BOSS, true);
        assertFalse(dragon.raidActive());
        assertTrue(dragon.nearBoss());
        assertEquals(PlaybackPriority.BOSS, request.priority());
    }

    @Test
    @DisplayName("Overlay raid probe finds bars by map type, not the official field name")
    void overlayRaidProbeUsesMapType() {
        FakeOverlay overlay = new FakeOverlay();
        overlay.bars.put("raid", new FakeBar("Raid", "red"));

        assertTrue(BossBarVisibility.overlayHasVisibleBar(overlay));
        assertTrue(BossBarVisibility.overlayHasRaidBar(overlay));

        FakeOverlay dragon = new FakeOverlay();
        dragon.bars.put("boss", new FakeBar("Ender Dragon", "pink"));
        assertTrue(BossBarVisibility.overlayHasVisibleBar(dragon));
        assertFalse(BossBarVisibility.overlayHasRaidBar(dragon));
    }

    private static ContextFingerprint bossFingerprint(boolean raidActive) {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:plains",
                java.util.Set.of("minecraft:is_overworld"),
                false,
                "day",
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
                false,
                raidActive,
                false,
                "",
                null);
    }

    private static final class FakeOverlay {
        private final Map<String, FakeBar> bars = new LinkedHashMap<>();
    }

    private static final class FakeBar {
        private final String name;
        private final String color;

        private FakeBar(String name, String color) {
            this.name = name;
            this.color = color;
        }

        public String getName() {
            return name;
        }

        public String getColor() {
            return color;
        }
    }
}
