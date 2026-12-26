package com.kerkfleet.aimbientmusic.library.select;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Settlement, raid, danger, and moon signals add a match-only tiebreaker.
 */
class TrackSelectorLightweightSignalTest {

    private final TrackSelector selector = new TrackSelector(new Random(21L));

    @Test
    @DisplayName("Each new signal adds 0.012 only when the track matches")
    void eachSignalAddsTiebreakerOnlyOnMatch() {
        assertFlagBonus("near_settlement");
        assertFlagBonus("raid_active");
        assertFlagBonus("in_danger");
        assertMoonBonus();
    }

    @Test
    @DisplayName("A signal mismatch stays selectable and does not change lane or rung")
    void mismatchStaysSelectableWithoutChangingLaneOrRung() {
        ContextFingerprint requestContext = withSignal(forestNight(), "near_settlement", true, 0);
        TrackRequest request = SelectorFixtures.ambient(requestContext, TrackLengthBucket.MEDIUM);
        LibraryTrack mismatch = SelectorFixtures.track(
                "no-village",
                withSignal(forestNight(), "near_settlement", false, 0),
                TrackLengthBucket.MEDIUM);

        LibraryTrack picked = selector.select(request, List.of(mismatch), new RecencyHistory())
                .orElseThrow();
        assertEquals("no-village", picked.id());
        assertEquals(TrackLane.AMBIENT, TrackLane.ofRequest(request));
        assertEquals(1, selector.rungOf(request, mismatch));
        assertTrue(selector.score(request, mismatch) > 0.0);
    }

    @Test
    @DisplayName("Raid matches stay on the boss lane")
    void raidMatchStaysOnBossLane() {
        ContextFingerprint raid = withSignal(bossNight(), "raid_active", true, 0);
        TrackRequest request = new TrackRequest(
                raid, TrackLengthBucket.MEDIUM, PlaybackPriority.BOSS, true);
        LibraryTrack tagged = SelectorFixtures.track(
                "raid", withSignal(bossNight(), "raid_active", true, 0), TrackLengthBucket.MEDIUM);
        LibraryTrack other = SelectorFixtures.track(
                "dragon", withSignal(bossNight(), "raid_active", false, 0), TrackLengthBucket.MEDIUM);

        assertEquals(TrackLane.BOSS, TrackLane.ofRequest(request));
        assertEquals(TrackLane.BOSS, TrackLane.ofCandidate(tagged.tags()));
        assertEquals(selector.rungOf(request, tagged), selector.rungOf(request, other));
        assertEquals(0.012, selector.score(request, tagged) - selector.score(request, other), 1.0e-12);
    }

    private void assertFlagBonus(String flag) {
        ContextFingerprint requestTrue = withSignal(forestNight(), flag, true, 0);
        ContextFingerprint requestFalse = withSignal(forestNight(), flag, false, 0);
        LibraryTrack tagTrue = SelectorFixtures.track(
                flag + "-true", withSignal(forestNight(), flag, true, 0), TrackLengthBucket.MEDIUM);
        LibraryTrack tagFalse = SelectorFixtures.track(
                flag + "-false", withSignal(forestNight(), flag, false, 0), TrackLengthBucket.MEDIUM);
        TrackRequest requested = SelectorFixtures.ambient(requestTrue, TrackLengthBucket.MEDIUM);
        TrackRequest unset = SelectorFixtures.ambient(requestFalse, TrackLengthBucket.MEDIUM);

        double bothTrue = selector.score(requested, tagTrue);
        double tagOnly = selector.score(requested, tagFalse);
        double requestOnly = selector.score(unset, tagTrue);
        double neither = selector.score(unset, tagFalse);

        assertEquals(0.012, bothTrue - tagOnly, 1.0e-12);
        assertEquals(0.0, requestOnly - neither, 1.0e-12);
        assertTrue(selector.score(requested, tagFalse) > 0.0);
    }

    private void assertMoonBonus() {
        ContextFingerprint request = withSignal(forestNight(), "moon_phase", false, 0);
        LibraryTrack match = SelectorFixtures.track(
                "full", withSignal(forestNight(), "moon_phase", false, 0), TrackLengthBucket.MEDIUM);
        LibraryTrack other = SelectorFixtures.track(
                "new", withSignal(forestNight(), "moon_phase", false, 4), TrackLengthBucket.MEDIUM);
        LibraryTrack missing = SelectorFixtures.track(
                "none", forestNight(), TrackLengthBucket.MEDIUM);
        TrackRequest moonRequest = SelectorFixtures.ambient(request, TrackLengthBucket.MEDIUM);

        assertEquals(0.012, selector.score(moonRequest, match) - selector.score(moonRequest, other), 1.0e-12);
        assertEquals(0.0, selector.score(moonRequest, missing) - selector.score(moonRequest, other), 1.0e-12);
        assertTrue(selector.score(moonRequest, other) > 0.0);
        LibraryTrack picked = selector.select(moonRequest, List.of(other), new RecencyHistory())
                .orElseThrow();
        assertEquals("new", picked.id());
    }

    private static ContextFingerprint forestNight() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "night",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextFingerprint bossNight() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "night",
                "clear",
                "boss",
                true,
                true,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_SURFACE,
                null,
                "",
                true,
                false,
                false,
                false);
    }

    private static ContextFingerprint withSignal(
            ContextFingerprint base, String signal, boolean flag, int moonPhase) {
        boolean nearSettlement = "near_settlement".equals(signal) ? flag : base.nearSettlement();
        boolean raidActive = "raid_active".equals(signal) ? flag : base.raidActive();
        boolean inDanger = "in_danger".equals(signal) ? flag : base.inDanger();
        Integer phase = "moon_phase".equals(signal) ? Integer.valueOf(moonPhase) : base.moonPhase();
        return new ContextFingerprint(
                base.dimension(),
                base.biomeId(),
                base.biomeTags(),
                base.underground(),
                base.timeOfDay(),
                base.weather(),
                base.activity(),
                base.inCombat(),
                base.nearBoss(),
                base.structureId(),
                base.bossEntityId(),
                base.environment(),
                base.biomeTemperature(),
                base.biomePrecipitation(),
                base.bossBarActive(),
                base.highAltitude(),
                base.sheltered(),
                base.deepUnderground(),
                nearSettlement,
                raidActive,
                inDanger,
                inDanger ? "low_health" : "",
                phase);
    }
}
