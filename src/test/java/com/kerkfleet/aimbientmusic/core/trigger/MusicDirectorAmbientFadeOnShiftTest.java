package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.function.Predicate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.FadeReason;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Settled dimension and environment changes fade ambient music out, then use
 * the existing silence gap. Combat, boss, biome, activity, structure, time,
 * and weather do not. Uses a fake clock and fixed seeds. Generation frequency
 * is 0, so no generation port is asked to run.
 */
class MusicDirectorAmbientFadeOnShiftTest {

    private static final long DIMENSION_SEED = 47L;
    private static final long CAVE_SEED = 48L;
    private static final long SURFACE_SEED = 49L;
    private static final long UNDERWATER_SEED = 50L;
    private static final long SURFACE_FROM_WATER_SEED = 51L;
    private static final long DIP_SEED = 52L;
    private static final long PEEK_SEED = 53L;
    private static final long QUIET_SHIFT_SEED = 54L;
    private static final long COMBAT_SEED = 55L;
    private static final long BOSS_SEED = 56L;
    private static final long CONTINUOUS_SEED = 57L;
    private static final long SHORT_GAP_SEED = 38L;
    private static final long BALANCED_SEED = 58L;
    private static final long SPARSE_SEED = 59L;
    private static final long COOLDOWN_SEED = 60L;
    private static final long ENTRY_DELAY_SEED = 61L;
    private static final long BOUNCE_SEED = 62L;

    @Test
    @DisplayName("Dimension change fades ambient music and the next start uses the new dimension")
    void dimensionChangeFadesAmbientAndNextStartUsesNewDimension() {
        DirectorHarness harness = playingSurface(DIMENSION_SEED);
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();
        ContextSnapshot nether = nether();

        harness.observe(nether);

        assertStarkFade(harness, 0, plays, requests);
        assertEquals("the_nether", harness.director.settled().dimension());
        assertTrue(harness.director.cooldownDurationMillis() > fadeOutMillis(harness));
        assertQuietThroughFade(harness, nether, plays, requests);

        TrackRequest next = startAfterCooldown(harness, nether);
        assertEquals("the_nether", next.context().dimension());
        assertEquals("minecraft:nether_wastes", next.context().biomeId());
        assertEquals(PlaybackPriority.AMBIENT, next.priority());
        assertFalse(next.loop());
    }

    @Test
    @DisplayName("A second dimension change during the fade cooldown does not fade or start again")
    void portalBounceDuringCooldownDoesNotFadeAgain() {
        DirectorHarness harness = playingSurface(BOUNCE_SEED);
        harness.observe(nether());
        assertEquals(1, harness.audio.fades.size());
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();

        harness.observe(Snapshots.plains());

        assertEquals(1, harness.audio.fades.size());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(requests, harness.library.requests.size());
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
    }

    @Test
    @DisplayName("Surface to cave fades only after the environment dwell")
    void surfaceToCaveFadesAfterDwell() {
        DirectorHarness harness = playingSurface(CAVE_SEED);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        assertEnvironmentFade(harness, cave, ContextFingerprint.ENVIRONMENT_CAVE);
    }

    @Test
    @DisplayName("Cave to surface fades only after the environment dwell")
    void caveToSurfaceFadesAfterDwell() {
        DirectorHarness harness = playingInEnvironment(SURFACE_SEED, ContextFingerprint.ENVIRONMENT_CAVE);
        ContextSnapshot surface = Snapshots.plains();
        assertEnvironmentFade(harness, surface, ContextFingerprint.ENVIRONMENT_SURFACE);
    }

    @Test
    @DisplayName("Surface to underwater fades only after the environment dwell")
    void surfaceToUnderwaterFadesAfterDwell() {
        DirectorHarness harness = playingSurface(UNDERWATER_SEED);
        ContextSnapshot underwater = environment(ContextFingerprint.ENVIRONMENT_UNDERWATER);
        assertEnvironmentFade(harness, underwater, ContextFingerprint.ENVIRONMENT_UNDERWATER);
    }

    @Test
    @DisplayName("Underwater to surface fades only after the environment dwell")
    void underwaterToSurfaceFadesAfterDwell() {
        DirectorHarness harness = playingInEnvironment(
                SURFACE_FROM_WATER_SEED, ContextFingerprint.ENVIRONMENT_UNDERWATER);
        assertEnvironmentFade(
                harness, Snapshots.plains(), ContextFingerprint.ENVIRONMENT_SURFACE);
    }

