package com.kerkfleet.aimbientmusic.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;

/**
 * Combat and boss fallback palettes stay intense; ambient palettes stay calm.
 */
class FallbackPromptPaletteTest {

    private static final List<String> CALM_CUES = List.of(
            "soft piano",
            "nylon guitar",
            "harp",
            "gentle pads",
            "clear bell tones",
            "still night mood",
            "idle rest",
            "mining",
            "full moon",
            "waning gibbous moon",
            "last quarter moon",
            "waning crescent moon",
            "new moon");

    private static final List<String> COMBAT_INTENSITY_TERMS = List.of(
            "driving percussion",
            "tense strings",
            "brass");

    private static final List<String> BOSS_INTENSITY_TERMS = List.of(
            "dark orchestral hits",
            "low brass");

    @Test
    @DisplayName("COMBAT prompts include dedicated combat instrumentation and intensity terms")
    void combatPromptsIncludeDedicatedIntenseInstrumentation() {
        String palette = FallbackPromptPalette.describe(combatForestNight());
        String prompt = ContextPromptBuilder.build(
                combatForestNight(), TrackLengthBucket.MEDIUM, false);
        assertTrue(palette.contains("loop-friendly driving combat"), palette);
        assertTrue(palette.contains("driving percussion, tense strings, and brass hits"), palette);
        assertTrue(palette.contains("124 to 138 BPM"), palette);
        assertTrue(palette.contains("tense mood"), palette);
        assertContainsAny(palette, COMBAT_INTENSITY_TERMS);
        assertTrue(prompt.contains("driving percussion"), prompt);
        assertTrue(prompt.contains("tense strings"), prompt);
        assertEquals(palette, FallbackPromptPalette.describe(combatForestNight()));
    }

    @Test
    @DisplayName("BOSS prompts include dedicated boss instrumentation and intensity terms")
    void bossPromptsIncludeDedicatedIntenseInstrumentation() {
        String palette = FallbackPromptPalette.describe(bossNetherDay());
        String prompt = ContextPromptBuilder.build(
                bossNetherDay(), TrackLengthBucket.LONG, true);
        assertTrue(palette.contains("loop-friendly driving boss"), palette);
        assertTrue(palette.contains("dark orchestral hits, low brass, and taiko"), palette);
        assertTrue(palette.contains("96 to 112 BPM"), palette);
        assertTrue(palette.contains("ominous mood"), palette);
        assertContainsAny(palette, BOSS_INTENSITY_TERMS);
        assertTrue(prompt.contains("dark orchestral hits"), prompt);
        assertTrue(prompt.contains("low brass"), prompt);
        assertEquals(palette, FallbackPromptPalette.describe(bossNetherDay()));
    }

    @Test
    @DisplayName("COMBAT prompts exclude listed calm ambient instruments and cues")
    void combatPromptsExcludeCalmAmbientCues() {
        assertExcludesCalmCues(FallbackPromptPalette.describe(combatCalmLeakContext()));
        assertExcludesCalmCues(ContextPromptBuilder.build(
                combatCalmLeakContext(), TrackLengthBucket.MEDIUM, true));
    }

    @Test
    @DisplayName("BOSS prompts exclude listed calm ambient instruments and cues")
    void bossPromptsExcludeCalmAmbientCues() {
        assertExcludesCalmCues(FallbackPromptPalette.describe(bossCalmLeakContext()));
        assertExcludesCalmCues(ContextPromptBuilder.build(
                bossCalmLeakContext(), TrackLengthBucket.LONG, true));
    }

