package com.kerkfleet.aimbientmusic.prompt;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Builds a deterministic instrumental Stability prompt from structured context.
 *
 * Same fingerprint, length bucket, loop flag, and inside-structure input always
 * produce the same prompt. Ids are sanitized and mapped through fixed
 * vocabulary tables. Player free text is never copied into the prompt. Output
 * never contains {@code unknown} or {@code unspecified} placeholders.
 */
public final class ContextPromptBuilder {

    private static final double COLD_BELOW = 0.15d;
    private static final double WARM_AT_OR_ABOVE = 0.95d;

    private ContextPromptBuilder() {
    }

    /**
     * Builds the instrumental prompt for {@code request}.
     *
     * @param request track request with fingerprint, bucket, loop flag, and
     *                inside-structure input
     * @return deterministic prompt using only fixed vocabulary
     */
    public static String build(TrackRequest request) {
        Objects.requireNonNull(request, "request cannot be null");
        return build(
                request.context(),
                request.lengthBucket(),
                request.loop(),
                request.insideStructure());
    }

    /**
     * Builds the instrumental prompt for fingerprint, bucket, and loop.
     * Structure phrasing defaults to {@code near}.
     *
     * @param fingerprint structured context
     * @param bucket      length bucket
     * @param loop        true when the track should loop
     * @return deterministic prompt using only fixed vocabulary
     */
    public static String build(ContextFingerprint fingerprint, TrackLengthBucket bucket, boolean loop) {
        return build(fingerprint, bucket, loop, false);
    }

    /**
     * Builds the instrumental prompt, carrying inside-versus-near as a local
     * input. Distance {@code 0} on the nearest structure means the player is
     * inside.
     *
     * @param fingerprint     structured context
     * @param bucket          length bucket
     * @param loop            true when the track should loop
     * @param insideStructure true when the player is inside the named structure
     * @return deterministic prompt using only fixed vocabulary
     */
    public static String build(
            ContextFingerprint fingerprint,
            TrackLengthBucket bucket,
            boolean loop,
            boolean insideStructure) {
        ContextFingerprint context = fingerprint == null
                ? new ContextFingerprint("", "", Set.of(), false, "", "", "", false, false, null)
                : fingerprint;
        TrackLengthBucket length = bucket == null ? TrackLengthBucket.MEDIUM : bucket;
        boolean combat = context.inCombat();
        boolean boss = context.nearBoss();
        StringBuilder prompt = new StringBuilder();
        prompt.append("Instrumental");
        if (combat || boss) {
            prompt.append(" loop-friendly driving");
            if (boss) {
                prompt.append(" boss");
            } else {
                prompt.append(" combat");
            }
            prompt.append(" music");
        } else {
            prompt.append(" calm instrumental ambience");
        }
        appendSentence(prompt, locationParts(context));
        appendSentence(prompt, atmosphereParts(context, insideStructure));
        prompt.append(". ");
        prompt.append(bucketPhrase(length));
        prompt.append(". ");
        if (loop || combat || boss) {
            prompt.append("Seamless loop, no fade-out");
        } else {
            prompt.append("Gentle ending");
        }
        prompt.append(". No vocals, no lyrics, no speech.");
        return prompt.toString();
    }