    @Test
    @DisplayName("A brief underwater dip does not fade and keeps the surface track")
    void briefUnderwaterDipDoesNotFade() {
        assertBriefReturnDoesNotFade(DIP_SEED, ContextFingerprint.ENVIRONMENT_UNDERWATER);
    }

    @Test
    @DisplayName("A brief cave peek does not fade and keeps the surface track")
    void briefCavePeekDoesNotFade() {
        assertBriefReturnDoesNotFade(PEEK_SEED, ContextFingerprint.ENVIRONMENT_CAVE);
    }

    @Test
    @DisplayName("Biome, activity, structure, time, and weather never fade or crossfade")
    void ordinaryChangesDoNotInterruptAmbient() {
        DirectorHarness harness = playingSurface(QUIET_SHIFT_SEED);
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();
        String trackId = harness.audio.currentTrackId;

        ContextSnapshot nightRain = Snapshots.builder().timeOfDay("night").weather("rain").build();
        harness.observe(nightRain);
        assertEquals("night", harness.director.settled().timeOfDay());
        assertEquals("rain", harness.director.settled().weather());

        ContextSnapshot village = Snapshots.builder()
                .timeOfDay("night")
                .weather("rain")
                .structures(new StructureSighting("minecraft:village", 3, 7))
                .build();
        harness.observe(village);

        ContextSnapshot mining = Snapshots.builder()
                .timeOfDay("night")
                .weather("rain")
                .structures(new StructureSighting("minecraft:village", 3, 7))
                .activity("mining")
                .build();
        holdUntil(harness, mining, current -> "mining".equals(current.director.settled().activity()), 8_000L);

        ContextSnapshot forest = Snapshots.builder()
                .timeOfDay("night")
                .weather("rain")
                .structures(new StructureSighting("minecraft:village", 3, 7))
                .activity("mining")
                .biomeId("minecraft:forest")
                .build();
        holdUntil(
                harness,
                forest,
                current -> "minecraft:forest".equals(current.director.settled().biomeId()),
                30_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(requests, harness.library.requests.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(TransitionMode.START, harness.audio.lastOptions().transition());
        assertEquals("minecraft:forest", harness.director.settled().biomeId());
        assertEquals("mining", harness.director.settled().activity());
    }

    @Test
    @DisplayName("Dimension and environment changes do not fade combat music")
    void combatMusicStaysThroughDimensionAndEnvironment() {
        DirectorHarness harness = playingSurface(COMBAT_SEED);
        harness.observe(combatSnapshot(harness));
        assertEquals(PlaybackPriority.COMBAT, lastRequest(harness).priority());
        assertCombatOrBossHeld(harness, netherCombat(harness), caveCombat(harness));
    }

    @Test
    @DisplayName("Dimension and environment changes do not fade boss music")
    void bossMusicStaysThroughDimensionAndEnvironment() {
        DirectorHarness harness = playingSurface(BOSS_SEED);
        ContextSnapshot boss = Snapshots.builder().bossBarVisible(true).build();
        harness.observe(boss);
        harness.hold(boss, ContextStabilizer.BOSS_HOLD_MILLIS);
        assertEquals(PlaybackPriority.BOSS, lastRequest(harness).priority());
        assertCombatOrBossHeld(harness, netherBoss(), caveBoss());
    }

    @Test
    @DisplayName("Continuous stark fade uses the existing 0-3 s silence draw")
    void continuousStarkFadeUsesExistingDraw() {
        assertSilenceGap(CONTINUOUS_SEED, MusicFrequency.CONTINUOUS);
    }

    @Test
    @DisplayName("Balanced stark fade uses the existing silence-gap draw")
    void balancedStarkFadeUsesExistingDraw() {
        assertSilenceGap(BALANCED_SEED, MusicFrequency.BALANCED);
    }

    @Test
    @DisplayName("Sparse stark fade uses the existing silence-gap draw")
    void sparseStarkFadeUsesExistingDraw() {
        assertSilenceGap(SPARSE_SEED, MusicFrequency.SPARSE);
    }

    @Test
    @DisplayName("A silence gap under 3 s waits out the fade before the next ambient start")
    void shortSilenceGapWaitsForFadeBeforeNextAmbientStart() {
        DirectorHarness harness = new DirectorHarness(
                SHORT_GAP_SEED, libraryOnly(MusicFrequency.CONTINUOUS));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        int requests = harness.library.requests.size();
        int plays = harness.audio.plays.size();

        ContextSnapshot nether = nether();
        harness.observe(nether);

        long gap = harness.director.cooldownDurationMillis();
        assertEquals(expectedSilenceGap(SHORT_GAP_SEED, MusicFrequency.CONTINUOUS), gap);
        assertTrue(gap > 0L && gap < fadeOutMillis(harness), "gap " + gap);
        assertEquals(requests, harness.library.requests.size());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(1, harness.audio.fades.size());
        assertEquals(fadeOutMillis(harness), harness.audio.fades.get(0).fadeMillis());
        assertEquals(FadeReason.TRACK_END, harness.audio.fades.get(0).reason());

        harness.hold(nether, fadeOutMillis(harness) - 1_000L);
        assertEquals(requests, harness.library.requests.size());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(gap, harness.director.cooldownDurationMillis());
        assertEquals(null, harness.audio.currentTrackId);

        harness.hold(nether, 1_000L);
        assertEquals(requests + 1, harness.library.requests.size());
        assertEquals(plays, harness.audio.plays.size() - (harness.director.waitingForEntryDelay() ? 0 : 1));
        TrackRequest next = lastRequest(harness);
        assertEquals("the_nether", next.context().dimension());
        assertEquals("minecraft:nether_wastes", next.context().biomeId());
        assertEquals(PlaybackPriority.AMBIENT, next.priority());
        assertEquals(gap, harness.director.cooldownDurationMillis());
    }

    @Test
    @DisplayName("Idle dimension changes still hard-start and idle environment changes still roll")
    void idleDimensionAndEnvironmentKeepStartBehavior() {
        for (long seed = 1L; seed <= 20L; seed++) {
            DirectorHarness harness = idle(seed);
            harness.observe(nether());
            assertEquals(MusicDirectorState.PLAYING, harness.director.state(), "seed " + seed);
        }

        int plays = 0;
        for (long seed = 1L; seed <= 40L; seed++) {
            boolean expectPlay = expectIdleEnvironmentStart(seed);
            DirectorHarness harness = idle(seed);
            ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
            harness.observe(cave);
            harness.hold(cave, ContextStabilizer.UNDERGROUND_DWELL_MAX_MILLIS);
            boolean played = harness.director.state() == MusicDirectorState.PLAYING;
            assertEquals(expectPlay, played, "seed " + seed);
            if (played) {
                plays++;
            }
        }
        assertTrue(plays > 0 && plays < 40, "soft-trigger plays " + plays);
    }

    @Test
    @DisplayName("Dimension and environment changes during cooldown do not start playback")
    void cooldownKeepsTodayStartBehavior() {
        DirectorHarness dimension = playingSurface(COOLDOWN_SEED);
        dimension.finishCurrentTrack();
        assertEquals(MusicDirectorState.COOLDOWN, dimension.director.state());
        int plays = dimension.audio.plays.size();
        int requests = dimension.library.requests.size();
        dimension.observe(nether());
        assertEquals(MusicDirectorState.COOLDOWN, dimension.director.state());
        assertEquals(plays, dimension.audio.plays.size());
        assertEquals(requests, dimension.library.requests.size());
        assertTrue(dimension.audio.fades.isEmpty());

        DirectorHarness environment = playingSurface(COOLDOWN_SEED + 1L);
        environment.finishCurrentTrack();
        int environmentPlays = environment.audio.plays.size();
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        environment.observe(cave);
        environment.hold(cave, ContextStabilizer.UNDERGROUND_DWELL_MAX_MILLIS);
        assertEquals(MusicDirectorState.COOLDOWN, environment.director.state());
        assertEquals(environmentPlays, environment.audio.plays.size());
        assertTrue(environment.audio.fades.isEmpty());
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, environment.director.settled().environment());
    }

    @Test
    @DisplayName("Configured fade-out duration controls dimension and underground fades")
    void configuredFadeOutDurationControlsStarkAndUndergroundFades() {
        DirectorHarness dimension = new DirectorHarness(
                DIMENSION_SEED, libraryOnly(MusicFrequency.BALANCED).withFadeOutMillis(4_000L));
        dimension.finishWarmup();
        dimension.completeEntryDelay();
        dimension.observe(nether());
        assertEquals(4_000L, dimension.audio.fades.get(0).fadeMillis());

        DirectorHarness underground = playingSurface(CAVE_SEED);
        underground.director.updateSettings(libraryOnly(MusicFrequency.BALANCED).withFadeOutMillis(8_000L));
        holdPlayFloor(underground);
        underground.observe(nether());
        startAfterCooldown(underground, nether());
        underground.completeEntryDelay();
        holdPlayFloor(underground);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        ContextSnapshot netherCave = Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .environment(ContextFingerprint.ENVIRONMENT_CAVE)
                .build();
        underground.observe(netherCave);
        underground.hold(netherCave, ContextStabilizer.UNDERGROUND_DWELL_MILLIS);
        assertEquals(8_000L, underground.audio.fades.get(underground.audio.fades.size() - 1).fadeMillis());
        assertEquals(cave.environment(), underground.director.settled().environment());
    }

    @Test
    @DisplayName("UNDERGROUND_CHANGE does not preempt before 10 s dwell or 50 s elapsed play")
    void undergroundChangeDoesNotPreemptBeforeDwellOrPlayFloor() {
        DirectorHarness harness = playingSurface(CAVE_SEED);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        String trackId = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();

        harness.observe(cave);
        harness.hold(cave, 9_000L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.director.settled().environment());

        harness.hold(cave, 1_000L);
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, harness.director.settled().environment());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(cave, MusicDirector.AMBIENT_MIN_PLAY_MILLIS - 10_000L - 1_000L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(cave, 1_000L);
        assertStarkFade(harness, 0, plays, harness.library.requests.size());
    }

    @Test
    @DisplayName("Entering a cave at 30 s and staying defers the fade until 50 s")
    void caveAtThirtySecondsDefersFadeUntilFiftySeconds() {
        DirectorHarness harness = playingSurface(CAVE_SEED);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        String trackId = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();

        harness.hold(Snapshots.plains(), 30_000L);
        harness.observe(cave);
        harness.hold(cave, ContextStabilizer.UNDERGROUND_DWELL_MILLIS);
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, harness.director.settled().environment());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(cave, 9_000L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(cave, 1_000L);
        assertStarkFade(harness, 0, plays, requests);
        assertEquals(0, harness.generation.requests.size());
    }

    @Test
    @DisplayName("Returning to surface before 50 s cancels the deferred underground fade")
    void returningToSurfaceBeforeFiftySecondsCancelsDeferredFade() {
        DirectorHarness harness = playingSurface(SURFACE_SEED);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        String trackId = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();

        harness.hold(Snapshots.plains(), 30_000L);
        harness.observe(cave);
        harness.hold(cave, ContextStabilizer.UNDERGROUND_DWELL_MILLIS);
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, harness.director.settled().environment());
        assertTrue(harness.audio.fades.isEmpty());

        harness.observe(Snapshots.plains());
        harness.hold(Snapshots.plains(), 5_000L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(Snapshots.plains(), 20_000L);
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.director.settled().environment());
    }