    @Test
    @DisplayName("Ambient prompts still use the existing calm palettes")
    void ambientPromptsStillUseExistingCalmPalettes() {
        ContextFingerprint forest = ambientForest();
        String palette = FallbackPromptPalette.describe(forest);
        String prompt = ContextPromptBuilder.build(forest, TrackLengthBucket.SHORT, true);
        assertTrue(palette.contains("calm ambient"), palette);
        assertTrue(palette.contains("nylon guitar, soft piano, and cello"), palette);
        assertTrue(palette.contains("airy strings"), palette);
        assertTrue(palette.contains("wistful dusk mood"), palette);
        assertTrue(palette.contains("clear bell tones"), palette);
        assertTrue(palette.contains("64 to 76 BPM"), palette);
        assertTrue(palette.contains("D major peaceful mood"), palette);
        assertTrue(prompt.contains("nylon guitar"), prompt);
        assertTrue(prompt.contains("soft piano"), prompt);
        assertTrue(prompt.contains("clear bell tones"), prompt);

        ContextFingerprint water = ambientOceanNightMoon();
        String waterPalette = FallbackPromptPalette.describe(water);
        String waterPrompt = ContextPromptBuilder.build(water, TrackLengthBucket.MEDIUM, false);
        assertTrue(waterPalette.contains("harp, soft piano, and gentle pads"), waterPalette);
        assertTrue(waterPalette.contains("still night mood"), waterPalette);
        assertTrue(waterPalette.contains("full moon"), waterPalette);
        assertTrue(waterPrompt.contains("idle rest"), waterPrompt);
        assertTrue(waterPrompt.contains("full moon"), waterPrompt);

        ContextFingerprint cave = ambientCaveMining();
        String cavePrompt = ContextPromptBuilder.build(cave, TrackLengthBucket.MEDIUM, false);
        assertTrue(cavePrompt.contains("mining"), cavePrompt);
        assertTrue(cavePrompt.contains("low drones and soft echoes"), cavePrompt);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "minecraft:forest",
            "minecraft:jungle",
            "minecraft:plains",
            "minecraft:ocean",
            "minecraft:nether_wastes",
            "minecraft:end_highlands"
    })
    @DisplayName("COMBAT and BOSS palettes vary intense instruments by biome")
    void combatAndBossPalettesVaryByBiome(String biomeId) {
        String combat = FallbackPromptPalette.describe(combatIn(biomeId));
        String boss = FallbackPromptPalette.describe(bossIn(biomeId));
        assertContainsAny(combat, List.of(
                "driving percussion",
                "driving tribal drums",
                "driving snare",
                "driving war drums",
                "driving taiko",
                "tense strings",
                "low brass",
                "brass"));
        assertContainsAny(boss, List.of(
                "dark orchestral hits",
                "low brass",
                "low synths",
                "driving percussion"));
        assertExcludesCalmCues(combat);
        assertExcludesCalmCues(boss);
        assertFalse(combat.contains("calm ambient"), combat);
        assertFalse(boss.contains("calm ambient"), boss);
    }

    private static void assertContainsAny(String text, List<String> terms) {
        boolean found = false;
        for (String term : terms) {
            if (text.contains(term)) {
                found = true;
                break;
            }
        }
        assertTrue(found, "missing intensity terms " + terms + ": " + text);
    }

    private static void assertExcludesCalmCues(String text) {
        String folded = text.toLowerCase(Locale.ROOT);
        for (String cue : CALM_CUES) {
            assertFalse(containsCue(folded, cue.toLowerCase(Locale.ROOT)), cue + ": " + text);
        }
    }

    private static boolean containsCue(String folded, String cue) {
        int index = 0;
        while (index >= 0) {
            index = folded.indexOf(cue, index);
            if (index < 0) {
                return false;
            }
            boolean startOk = index == 0 || !Character.isLetter(folded.charAt(index - 1));
            int end = index + cue.length();
            boolean endOk = end == folded.length() || !Character.isLetter(folded.charAt(end));
            if (startOk && endOk) {
                return true;
            }
            index += cue.length();
        }
        return false;
    }

    private static ContextFingerprint combatForestNight() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:forest",
                Set.of("minecraft:is_forest"),
                false,
                "night",
                "rain",
                "exploring",
                true,
                false,
                null);
    }

    private static ContextFingerprint bossNetherDay() {
        return new ContextFingerprint(
                "minecraft:the_nether",
                "minecraft:nether_wastes",
                Set.of("minecraft:is_nether"),
                false,
                "day",
                "clear",
                "combat",
                false,
                true,
                "minecraft:fortress");
    }

    private static ContextFingerprint combatCalmLeakContext() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:ocean",
                Set.of("minecraft:is_ocean"),
                false,
                "night",
                "clear",
                "idle",
                true,
                false,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_UNDERWATER,
                0.5d,
                "none",
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                "",
                Integer.valueOf(0));
    }

    private static ContextFingerprint bossCalmLeakContext() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("minecraft:is_forest"),
                true,
                "night",
                "clear",
                "mining",
                false,
                true,
                "minecraft:mineshaft",
                "",
                ContextFingerprint.ENVIRONMENT_CAVE,
                0.5d,
                "none",
                true,
                false,
                false,
                false,
                false,
                false,
                false,
                "",
                Integer.valueOf(4));
    }

    private static ContextFingerprint ambientForest() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:cherry_grove",
                Set.of("minecraft:is_overworld", "aimbientmusic:forest"),
                false,
                "dusk",
                "clear",
                "exploring",
                false,
                false,
                null);
    }

    private static ContextFingerprint ambientOceanNightMoon() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:ocean",
                Set.of("minecraft:is_ocean"),
                false,
                "night",
                "clear",
                "idle",
                false,
                false,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_SURFACE,
                null,
                "",
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                "",
                Integer.valueOf(0));
    }

    private static ContextFingerprint ambientCaveMining() {
        return new ContextFingerprint(
                "minecraft:overworld",
                "minecraft:forest",
                Set.of("minecraft:is_forest"),
                true,
                "night",
                "clear",
                "mining",
                false,
                false,
                "minecraft:mineshaft");
    }

    private static ContextFingerprint combatIn(String biomeId) {
        return new ContextFingerprint(
                dimensionFor(biomeId),
                biomeId,
                Set.of(),
                false,
                "night",
                "clear",
                "idle",
                true,
                false,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_SURFACE,
                null,
                "",
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                "",
                Integer.valueOf(0));
    }

    private static ContextFingerprint bossIn(String biomeId) {
        return new ContextFingerprint(
                dimensionFor(biomeId),
                biomeId,
                Set.of(),
                false,
                "night",
                "clear",
                "mining",
                false,
                true,
                null,
                "",
                ContextFingerprint.ENVIRONMENT_SURFACE,
                null,
                "",
                false,
                false,
                false,
                false,
                false,
                false,
                false,
                "",
                Integer.valueOf(2));
    }

    private static String dimensionFor(String biomeId) {
        if (biomeId.contains("nether")) {
            return "minecraft:the_nether";
        }
        if (biomeId.contains("end")) {
            return "minecraft:the_end";
        }
        return "minecraft:overworld";
    }
}
