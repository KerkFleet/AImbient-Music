package com.kerkfleet.aimbientmusic.core.trigger;

import com.kerkfleet.aimbientmusic.domain.models.NoGeneration;

/**
 * Fake-clock driver for {@link MusicDirector} tests.
 */
final class DirectorHarness {

    final MutableClock clock;
    final FakeTrackLibrary library;
    final FakeAudioPlayback audio;
    final FakeGenerationPort generation;
    final MusicDirector director;
    ContextSnapshot current = Snapshots.plains();

    DirectorHarness(long seed) {
        this(seed, DirectorSettings.defaults(), new FakeGenerationPort());
    }

    DirectorHarness(long seed, DirectorSettings settings) {
        this(seed, settings, new FakeGenerationPort());
    }

    DirectorHarness(long seed, DirectorSettings settings, FakeGenerationPort generation) {
        this(seed, settings, generation, CombatIntensity.DEFAULT);
    }

    DirectorHarness(long seed, CombatIntensity intensity) {
        this(seed, DirectorSettings.defaults(), new FakeGenerationPort(), intensity);
    }

    DirectorHarness(long seed, DirectorSettings settings, CombatIntensity intensity) {
        this(seed, settings, new FakeGenerationPort(), intensity);
    }

    DirectorHarness(
            long seed,
            DirectorSettings settings,
            FakeGenerationPort generation,
            CombatIntensity intensity) {
        this.clock = new MutableClock(0L);
        this.library = new FakeTrackLibrary();
        this.audio = new FakeAudioPlayback();
        this.generation = generation;
        this.director = new MusicDirector(
                clock, SeededRandom.of(seed), library, audio, generation, settings, intensity);
    }

    static DirectorHarness withNoGeneration(long seed) {
        DirectorHarness harness = new DirectorHarness(seed);
        return harness;
    }

    void observe(ContextSnapshot snapshot) {
        current = snapshot;
        director.onTick(snapshot);
    }

    void hold(ContextSnapshot snapshot, long durationMillis) {
        long remaining = durationMillis;
        while (remaining > 0L) {
            long step = Math.min(1_000L, remaining);
            clock.advance(step);
            observe(snapshot);
            remaining -= step;
        }
    }

    void holdCurrent(long durationMillis) {
        hold(current, durationMillis);
    }

    void finishWarmup() {
        observe(Snapshots.plains());
        hold(Snapshots.plains(), DirectorSettings.DEFAULT_WARMUP_MILLIS);
    }

    void finishWarmupWithoutAmbient() {
        library.matchAvailable = false;
        finishWarmup();
    }

    void completeEntryDelay() {
        if (director.waitingForEntryDelay()) {
            ContextSnapshot resume = current.paused()
                    ? Snapshots.builder()
                            .sessionId(current.sessionId())
                            .dimension(current.dimension())
                            .biomeId(current.biomeId())
                            .underground(current.underground())
                            .activity(current.activity())
                            .timeOfDay(current.timeOfDay())
                            .weather(current.weather())
                            .paused(false)
                            .build()
                    : current;
            hold(resume, director.entryDelayDurationMillis());
        }
    }

    void finishCurrentTrack() {
        completeEntryDelay();
        audio.finishCurrent();
        observe(current);
    }

    void holdUntilForest(ContextSnapshot forest) {
        holdUntilBiome(forest, "minecraft:forest");
    }

    void holdUntilBiome(ContextSnapshot snapshot, String biomeId) {
        long held = 0L;
        while (!biomeId.equals(director.settled().biomeId()) && held < 30_000L) {
            hold(snapshot, 1_000L);
            held += 1_000L;
        }
    }

    MusicDirector directorWithNoGeneration(long seed) {
        return new MusicDirector(
                clock,
                SeededRandom.of(seed),
                library,
                audio,
                new NoGeneration(),
                DirectorSettings.defaults());
    }
}
