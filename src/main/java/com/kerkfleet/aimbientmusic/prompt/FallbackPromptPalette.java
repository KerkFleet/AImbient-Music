package com.kerkfleet.aimbientmusic.prompt;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Fixed musical palettes for the deterministic fallback prompt.
 *
 * Lane, biome or tag, environment, time, and weather each contribute genre,
 * instrument, tempo, or mood cues. Palette text does not say
 * {@code instrumental} and does not use raw terrain or climate placeholders.
 */
final class FallbackPromptPalette {

    private static final double COLD_BELOW = 0.15d;
    private static final double WARM_AT_OR_ABOVE = 0.95d;

    private static final String STUDIO = "clean studio recording";

    private FallbackPromptPalette() {
    }

    /**
     * Musical cues for {@code context}, without a trailing period.
     *
     * @param context normalized fingerprint
     * @return genre, instruments, tempo, key, mood, and studio cues
     */
    static String describe(ContextFingerprint context) {
        Lane lane = lane(context);
        Tone tone = tone(PromptVocabulary.categoryOf(context.biomeId(), context.biomeTags()));
        List<String> parts = new ArrayList<>();
        parts.add(lane.genre + " scored with " + tone.instruments);
        parts.add(environmentCue(context));
        add(parts, timeCue(context.timeOfDay()));
        add(parts, weatherCue(context.weather()));
        add(parts, temperatureCue(context.biomeTemperature()));
        add(parts, precipitationCue(context.biomePrecipitation()));
        add(parts, moonCue(context.moonPhase()));
        if (context.nearSettlement()) {
            add(parts, PromptVocabulary.NEAR_SETTLEMENT_CUE);
        }
        if (context.raidActive()) {
            add(parts, PromptVocabulary.RAID_ACTIVE_CUE);
        }
        if (context.inDanger()) {
            add(parts, PromptVocabulary.IN_DANGER_CUE);
            add(parts, PromptVocabulary.safe(
                    PromptVocabulary.DANGER_REASON_CUES.get(context.dangerReason())));
        }
        parts.add(lane.bpm);
        parts.add(tone.key + " " + lane.mood);
        parts.add(STUDIO);
        return String.join(", ", parts);
    }

    private static Lane lane(ContextFingerprint context) {
        if (context.nearBoss()) {
            return new Lane("loop-friendly driving boss", "96 to 112 BPM", "ominous mood");
        }
        if (context.inCombat()) {
            return new Lane("loop-friendly driving combat", "124 to 138 BPM", "tense mood");
        }
        return new Lane("calm ambient", "64 to 76 BPM", "peaceful mood");
    }

    private static Tone tone(BiomeCategory category) {
        if (category == null) {
            return Tone.DEFAULT;
        }
        return switch (category) {
            case FOREST -> new Tone("nylon guitar, soft piano, and cello", "D major");
            case JUNGLE -> new Tone("marimba, hand drums, and bamboo flute", "E minor");
            case PLAINS -> new Tone("acoustic guitar, felt piano, and light strings", "G major");
            case SAVANNA -> new Tone("kalimba, djembe, and warm guitar", "A major");
            case DESERT -> new Tone("oud, frame drum, and sparse piano", "D minor");
            case FROZEN -> new Tone("celesta, glass tones, and muted strings", "B flat major");
            case MOUNTAIN -> new Tone("french horn, alpine flute, and wide strings", "E major");
            case WATER -> new Tone("harp, soft piano, and gentle pads", "A minor");
            case SWAMP -> new Tone("low clarinet, bowed bass, and damp piano", "F minor");
            case UNDERGROUND -> new Tone("deep drones, soft timpani, and distant piano", "D minor");
            case NETHER -> new Tone("low brass, taiko, and dark synth pads", "C minor");
            case END -> new Tone("crystal bells, hanging chimes, and soft synth pads", "F sharp minor");
            case UNKNOWN -> Tone.DEFAULT;
        };
    }

    private static String environmentCue(ContextFingerprint context) {
        if (ContextFingerprint.ENVIRONMENT_UNDERWATER.equals(context.environment())) {
            return "muffled underwater harp";
        }
        if (context.underground()
                || ContextFingerprint.ENVIRONMENT_CAVE.equals(context.environment())) {
            return "low drones and soft echoes";
        }
        return "airy strings";
    }

    private static String timeCue(String raw) {
        return switch (ContextPromptBuilder.sanitizeId(raw)) {
            case "dawn" -> "hopeful dawn mood";
            case "day" -> "bright day mood";
            case "dusk" -> "wistful dusk mood";
            case "night" -> "still night mood";
            default -> "";
        };
    }

    private static String weatherCue(String raw) {
        return switch (ContextPromptBuilder.sanitizeId(raw)) {
            case "clear" -> "clear bell tones";
            case "rain" -> "rainy brushed piano";
            case "snow" -> "snowy celesta shimmer";
            case "thunderstorm" -> "stormy low drums";
            default -> "";
        };
    }

    private static String temperatureCue(Double temperature) {
        if (temperature == null || temperature.isNaN()) {
            return "";
        }
        if (temperature.doubleValue() < COLD_BELOW) {
            return "icy glass tones";
        }
        if (temperature.doubleValue() >= WARM_AT_OR_ABOVE) {
            return "sunlit warm guitar";
        }
        return "even tempered piano";
    }

    private static String moonCue(Integer moonPhase) {
        if (moonPhase == null) {
            return "";
        }
        return PromptVocabulary.safe(PromptVocabulary.MOON_PHASE_CUES.get(moonPhase));
    }

    private static String precipitationCue(String precipitation) {
        return switch (precipitation == null ? "" : precipitation) {
            case "none" -> "dry plucked strings";
            case "rain" -> "showery finger piano";
            case "snow" -> "flurried celesta";
            default -> "";
        };
    }

    private static void add(List<String> parts, String phrase) {
        if (phrase != null && !phrase.isEmpty()) {
            parts.add(phrase);
        }
    }

    private record Lane(String genre, String bpm, String mood) {
    }

    private record Tone(String instruments, String key) {
        private static final Tone DEFAULT = new Tone(
                "soft piano, warm pads, and light strings",
                "C major");
    }
}