    @Test
    @DisplayName("Pause freezes the ambient play floor and underground dwell")
    void pauseFreezesPlayFloorAndUndergroundDwell() {
        DirectorHarness harness = playingSurface(CAVE_SEED);
        ContextSnapshot cave = environment(ContextFingerprint.ENVIRONMENT_CAVE);
        ContextSnapshot pausedCave = Snapshots.builder()
                .environment(ContextFingerprint.ENVIRONMENT_CAVE)
                .paused(true)
                .build();
        String trackId = harness.audio.currentTrackId;

        harness.hold(Snapshots.plains(), 30_000L);
        harness.observe(cave);
        harness.hold(cave, 4_000L);
        harness.hold(pausedCave, 20_000L);
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.director.settled().environment());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(cave, 6_000L);
        assertEquals(ContextFingerprint.ENVIRONMENT_CAVE, harness.director.settled().environment());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(pausedCave, 15_000L);
        assertTrue(harness.audio.fades.isEmpty());

        harness.hold(cave, 10_000L);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(1, harness.audio.fades.size());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, harness.audio.fades.get(0).fadeMillis());
    }

    @Test
    @DisplayName("A stark shift during entry delay cancels the pending start and fades out")
    void starkShiftDuringEntryDelayCancelsPendingStart() {
        DirectorHarness harness = new DirectorHarness(ENTRY_DELAY_SEED, libraryOnly(MusicFrequency.BALANCED));
        harness.finishWarmup();
        assertTrue(harness.director.waitingForEntryDelay(), "fixed seed must leave a pending start");
        assertTrue(harness.audio.plays.isEmpty());
        int requests = harness.library.requests.size();

        harness.observe(nether());

        assertFalse(harness.director.waitingForEntryDelay());
        assertStarkFade(harness, 0, 0, requests);
        assertEquals(0, harness.audio.plays.size());
        assertTrue(harness.director.cooldownDurationMillis() > fadeOutMillis(harness));
    }

    private static void assertEnvironmentFade(
            DirectorHarness harness, ContextSnapshot next, String settledEnvironment) {
        holdPlayFloor(harness);
        int plays = harness.audio.plays.size();
        int requests = harness.library.requests.size();
        int fades = harness.audio.fades.size();
        String before = harness.director.settled().environment();

        harness.observe(next);
        harness.hold(next, 9_000L);
        assertEquals(fades, harness.audio.fades.size());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(before, harness.director.settled().environment());

        harness.hold(next, 1_000L);
        assertStarkFade(harness, fades, plays, requests);
        assertEquals(settledEnvironment, harness.director.settled().environment());
        assertQuietThroughFade(harness, next, plays, requests);

        TrackRequest started = startAfterCooldown(harness, next);
        assertEquals(settledEnvironment, started.context().environment());
        assertEquals(PlaybackPriority.AMBIENT, started.priority());
    }

    private static void assertBriefReturnDoesNotFade(long seed, String dippedEnvironment) {
        DirectorHarness harness = playingSurface(seed);
        String trackId = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        ContextSnapshot dipped = environment(dippedEnvironment);

        harness.observe(dipped);
        harness.hold(dipped, 2_000L);
        harness.observe(Snapshots.plains());
        harness.hold(Snapshots.plains(), ContextStabilizer.UNDERGROUND_DWELL_MAX_MILLIS + 1_000L);

        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertTrue(harness.audio.fades.isEmpty());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.director.settled().environment());
        assertFalse(harness.director.settled().underground());
    }

    private static void assertCombatOrBossHeld(
            DirectorHarness harness, ContextSnapshot dimensionShift, ContextSnapshot environmentShift) {
        String trackId = harness.audio.currentTrackId;
        int plays = harness.audio.plays.size();
        int fades = harness.audio.fades.size();
        assertTrue(harness.director.looping());

        harness.observe(dimensionShift);
        assertHeld(harness, trackId, plays, fades);

        harness.hold(environmentShift, ContextStabilizer.UNDERGROUND_DWELL_MAX_MILLIS + 1_000L);
        assertHeld(harness, trackId, plays, fades);
        assertTrue(harness.director.looping());
        assertTrue(harness.audio.looping);
    }

    private static void assertHeld(DirectorHarness harness, String trackId, int plays, int fades) {
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(trackId, harness.audio.currentTrackId);
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(fades, harness.audio.fades.size());
        assertEquals(TransitionMode.CROSSFADE, harness.audio.lastOptions().transition());
    }

    private static void assertSilenceGap(long seed, MusicFrequency frequency) {
        DirectorHarness harness = new DirectorHarness(seed, libraryOnly(frequency));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());

        harness.observe(nether());

        long gap = harness.director.cooldownDurationMillis();
        assertEquals(expectedSilenceGap(seed, frequency), gap);
        assertEquals(1, harness.audio.fades.size());
        assertEquals(fadeOutMillis(harness), harness.audio.fades.get(0).fadeMillis());
        assertEquals(FadeReason.TRACK_END, harness.audio.fades.get(0).reason());
        if (frequency == MusicFrequency.CONTINUOUS) {
            assertTrue(gap >= 0L && gap <= PacingPolicy.CONTINUOUS_MAX_MILLIS);
        } else {
            assertTrue(gap > PacingPolicy.CONTINUOUS_MAX_MILLIS);
        }
    }

    private static void assertStarkFade(DirectorHarness harness, int fadesBefore, int plays, int requests) {
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertFalse(harness.director.waitingForEntryDelay());
        assertEquals(fadesBefore + 1, harness.audio.fades.size());
        FakeAudioPlayback.FadeCall fade = harness.audio.fades.get(harness.audio.fades.size() - 1);
        assertEquals(fadeOutMillis(harness), fade.fadeMillis());
        assertEquals(DirectorSettings.DEFAULT_FADE_OUT_MILLIS, fade.fadeMillis());
        assertEquals(FadeReason.TRACK_END, fade.reason());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(requests, harness.library.requests.size());
        assertEquals(null, harness.audio.currentTrackId);
    }

    private static void assertQuietThroughFade(
            DirectorHarness harness, ContextSnapshot settled, int plays, int requests) {
        harness.hold(settled, fadeOutMillis(harness));
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        assertEquals(plays, harness.audio.plays.size());
        assertEquals(requests, harness.library.requests.size());
    }

    private static TrackRequest startAfterCooldown(DirectorHarness harness, ContextSnapshot settled) {
        int requests = harness.library.requests.size();
        long remaining = harness.director.cooldownDurationMillis() - harness.director.cooldownElapsedMillis();
        if (remaining > 0L) {
            harness.hold(settled, remaining);
        }
        assertEquals(requests + 1, harness.library.requests.size());
        return lastRequest(harness);
    }

    private static DirectorHarness playingInEnvironment(long seed, String startingEnvironment) {
        DirectorHarness harness = playingSurface(seed);
        holdPlayFloor(harness);
        ContextSnapshot starting = environment(startingEnvironment);
        harness.observe(starting);
        harness.hold(starting, ContextStabilizer.UNDERGROUND_DWELL_MILLIS);
        assertEquals(MusicDirectorState.COOLDOWN, harness.director.state());
        startAfterCooldown(harness, starting);
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(startingEnvironment, harness.director.settled().environment());
        return harness;
    }

    private static void holdUntil(
            DirectorHarness harness,
            ContextSnapshot snapshot,
            Predicate<DirectorHarness> done,
            long capMillis) {
        harness.observe(snapshot);
        long held = 0L;
        while (!done.test(harness) && held < capMillis) {
            harness.hold(snapshot, 1_000L);
            held += 1_000L;
        }
        assertTrue(done.test(harness), "did not settle within " + capMillis);
    }

    private static boolean expectIdleEnvironmentStart(long seed) {
        Random random = SeededRandom.of(seed);
        random.nextInt(100);
        return random.nextDouble() < DirectorSettings.DEFAULT_SOFT_TRIGGER_ROLL;
    }

    private static long expectedSilenceGap(long seed, MusicFrequency frequency) {
        Random random = SeededRandom.of(seed);
        random.nextInt(100);
        int fadeSpan = (int) (MusicDirector.AMBIENT_FADE_MAX_MILLIS - MusicDirector.AMBIENT_FADE_MIN_MILLIS);
        int delaySpan = (int) (MusicDirector.AMBIENT_DELAY_MAX_MILLIS - MusicDirector.AMBIENT_DELAY_MIN_MILLIS);
        random.nextInt(fadeSpan + 1);
        random.nextInt(delaySpan + 1);
        return new PacingPolicy(random).drawSilenceGapMillis(frequency);
    }

    private static void holdPlayFloor(DirectorHarness harness) {
        harness.hold(harness.current, MusicDirector.AMBIENT_MIN_PLAY_MILLIS);
    }

    private static long fadeOutMillis(DirectorHarness harness) {
        return harness.director.settings().fadeOutMillis();
    }

    private static DirectorHarness playingSurface(long seed) {
        DirectorHarness harness = new DirectorHarness(seed, libraryOnly(MusicFrequency.BALANCED));
        harness.finishWarmup();
        harness.completeEntryDelay();
        assertEquals(MusicDirectorState.PLAYING, harness.director.state());
        assertEquals(ContextFingerprint.ENVIRONMENT_SURFACE, harness.director.settled().environment());
        return harness;
    }

    private static DirectorHarness idle(long seed) {
        DirectorHarness harness = new DirectorHarness(seed, libraryOnly(MusicFrequency.BALANCED));
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        assertEquals(MusicDirectorState.IDLE, harness.director.state());
        return harness;
    }

    private static DirectorSettings libraryOnly(MusicFrequency frequency) {
        return DirectorSettings.defaults()
                .withMusicFrequency(frequency)
                .withGenerationFrequency(0);
    }

    private static ContextSnapshot nether() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .build();
    }

    private static ContextSnapshot environment(String environment) {
        return Snapshots.builder().environment(environment).build();
    }

    private static ContextSnapshot combatSnapshot(DirectorHarness harness) {
        return Snapshots.builder()
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }

    private static ContextSnapshot netherCombat(DirectorHarness harness) {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }

    private static ContextSnapshot caveCombat(DirectorHarness harness) {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .environment(ContextFingerprint.ENVIRONMENT_CAVE)
                .lastDamageTakenMillis(harness.clock.millis())
                .hostileNearby()
                .build();
    }

    private static ContextSnapshot netherBoss() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .bossBarVisible(true)
                .build();
    }

    private static ContextSnapshot caveBoss() {
        return Snapshots.builder()
                .dimension("the_nether")
                .biomeId("minecraft:nether_wastes")
                .environment(ContextFingerprint.ENVIRONMENT_CAVE)
                .bossBarVisible(true)
                .build();
    }

    private static TrackRequest lastRequest(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1);
    }
}
