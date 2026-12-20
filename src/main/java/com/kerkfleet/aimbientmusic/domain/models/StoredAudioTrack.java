package com.kerkfleet.aimbientmusic.domain.models;

import com.kerkfleet.aimbientmusic.domain.AsciiText;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Saved audio track plus the context that produced it.
 *
 * Similarity uses biome, weather, time, dimension, underground, activity,
 * height, structure, combat, boss, and health. Path, format, and duration
 * identify the audio. This type stores those facts only. It does not read
 * files or open a network connection.
 *
 * {@link #calculateCompatibility(IGameContext)} uses the default similarity
 * weights from configuration (biome 0.3, weather 0.15, time 0.15, activity
 * 0.2, combat 0.1, dimension 0.1). The selection strategy applies the live
 * configured weights instead of this method when the track is a
 * {@code StoredAudioTrack}.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class StoredAudioTrack implements IAudioTrack {

    private static final double WEIGHT_BIOME = 0.3;
    private static final double WEIGHT_WEATHER = 0.15;
    private static final double WEIGHT_TIME = 0.15;
    private static final double WEIGHT_ACTIVITY = 0.2;
    private static final double WEIGHT_COMBAT = 0.1;
    private static final double WEIGHT_DIMENSION = 0.1;

    private final String id;
    private final String name;
    private final long durationMillis;
    private final long sizeBytes;
    private final String format;
    private final Set<BiomeCategory> compatibleBiomes;
    private final Set<String> moodTags;
    private final float volume;
    private final boolean loop;
    private final boolean available;
    private final String audioPath;
    private final long timestamp;
    private final boolean generated;
    private final int priority;
    private final BiomeCategory biomeCategory;
    private final String weather;
    private final String timeOfDay;
    private final String dimension;
    private final boolean underground;
    private final String currentActivity;
    private final String heightBand;
    private final String nearbyStructure;
    private final boolean inCombat;
    private final boolean nearBoss;
    private final String healthLevel;

    private StoredAudioTrack(Builder builder) {
        this.id = builder.id;
        this.name = builder.name;
        this.durationMillis = builder.durationMillis;
        this.sizeBytes = builder.sizeBytes;
        this.format = builder.format;
        this.compatibleBiomes = Collections.unmodifiableSet(new LinkedHashSet<>(builder.compatibleBiomes));
        this.moodTags = Collections.unmodifiableSet(new LinkedHashSet<>(builder.moodTags));
        this.volume = builder.volume;
        this.loop = builder.loop;
        this.available = builder.available;
        this.audioPath = builder.audioPath;
        this.timestamp = builder.timestamp;
        this.generated = builder.generated;
        this.priority = builder.priority;
        this.biomeCategory = builder.biomeCategory;
        this.weather = builder.weather;
        this.timeOfDay = builder.timeOfDay;
        this.dimension = builder.dimension;
        this.underground = builder.underground;
        this.currentActivity = builder.currentActivity;
        this.heightBand = builder.heightBand;
        this.nearbyStructure = builder.nearbyStructure;
        this.inCombat = builder.inCombat;
        this.nearBoss = builder.nearBoss;
        this.healthLevel = builder.healthLevel;
    }

    /**
     * Starts a builder for a track stored at {@code audioPath}.
     *
     * @param id        unique track id
     * @param audioPath path or resource name of the audio
     * @return a new builder
     */
    public static Builder builder(String id, String audioPath) {
        return new Builder(id, audioPath);
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public long getDurationMillis() {
        return durationMillis;
    }

    @Override
    public long getSizeBytes() {
        return sizeBytes;
    }

    @Override
    public String getFormat() {
        return format;
    }

    @Override
    public Set<BiomeCategory> getCompatibleBiomes() {
        return compatibleBiomes;
    }

    @Override
    public Set<String> getMoodTags() {
        return moodTags;
    }

    @Override
    public float getVolume() {
        return volume;
    }

    @Override
    public boolean shouldLoop() {
        return loop;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    @Override
    public String getAudioPath() {
        return audioPath;
    }

    @Override
    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public boolean isGenerated() {
        return generated;
    }

    @Override
    public int getPriority() {
        return priority;
    }

    /**
     * Gets the biome category captured when this track was saved.
     *
     * @return biome category, or null when unknown
     */
    public BiomeCategory getBiomeCategory() {
        return biomeCategory;
    }

    /**
     * Gets the weather captured when this track was saved.
     *
     * @return weather label, or null
     */
    public String getWeather() {
        return weather;
    }

    /**
     * Gets the time of day captured when this track was saved.
     *
     * @return time label, or null
     */
    public String getTimeOfDay() {
        return timeOfDay;
    }

    /**
     * Gets the dimension captured when this track was saved.
     *
     * @return dimension name, or null
     */
    public String getDimension() {
        return dimension;
    }

    /**
     * Checks whether the source context was underground.
     *
     * @return true when the track was saved underground
     */
    public boolean isUnderground() {
        return underground;
    }

    /**
     * Gets the activity captured when this track was saved.
     *
     * @return activity label, or null
     */
    public String getCurrentActivity() {
        return currentActivity;
    }

    /**
     * Gets the height band captured when this track was saved.
     *
     * @return height band, or null
     */
    public String getHeightBand() {
        return heightBand;
    }

    /**
     * Gets the nearby structure captured when this track was saved.
     *
     * @return structure id, or null when none was nearby
     */
    public String getNearbyStructure() {
        return nearbyStructure;
    }

    /**
     * Checks whether the source context was in combat.
     *
     * @return true when the track was saved during combat
     */
    public boolean isInCombat() {
        return inCombat;
    }

    /**
     * Checks whether a boss was nearby when this track was saved.
     *
     * @return true when a boss was nearby
     */
    public boolean isNearBoss() {
        return nearBoss;
    }

    /**
     * Gets the health level captured when this track was saved.
     *
     * @return health level, or null
     */
    public String getHealthLevel() {
        return healthLevel;
    }

    @Override
    public double calculateCompatibility(IGameContext context) {
        if (context == null) {
            return 0.0;
        }
        double score = 0.0;
        if (biomeCategory != null && biomeCategory == context.getBiomeCategory()) {
            score += WEIGHT_BIOME;
        }
        if (sameText(weather, context.getWeather())) {
            score += WEIGHT_WEATHER;
        }
        if (sameText(timeOfDay, context.getTimeOfDay())) {
            score += WEIGHT_TIME;
        }
        if (sameText(currentActivity, context.getCurrentActivity())) {
            score += WEIGHT_ACTIVITY;
        }
        if (inCombat == context.isInCombat()) {
            score += WEIGHT_COMBAT;
        }
        if (sameText(dimension, context.getDimension())) {
            score += WEIGHT_DIMENSION;
        }
        return score;
    }

    private static boolean sameText(String left, String right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return AsciiText.equalsIgnoreCase(left, right);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        StoredAudioTrack other = (StoredAudioTrack) obj;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return "StoredAudioTrack{id='" + id + "', path='" + audioPath + "', format='" + format
                + "', durationMillis=" + durationMillis + ", biome=" + biomeCategory + "}";
    }

    /**
     * Builder for {@link StoredAudioTrack}.
     */
    public static final class Builder {
        private final String id;
        private final String audioPath;
        private String name;
        private long durationMillis = -1L;
        private long sizeBytes = -1L;
        private String format = "ogg";
        private Set<BiomeCategory> compatibleBiomes = new LinkedHashSet<>();
        private boolean compatibleBiomesSet;
        private Set<String> moodTags = new LinkedHashSet<>();
        private float volume = 1.0f;
        private boolean loop;
        private boolean available = true;
        private long timestamp = System.currentTimeMillis();
        private boolean generated = true;
        private int priority;
        private BiomeCategory biomeCategory;
        private String weather;
        private String timeOfDay;
        private String dimension;
        private boolean underground;
        private String currentActivity;
        private String heightBand;
        private String nearbyStructure;
        private boolean inCombat;
        private boolean nearBoss;
        private String healthLevel;

        private Builder(String id, String audioPath) {
            this.id = Objects.requireNonNull(id, "id cannot be null");
            if (id.isBlank()) {
                throw new IllegalArgumentException("id cannot be blank");
            }
            this.audioPath = Objects.requireNonNull(audioPath, "audioPath cannot be null");
            if (audioPath.isBlank()) {
                throw new IllegalArgumentException("audioPath cannot be blank");
            }
            this.name = id;
        }

        /**
         * Copies the similarity fields from a game context.
         *
         * @param context source context
         * @return this builder
         */
        public Builder withSourceContext(IGameContext context) {
            Objects.requireNonNull(context, "context cannot be null");
            this.biomeCategory = context.getBiomeCategory();
            this.weather = context.getWeather();
            this.timeOfDay = context.getTimeOfDay();
            this.dimension = context.getDimension();
            this.underground = context.isUnderground();
            this.currentActivity = context.getCurrentActivity();
            this.heightBand = context.getHeightBand();
            this.nearbyStructure = context.getNearbyStructure();
            this.inCombat = context.isInCombat();
            this.nearBoss = context.isNearBoss();
            this.healthLevel = context.getHealthLevel();
            return this;
        }

        public Builder withName(String name) {
            this.name = Objects.requireNonNull(name, "name cannot be null");
            return this;
        }

        public Builder withDurationMillis(long durationMillis) {
            this.durationMillis = durationMillis;
            return this;
        }

        public Builder withSizeBytes(long sizeBytes) {
            this.sizeBytes = sizeBytes;
            return this;
        }

        public Builder withFormat(String format) {
            this.format = Objects.requireNonNull(format, "format cannot be null");
            if (format.isBlank()) {
                throw new IllegalArgumentException("format cannot be blank");
            }
            return this;
        }

        public Builder withCompatibleBiomes(Set<BiomeCategory> compatibleBiomes) {
            this.compatibleBiomes = compatibleBiomes == null
                    ? new LinkedHashSet<>()
                    : new LinkedHashSet<>(compatibleBiomes);
            this.compatibleBiomesSet = true;
            return this;
        }

        public Builder withMoodTags(Set<String> moodTags) {
            this.moodTags = moodTags == null ? new LinkedHashSet<>() : new LinkedHashSet<>(moodTags);
            return this;
        }

        public Builder withVolume(float volume) {
            if (volume < 0.0f) {
                this.volume = 0.0f;
            } else if (volume > 1.0f) {
                this.volume = 1.0f;
            } else {
                this.volume = volume;
            }
            return this;
        }

        public Builder withLoop(boolean loop) {
            this.loop = loop;
            return this;
        }

        public Builder withAvailable(boolean available) {
            this.available = available;
            return this;
        }

        public Builder withTimestamp(long timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder withGenerated(boolean generated) {
            this.generated = generated;
            return this;
        }

        public Builder withPriority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder withBiomeCategory(BiomeCategory biomeCategory) {
            this.biomeCategory = biomeCategory;
            return this;
        }

        public Builder withWeather(String weather) {
            this.weather = weather;
            return this;
        }

        public Builder withTimeOfDay(String timeOfDay) {
            this.timeOfDay = timeOfDay;
            return this;
        }

        public Builder withDimension(String dimension) {
            this.dimension = dimension;
            return this;
        }

        public Builder withUnderground(boolean underground) {
            this.underground = underground;
            return this;
        }

        public Builder withCurrentActivity(String currentActivity) {
            this.currentActivity = currentActivity;
            return this;
        }

        public Builder withHeightBand(String heightBand) {
            this.heightBand = heightBand;
            return this;
        }

        public Builder withNearbyStructure(String nearbyStructure) {
            this.nearbyStructure = nearbyStructure;
            return this;
        }

        public Builder withInCombat(boolean inCombat) {
            this.inCombat = inCombat;
            return this;
        }

        public Builder withNearBoss(boolean nearBoss) {
            this.nearBoss = nearBoss;
            return this;
        }

        public Builder withHealthLevel(String healthLevel) {
            this.healthLevel = healthLevel;
            return this;
        }

        /**
         * Builds the immutable track.
         *
         * @return stored track
         */
        public StoredAudioTrack build() {
            if (!compatibleBiomesSet && biomeCategory != null) {
                compatibleBiomes.add(biomeCategory);
            }
            return new StoredAudioTrack(this);
        }
    }
}
