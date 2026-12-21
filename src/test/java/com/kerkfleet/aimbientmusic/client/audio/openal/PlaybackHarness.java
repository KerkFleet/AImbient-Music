package com.kerkfleet.aimbientmusic.client.audio.openal;

import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackOptions;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TransitionMode;

/**
 * Shared fixtures and a manually pumped playback instance for OpenAL tests.
 */
final class PlaybackHarness implements AutoCloseable {

    final FakeClock clock;
    final FakeOpenAlBinding al;
    final MutableVolumeSource volume;
    final RecordingListener listener;
    final OpenAlStreamingPlayback playback;

    PlaybackHarness() {
        this(StreamingSettings.defaults());
    }

    PlaybackHarness(StreamingSettings settings) {
        this(settings, VorbisStreamDecoder.factory());
    }

    PlaybackHarness(StreamingSettings settings, VorbisDecoderFactory decoderFactory) {
        this.clock = new FakeClock(1_000L);
        this.al = new FakeOpenAlBinding(clock);
        this.volume = new MutableVolumeSource(1.0f, 1.0f);
        this.listener = new RecordingListener();
        VorbisDecoderFactory decoders = decoderFactory == null
                ? VorbisStreamDecoder.factory()
                : decoderFactory;
        this.playback = new OpenAlStreamingPlayback(
                al,
                decoders,
                volume,
                clock,
                settings,
                true);
        this.playback.setListener(listener);
        this.playback.pump();
    }

    void play(String id, String fixture, PlaybackOptions options) {
        playback.play(track(id, fixture), options);
        playback.pump();
    }

    void advance(long millis) {
        clock.advance(millis);
        playback.pump();
    }

    static PlaybackOptions start(long fadeInMillis, long entryDelayMillis, boolean loop) {
        return new PlaybackOptions(TransitionMode.START, fadeInMillis, entryDelayMillis, loop);
    }

    static PlaybackOptions crossfade(long fadeInMillis) {
        return new PlaybackOptions(TransitionMode.CROSSFADE, fadeInMillis, 0L, true);
    }

    static LibraryTrack track(String id, String fixture) {
        return track(id, fixture, fixturePath(fixture));
    }

    static LibraryTrack track(String id, String fixture, Path file) {
        return new LibraryTrack(
                id,
                file,
                1_000L,
                TrackLengthBucket.SHORT,
                new ContextFingerprint(
                        "overworld",
                        "minecraft:plains",
                        Set.of(),
                        false,
                        "day",
                        "clear",
                        "exploring",
                        false,
                        false,
                        null),
                false,
                true);
    }

    static Path fixturePath(String name) {
        URL url = PlaybackHarness.class.getResource("/audio/" + name);
        if (url == null) {
            return Path.of("src/test/resources/audio").resolve(name).toAbsolutePath();
        }
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public void close() {
        playback.close();
    }
}