    static String sanitizeId(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String folded = AsciiText.lower(raw.trim());
        int colon = folded.lastIndexOf(':');
        String path = colon >= 0 ? folded.substring(colon + 1) : folded;
        StringBuilder out = new StringBuilder(path.length());
        for (int i = 0; i < path.length(); i++) {
            char ch = path.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_') {
                out.append(ch);
            }
        }
        return out.toString();
    }

    private static List<String> locationParts(ContextFingerprint context) {
        List<String> parts = new ArrayList<>();
        String dimension = PromptVocabulary.knownOrHumanized(
                PromptVocabulary.DIMENSIONS, context.dimension());
        add(parts, dimension);
        boolean mappedBiome = !PromptVocabulary.exactBiome(context.biomeId()).isEmpty();
        String biome = PromptVocabulary.biomePhrase(
                context.biomeId(), context.biomeTags(), dimension);
        add(parts, biome);
        if (mappedBiome || PromptVocabulary.highestSignalTagPhrase(context.biomeTags()).isEmpty()) {
            add(parts, mappedTags(context.biomeTags()));
        }
        add(parts, terrainPhrase(context));
        if (context.highAltitude()) {
            add(parts, "high altitude");
        }
        if (context.sheltered()) {
            add(parts, "sheltered indoors");
        }
        if (context.deepUnderground()) {
            add(parts, "deep underground");
        }
        return parts;
    }

    private static List<String> atmosphereParts(ContextFingerprint context, boolean insideStructure) {
        List<String> parts = new ArrayList<>();
        add(parts, PromptVocabulary.knownOrHumanized(PromptVocabulary.TIMES, context.timeOfDay()));
        add(parts, PromptVocabulary.knownOrHumanized(PromptVocabulary.WEATHERS, context.weather()));
        add(parts, PromptVocabulary.knownOrHumanized(PromptVocabulary.ACTIVITIES, context.activity()));
        add(parts, temperaturePhrase(context.biomeTemperature()));
        add(parts, precipitationPhrase(context.biomePrecipitation()));
        if (context.bossBarActive()) {
            add(parts, "boss bar");
        }
        add(parts, PromptVocabulary.humanize(sanitizeId(context.bossEntityId())));
        String structure = lookupStructure(context.structureId());
        if (!structure.isEmpty()) {
            add(parts, (insideStructure ? "inside " : "near ") + structure);
        }
        return parts;
    }

    private static String terrainPhrase(ContextFingerprint context) {
        if (ContextFingerprint.ENVIRONMENT_UNDERWATER.equals(context.environment())) {
            return "underwater";
        }
        if (context.underground()
                || ContextFingerprint.ENVIRONMENT_CAVE.equals(context.environment())) {
            return "underground cavern";
        }
        return "surface terrain";
    }

    private static String temperaturePhrase(Double temperature) {
        if (temperature == null || temperature.isNaN()) {
            return "";
        }
        if (temperature < COLD_BELOW) {
            return "cold air";
        }
        if (temperature >= WARM_AT_OR_ABOVE) {
            return "warm air";
        }
        return "temperate air";
    }

    private static String precipitationPhrase(String precipitation) {
        if ("none".equals(precipitation)) {
            return "dry climate";
        }
        if ("rain".equals(precipitation)) {
            return "rain climate";
        }
        if ("snow".equals(precipitation)) {
            return "snow climate";
        }
        return "";
    }

    private static String lookupStructure(String raw) {
        String key = sanitizeId(raw);
        if (key.isEmpty()) {
            return "";
        }
        return PromptVocabulary.safe(PromptVocabulary.STRUCTURES.get(key));
    }

    private static String mappedTags(Set<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return "";
        }
        TreeSet<String> mapped = new TreeSet<>();
        for (String tag : tags) {
            String phrase = PromptVocabulary.safe(
                    PromptVocabulary.BIOME_TAGS.get(sanitizeId(tag)));
            if (!phrase.isEmpty()) {
                mapped.add(phrase);
            }
        }
        if (mapped.isEmpty()) {
            return "";
        }
        return String.join(" ", mapped);
    }

    private static void appendSentence(StringBuilder prompt, List<String> parts) {
        if (parts.isEmpty()) {
            return;
        }
        prompt.append(". ");
        prompt.append(String.join(", ", parts));
    }

    private static void add(List<String> parts, String phrase) {
        String safe = PromptVocabulary.safe(phrase);
        if (!safe.isEmpty()) {
            parts.add(safe);
        }
    }

    private static String bucketPhrase(TrackLengthBucket bucket) {
        if (bucket == TrackLengthBucket.SHORT) {
            return "Short piece around one minute";
        }
        if (bucket == TrackLengthBucket.LONG) {
            return "Long piece around three minutes";
        }
        return "Medium piece around two minutes";
    }
}
