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
 * vocabulary and musical palettes. Player free text is never copied into the
 * prompt. Output never contains {@code unknown}, {@code unspecified},
 * {@code surface terrain}, or {@code rain climate}. The opening palette
 * says {@code instrumental} once.
 */
public final class ContextPromptBuilder {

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
        prompt.append("Instrumental ");
        prompt.append(FallbackPromptPalette.describe(context));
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
        if (context.highAltitude()) {
            add(parts, "high altitude");
        }
        if (context.sheltered()) {
            add(parts, "sheltered indoors");
        }
        if (context.deepUnderground()) {
            add(parts, "deep underground");
        }
        if (context.nearSettlement()) {
            add(parts, PromptVocabulary.NEAR_SETTLEMENT_CUE);
        }
        return parts;
    }

    private static List<String> atmosphereParts(ContextFingerprint context, boolean insideStructure) {
        List<String> parts = new ArrayList<>();
        boolean intenseLane = context.inCombat() || context.nearBoss();
        String activity = PromptVocabulary.knownOrHumanized(
                PromptVocabulary.ACTIVITIES, context.activity());
        if (!(intenseLane && isCalmActivityCue(activity))) {
            add(parts, activity);
        }
        if (context.bossBarActive()) {
            add(parts, "boss bar");
        }
        add(parts, PromptVocabulary.humanize(sanitizeId(context.bossEntityId())));
        String structure = lookupStructure(context.structureId());
        if (!structure.isEmpty()) {
            add(parts, (insideStructure ? "inside " : "near ") + structure);
        }
        if (context.raidActive()) {
            add(parts, PromptVocabulary.RAID_ACTIVE_CUE);
        }
        if (context.inDanger()) {
            add(parts, PromptVocabulary.IN_DANGER_CUE);
        }
        add(parts, PromptVocabulary.safe(
                PromptVocabulary.DANGER_REASON_CUES.get(context.dangerReason())));
        if (!intenseLane && context.moonPhase() != null) {
            add(parts, PromptVocabulary.safe(
                    PromptVocabulary.MOON_PHASE_CUES.get(context.moonPhase())));
        }
        return parts;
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

    private static boolean isCalmActivityCue(String activity) {
        return "idle rest".equals(activity) || "mining".equals(activity);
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
            return "Long piece around three to four minutes";
        }
        if (bucket == TrackLengthBucket.EXTENDED) {
            return "Extended piece around five minutes";
        }
        return "Medium piece around two minutes";
    }
}
