package com.kerkfleet.aimbientmusic.prompt;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
 * Same fingerprint, length bucket, and loop flag always produce the same prompt.
 * Ids are sanitized and mapped through fixed vocabulary tables. Player free text
 * is never copied into the prompt.
 */
public final class ContextPromptBuilder {

    private static final Map<String, String> DIMENSIONS = Map.of(
            "overworld", "overworld landscape",
            "the_nether", "nether caverns",
            "nether", "nether caverns",
            "the_end", "end void",
            "end", "end void");

    private static final Map<String, String> BIOMES = Map.ofEntries(
            Map.entry("plains", "open plains"),
            Map.entry("forest", "temperate forest"),
            Map.entry("birch_forest", "birch woodland"),
            Map.entry("dark_forest", "dark woodland"),
            Map.entry("cherry_grove", "cherry grove"),
            Map.entry("taiga", "taiga pines"),
            Map.entry("snowy_taiga", "snowy taiga"),
            Map.entry("desert", "arid desert"),
            Map.entry("savanna", "savanna grassland"),
            Map.entry("jungle", "dense jungle"),
            Map.entry("swamp", "misty swamp"),
            Map.entry("mangrove_swamp", "mangrove swamp"),
            Map.entry("ocean", "open ocean"),
            Map.entry("deep_ocean", "deep ocean"),
            Map.entry("river", "flowing river"),
            Map.entry("beach", "sandy beach"),
            Map.entry("mountains", "high mountains"),
            Map.entry("meadow", "flower meadow"),
            Map.entry("grove", "snowy grove"),
            Map.entry("badlands", "eroded badlands"),
            Map.entry("mushroom_fields", "mushroom fields"),
            Map.entry("nether_wastes", "nether wastes"),
            Map.entry("soul_sand_valley", "soul sand valley"),
            Map.entry("crimson_forest", "crimson forest"),
            Map.entry("warped_forest", "warped forest"),
            Map.entry("basalt_deltas", "basalt deltas"),
            Map.entry("end_highlands", "end highlands"),
            Map.entry("end_midlands", "end midlands"),
            Map.entry("small_end_islands", "end islands"),
            Map.entry("the_void", "silent void"));

    private static final Map<String, String> BIOME_TAGS = Map.ofEntries(
            Map.entry("forest", "forest"),
            Map.entry("ocean", "ocean"),
            Map.entry("river", "river"),
            Map.entry("mountain", "mountain"),
            Map.entry("beach", "beach"),
            Map.entry("desert", "desert"),
            Map.entry("jungle", "jungle"),
            Map.entry("taiga", "taiga"),
            Map.entry("savanna", "savanna"),
            Map.entry("swamp", "swamp"),
            Map.entry("nether", "nether"),
            Map.entry("end", "end"),
            Map.entry("overworld", "overworld"),
            Map.entry("is_overworld", "overworld"),
            Map.entry("is_nether", "nether"),
            Map.entry("is_end", "end"),
            Map.entry("is_forest", "forest"),
            Map.entry("is_ocean", "ocean"),
            Map.entry("is_mountain", "mountain"),
            Map.entry("is_hill", "hills"),
            Map.entry("is_beach", "beach"),
            Map.entry("is_river", "river"),
            Map.entry("is_taiga", "taiga"),
            Map.entry("is_jungle", "jungle"),
            Map.entry("is_savanna", "savanna"),
            Map.entry("is_badlands", "badlands"),
            Map.entry("snowy", "snowy"));

    private static final Map<String, String> TIMES = Map.of(
            "dawn", "dawn light",
            "day", "daylight",
            "dusk", "dusk glow",
            "night", "night stillness");

    private static final Map<String, String> WEATHERS = Map.of(
            "clear", "clear skies",
            "rain", "falling rain",
            "snow", "falling snow",
            "thunderstorm", "thunderstorm");

