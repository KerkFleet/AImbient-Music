package com.kerkfleet.aimbientmusic.library.select;

import java.nio.file.Path;
import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.LibraryTrack;
import com.kerkfleet.aimbientmusic.domain.models.PlaybackPriority;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Shared fingerprints and tracks for selector tests.
 */
final class SelectorFixtures {

    private SelectorFixtures() {
    }

    static ContextFingerprint forestDay() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    static ContextFingerprint desertNight() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:desert",
                Set.of("desert"),
                false,
                "night",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    static ContextFingerprint cave() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:dripstone_caves",
                Set.of("cave"),
                true,
                "day",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    static ContextFingerprint combat() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "combat",
                true,
                false,
                null);
    }

    static ContextFingerprint boss() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "clear",
                "boss",
                true,
                true,
                null);
    }

    static ContextFingerprint untagged() {
        return new ContextFingerprint("", "", Set.of(), false, "", "", "", false, false, null);
    }

    static ContextFingerprint forestDayRain() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "day",
                "rain",
                "exploring",
                false,
                false,
                null);
    }

    static ContextFingerprint forestNightRain() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "night",
                "rain",
                "exploring",
                false,
                false,
                null);
    }

    static ContextFingerprint forestNightRainMining() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                false,
                "night",
                "rain",
                "mining",
                false,
                false,
                null);
    }

    static ContextFingerprint forestNightRainMiningCave() {
        return new ContextFingerprint(
                "overworld",
                "minecraft:forest",
                Set.of("forest"),
                true,
                "night",
                "rain",
                "mining",
                false,
                false,
                null);
    }

    static ContextFingerprint netherMismatch() {
        return new ContextFingerprint(
                "nether",
                "minecraft:nether_wastes",
                Set.of("nether"),
                true,
                "night",
                "rain",
                "mining",
                true,
                true,
                "fortress");
    }

    static TrackRequest ambient(ContextFingerprint context, TrackLengthBucket bucket) {
        return new TrackRequest(context, bucket, PlaybackPriority.AMBIENT, false);
    }

    static TrackRequest combatRequest() {
        return new TrackRequest(combat(), TrackLengthBucket.MEDIUM, PlaybackPriority.COMBAT, false);
    }

    static TrackRequest bossRequest() {
        return new TrackRequest(boss(), TrackLengthBucket.MEDIUM, PlaybackPriority.BOSS, false);
    }

    static LibraryTrack track(String id, ContextFingerprint tags, TrackLengthBucket bucket) {
        long duration = switch (bucket) {
            case SHORT -> 50_000L;
            case MEDIUM -> 100_000L;
            case LONG -> 160_000L;
            case EXTENDED -> 270_000L;
        };
        return new LibraryTrack(
                id,
                Path.of(id + ".ogg"),
                duration,
                bucket,
                tags,
                false,
                true);
    }
}
