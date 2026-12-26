package com.kerkfleet.aimbientmusic.prompt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import com.kerkfleet.aimbientmusic.domain.models.ContextFingerprint;
import com.kerkfleet.aimbientmusic.domain.models.TrackLengthBucket;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Structured scene fields sent to the optional BYOK LLM director.
 *
 * Player free text is never copied. Ids are sanitized the same way as
 * {@link ContextPromptBuilder}.
 */
public final class LlmSceneFields {

    private LlmSceneFields() {
    }

    /**
     * Builds the structured scene map for {@code request}.
     *
     * @param request track request
     * @return ordered scene fields
     */
    public static Map<String, Object> from(TrackRequest request) {
        Objects.requireNonNull(request, "request cannot be null");
        ContextFingerprint context = request.context() == null
                ? new ContextFingerprint("", "", Set.of(), false, "", "", "", false, false, null)
                : request.context();
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("dimension", ContextPromptBuilder.sanitizeId(context.dimension()));
        fields.put("biome_id", ContextPromptBuilder.sanitizeId(context.biomeId()));
        fields.put("biome_tags", sanitizedTags(context.biomeTags()));
        fields.put("underground", Boolean.valueOf(context.underground()));
        fields.put("time_of_day", ContextPromptBuilder.sanitizeId(context.timeOfDay()));
        fields.put("weather", ContextPromptBuilder.sanitizeId(context.weather()));
        fields.put("activity", ContextPromptBuilder.sanitizeId(context.activity()));
        fields.put("in_combat", Boolean.valueOf(context.inCombat()));
        fields.put("near_boss", Boolean.valueOf(context.nearBoss()));
        fields.put("structure_id", ContextPromptBuilder.sanitizeId(context.structureId()));
        fields.put("inside_structure", Boolean.valueOf(request.insideStructure()));
        fields.put("boss_entity_id", ContextPromptBuilder.sanitizeId(context.bossEntityId()));
        fields.put("environment", context.environment() == null ? "" : context.environment());
        if (context.biomeTemperature() != null && !context.biomeTemperature().isNaN()) {
            fields.put("biome_temperature", context.biomeTemperature());
        }
        fields.put("biome_precipitation", context.biomePrecipitation());
        fields.put("boss_bar_active", Boolean.valueOf(context.bossBarActive()));
        fields.put("high_altitude", Boolean.valueOf(context.highAltitude()));
        fields.put("sheltered", Boolean.valueOf(context.sheltered()));
        fields.put("deep_underground", Boolean.valueOf(context.deepUnderground()));
        fields.put("near_settlement", Boolean.valueOf(context.nearSettlement()));
        fields.put("raid_active", Boolean.valueOf(context.raidActive()));
        fields.put("in_danger", Boolean.valueOf(context.inDanger()));
        if (!context.dangerReason().isEmpty()) {
            fields.put("danger_reason", context.dangerReason());
        }
        if (context.moonPhase() != null) {
            fields.put("moon_phase", context.moonPhase());
        }
        TrackLengthBucket bucket = request.lengthBucket() == null
                ? TrackLengthBucket.MEDIUM
                : request.lengthBucket();
        fields.put("length_bucket", bucket.name());
        fields.put("loop", Boolean.valueOf(request.loop()));
        return fields;
    }

    private static List<String> sanitizedTags(Set<String> tags) {
        TreeSet<String> sorted = new TreeSet<>();
        if (tags != null) {
            for (String tag : tags) {
                String sanitized = ContextPromptBuilder.sanitizeId(tag);
                if (!sanitized.isEmpty()) {
                    sorted.add(sanitized);
                }
            }
        }
        return new ArrayList<>(sorted);
    }
}
