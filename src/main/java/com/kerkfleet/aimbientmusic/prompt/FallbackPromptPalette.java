package com.kerkfleet.aimbientmusic.prompt;

import java.util.ArrayList;
import java.util.List;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;

/**
 * Fixed musical palettes for the deterministic fallback prompt.
 *
 * Lane, biome or tag, environment, time, and weather each contribute genre,
 * instrument, tempo, or mood cues. Combat and boss lanes use dedicated intense
 * instrumentation and drop calm ambient instruments and cues. Palette text does
 * not say {@code instrumental} and does not use raw terrain or climate
 * placeholders.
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
        boolean intense = intenseLane(context);
        BiomeCategory category = PromptVocabulary.categoryOf(context.biomeId(), context.biomeTags());
        Tone tone = intense ? intenseTone(category, context.nearBoss()) : tone(category);
        List<String> parts = new ArrayList<>();
        parts.add(lane.genre + " scored with " + tone.instruments);
        parts.add(environmentCue(context, intense));
        add(parts, timeCue(context.timeOfDay(), intense));
        add(parts, weatherCue(context.weather(), intense));
        add(parts, temperatureCue(context.biomeTemperature(), intense));
        add(parts, precipitationCue(context.biomePrecipitation(), intense));
        if (!intense) {
            add(parts, moonCue(context.moonPhase()));
        }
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

    private static boolean intenseLane(ContextFingerprint context) {
        return context.nearBoss() || context.inCombat();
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

    private static Tone intenseTone(BiomeCategory category, boolean boss) {
        if (category == null) {
            return boss ? Tone.BOSS_DEFAULT : Tone.COMBAT_DEFAULT;
        }
        if (boss) {
            return bossTone(category);
        }
        return combatTone(category);
    }

    private static Tone combatTone(BiomeCategory category) {
        return switch (category) {
            case FOREST -> new Tone("driving percussion, tense strings, and brass hits", "D minor");
            case JUNGLE -> new Tone("driving tribal drums, tense strings, and low brass", "E minor");
            case PLAINS -> new Tone("driving snare, tense strings, and brass stabs", "G minor");
            case SAVANNA -> new Tone("driving war drums, tense strings, and brass hits", "A minor");
            case DESERT -> new Tone("driving frame drums, low brass, and tense strings", "D minor");
            case FROZEN -> new Tone("driving percussion, icy brass, and tense strings", "B minor");
            case MOUNTAIN -> new Tone("driving timpani, brass hits, and tense strings", "E minor");
            case WATER -> new Tone("driving percussion, tense strings, and low synths", "A minor");
            case SWAMP -> new Tone("driving toms, low brass, and tense strings", "F minor");
            case UNDERGROUND -> new Tone(
                    "driving percussion, low synths, and dark orchestral hits", "D minor");
            case NETHER -> new Tone("driving taiko, low brass, and dark synths", "C minor");
            case END -> new Tone("driving percussion, dark orchestral hits, and low synths", "F minor");
            case UNKNOWN -> Tone.COMBAT_DEFAULT;
        };
    }

    private static Tone bossTone(BiomeCategory category) {
        return switch (category) {
            case FOREST -> new Tone("dark orchestral hits, low brass, and tense strings", "D minor");
            case JUNGLE -> new Tone("dark orchestral hits, tribal drums, and low brass", "E minor");
            case PLAINS -> new Tone("dark orchestral hits, brass stabs, and tense strings", "G minor");
            case SAVANNA -> new Tone("dark orchestral hits, war drums, and low brass", "A minor");
            case DESERT -> new Tone("dark orchestral hits, low brass, and driving percussion", "D minor");
            case FROZEN -> new Tone("dark orchestral hits, icy brass, and low synths", "B minor");
            case MOUNTAIN -> new Tone("dark orchestral hits, french horn, and timpani", "E minor");
            case WATER -> new Tone("dark orchestral hits, low synths, and tense strings", "A minor");
            case SWAMP -> new Tone("dark orchestral hits, low brass, and driving toms", "F minor");
            case UNDERGROUND -> new Tone(
                    "dark orchestral hits, low synths, and heavy percussion", "D minor");
            case NETHER -> new Tone("dark orchestral hits, low brass, and taiko", "C minor");
            case END -> new Tone("dark orchestral hits, low synths, and heavy percussion", "F minor");
            case UNKNOWN -> Tone.BOSS_DEFAULT;
        };
    }

    private static String environmentCue(ContextFingerprint context, boolean intense) {
        if (ContextFingerprint.ENVIRONMENT_UNDERWATER.equals(context.environment())) {
            return intense ? "driving percussion under heavy water" : "muffled underwater harp";
        }
        if (context.underground()
                || ContextFingerprint.ENVIRONMENT_CAVE.equals(context.environment())) {
            return intense ? "driving low percussion and dark echoes" : "low drones and soft echoes";
        }
        return intense ? "tense driving strings" : "airy strings";
    }

    private static String timeCue(String raw, boolean intense) {
        return switch (ContextPromptBuilder.sanitizeId(raw)) {
            case "dawn" -> intense ? "urgent dawn drive" : "hopeful dawn mood";
            case "day" -> intense ? "driving day tension" : "bright day mood";
            case "dusk" -> intense ? "tense dusk drive" : "wistful dusk mood";
            case "night" -> intense ? "tense night drive" : "still night mood";
            default -> "";
        };
    }

    private static String weatherCue(String raw, boolean intense) {
        return switch (ContextPromptBuilder.sanitizeId(raw)) {
            case "clear" -> intense ? "crisp brass stabs" : "clear bell tones";
            case "rain" -> intense ? "driving rain percussion" : "rainy brushed piano";
            case "snow" -> intense ? "icy brass hits" : "snowy celesta shimmer";
            case "thunderstorm" -> "stormy low drums";
            default -> "";
        };
    }

    private static String temperatureCue(Double temperature, boolean intense) {
        if (temperature == null || temperature.isNaN()) {
            return "";
        }
        if (temperature.doubleValue() < COLD_BELOW) {
            return intense ? "icy brass hits" : "icy glass tones";
        }
        if (temperature.doubleValue() >= WARM_AT_OR_ABOVE) {
            return intense ? "searing brass hits" : "sunlit warm guitar";
        }
        return intense ? "taut midrange strings" : "even tempered piano";
    }

    private static String moonCue(Integer moonPhase) {
        if (moonPhase == null) {
            return "";
        }
        return PromptVocabulary.safe(PromptVocabulary.MOON_PHASE_CUES.get(moonPhase));
    }

    private static String precipitationCue(String precipitation, boolean intense) {
        return switch (precipitation == null ? "" : precipitation) {
            case "none" -> intense ? "dry driving percussion" : "dry plucked strings";
            case "rain" -> intense ? "driving rain drums" : "showery finger piano";
            case "snow" -> intense ? "icy driving percussion" : "flurried celesta";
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
        private static final Tone COMBAT_DEFAULT = new Tone(
                "driving percussion, tense strings, and low brass",
                "C minor");
        private static final Tone BOSS_DEFAULT = new Tone(
                "dark orchestral hits, low brass, and driving percussion",
                "C minor");
    }
}