    private static final Map<String, String> ACTIVITIES = Map.of(
            "exploring", "exploring",
            "building", "building",
            "mining", "mining",
            "swimming", "swimming",
            "riding", "riding",
            "flying", "flying",
            "gliding", "gliding",
            "combat", "combat",
            "idle", "idle rest");

    private static final Map<String, String> STRUCTURES = Map.ofEntries(
            Map.entry("village", "village"),
            Map.entry("mineshaft", "mineshaft"),
            Map.entry("stronghold", "stronghold"),
            Map.entry("monument", "ocean monument"),
            Map.entry("mansion", "woodland mansion"),
            Map.entry("pillager_outpost", "pillager outpost"),
            Map.entry("desert_pyramid", "desert pyramid"),
            Map.entry("jungle_pyramid", "jungle temple"),
            Map.entry("igloo", "igloo"),
            Map.entry("shipwreck", "shipwreck"),
            Map.entry("ruined_portal", "ruined portal"),
            Map.entry("ancient_city", "ancient city"),
            Map.entry("trail_ruins", "trail ruins"),
            Map.entry("fortress", "nether fortress"),
            Map.entry("bastion_remnant", "bastion remnant"),
            Map.entry("end_city", "end city"));

    private ContextPromptBuilder() {
    }

    /**
     * Builds the instrumental prompt for {@code request}.
     *
     * @param request track request with fingerprint, bucket, and loop flag
     * @return deterministic prompt using only fixed vocabulary
     */
    public static String build(TrackRequest request) {
        Objects.requireNonNull(request, "request cannot be null");
        return build(request.context(), request.lengthBucket(), request.loop());
    }

    /**
     * Builds the instrumental prompt for fingerprint, bucket, and loop.
     *
     * @param fingerprint structured context
     * @param bucket      length bucket
     * @param loop        true when the track should loop
     * @return deterministic prompt using only fixed vocabulary
     */
    public static String build(ContextFingerprint fingerprint, TrackLengthBucket bucket, boolean loop) {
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
        prompt.append(". ");
        prompt.append(lookup(DIMENSIONS, context.dimension(), "unknown realm"));
        prompt.append(", ");
        prompt.append(lookup(BIOMES, context.biomeId(), "unknown landscape"));
        String tags = mappedTags(context.biomeTags());
        if (!tags.isEmpty()) {
            prompt.append(", ");
            prompt.append(tags);
        }
        if (context.underground()) {
            prompt.append(", underground cavern");
        } else {
            prompt.append(", surface terrain");
        }
        prompt.append(". ");
        prompt.append(lookup(TIMES, context.timeOfDay(), "unspecified time"));
        prompt.append(", ");
        prompt.append(lookup(WEATHERS, context.weather(), "unspecified weather"));
        prompt.append(", ");
        prompt.append(lookup(ACTIVITIES, context.activity(), "unspecified activity"));
        String structure = lookup(STRUCTURES, context.structureId(), "");
        if (!structure.isEmpty()) {
            prompt.append(", near ");
            prompt.append(structure.trim());
        }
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

    private static String bucketPhrase(TrackLengthBucket bucket) {
        if (bucket == TrackLengthBucket.SHORT) {
            return "Short piece around one minute";
        }
        if (bucket == TrackLengthBucket.LONG) {
            return "Long piece around three minutes";
        }
        return "Medium piece around two minutes";
    }

    private static String mappedTags(Set<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return "";
        }
        TreeSet<String> mapped = new TreeSet<>();
        for (String tag : tags) {
            String phrase = lookup(BIOME_TAGS, tag, "");
            if (!phrase.isEmpty()) {
                mapped.add(phrase);
            }
        }
        if (mapped.isEmpty()) {
            return "";
        }
        List<String> ordered = new ArrayList<>(mapped);
        return String.join(" ", ordered);
    }

    private static String lookup(Map<String, String> table, String raw, String fallback) {
        String key = sanitizeId(raw);
        if (key.isEmpty()) {
            return fallback;
        }
        String mapped = table.get(key);
        return mapped == null ? fallback : mapped;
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
}
