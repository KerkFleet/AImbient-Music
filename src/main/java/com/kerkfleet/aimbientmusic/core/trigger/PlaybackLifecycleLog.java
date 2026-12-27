package com.kerkfleet.aimbientmusic.core.trigger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.foundation.LogSanitizer;

/**
 * Concise INFO lines for playback lifecycle events.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class PlaybackLifecycleLog {

    static final String SOURCE_SAVED = "saved";
    static final String SOURCE_GENERATED = "generated";

    private static final Logger LOGGER = LogManager.getLogger(PlaybackLifecycleLog.class);

    private PlaybackLifecycleLog() {
    }

    static void start(String trackId, PlaybackPriority lane, String source) {
        LOGGER.info(
                "Playback start track={} lane={} source={}",
                LogSanitizer.sanitize(trackId),
                laneName(lane),
                source == null ? SOURCE_SAVED : source);
    }

    static void stop(String trackId, String reason) {
        LOGGER.info(
                "Playback stop track={} reason={}",
                LogSanitizer.sanitize(trackId),
                reason == null ? "unknown" : reason);
    }

    static void fadeOut(String reason, long durationMillis) {
        LOGGER.info(
                "Playback fade-out reason={} duration_ms={}",
                reason == null ? "unknown" : reason,
                durationMillis);
    }

    static void crossfade(String trackId, String reason, long durationMillis) {
        LOGGER.info(
                "Playback crossfade track={} reason={} duration_ms={}",
                LogSanitizer.sanitize(trackId),
                reason == null ? "unknown" : reason,
                durationMillis);
    }

    static void loopWrap(String trackId, int completed) {
        LOGGER.info(
                "Playback loop wrap track={} completed={}",
                LogSanitizer.sanitize(trackId),
                completed);
    }

    static void loopThree(String trackId, long loopLengthMillis, long fadeOutMillis) {
        LOGGER.info(
                "Playback loop 3 track={} loop_length_ms={} fade_out_ms={}",
                LogSanitizer.sanitize(trackId),
                loopLengthMillis,
                fadeOutMillis);
    }

    static void loopCapRotation(PlaybackPriority lane, long breatherMillis) {
        LOGGER.info(
                "Playback loop-cap rotation lane={} breather_ms={}",
                laneName(lane),
                breatherMillis);
    }

    static void combatCooldown(String kind, long durationMillis) {
        LOGGER.info(
                "Combat cooldown kind={} duration_ms={}",
                kind == null ? "unknown" : kind,
                durationMillis);
    }

    static void generationWait(PlaybackPriority lane, long timeoutMillis) {
        LOGGER.info(
                "Generation wait lane={} timeout_ms={}",
                laneName(lane),
                timeoutMillis);
    }

    static void generationWaitTimeoutFallback(String trackId) {
        LOGGER.info(
                "Generation wait timeout fallback track={}",
                LogSanitizer.sanitize(trackId));
    }

    static void generationWaitFallback(String trackId) {
        LOGGER.info(
                "Generation wait fallback track={}",
                LogSanitizer.sanitize(trackId));
    }

    private static String laneName(PlaybackPriority lane) {
        return lane == null ? "unknown" : lane.name();
    }
}
