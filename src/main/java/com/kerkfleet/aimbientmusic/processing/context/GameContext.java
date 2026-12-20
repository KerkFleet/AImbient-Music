package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Objects;

import com.kerkfleet.aimbientmusic.domain.models.BiomeCategory;
import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Implementation of IGameContext built from interpreted game state.
 * 
 * This immutable class represents the complete game context after
 * interpretation
 * by Strategy Layer components. It contains all the contextual information
 * needed
 * for music generation decisions.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public class GameContext implements IGameContext {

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
    private final Double healthFraction;
    private final int nearbyMobCount;
    private final int lightLevel;
    private final String equipment;
    private final boolean mounted;
    private final int contextHash;
    private final long timestamp;

    /**
     * Creates a new GameContext.
     * 
     * This constructor is typically used by ContextBuilder implementations
     * to create complete game context from interpreted state data.
     */
    public GameContext(BiomeCategory biomeCategory, String weather, String timeOfDay,
            String dimension, boolean underground, String currentActivity,
            String heightBand, String nearbyStructure, boolean inCombat, boolean nearBoss,
            String healthLevel, Double healthFraction, int nearbyMobCount, int lightLevel,
            String equipment, boolean mounted, long timestamp) {
        this.biomeCategory = Objects.requireNonNull(biomeCategory, "biomeCategory cannot be null");
        this.weather = Objects.requireNonNull(weather, "weather cannot be null");
        this.timeOfDay = Objects.requireNonNull(timeOfDay, "timeOfDay cannot be null");
        this.dimension = Objects.requireNonNull(dimension, "dimension cannot be null");
        this.underground = underground;
        this.currentActivity = Objects.requireNonNull(currentActivity, "currentActivity cannot be null");
        this.heightBand = Objects.requireNonNull(heightBand, "heightBand cannot be null");
        this.nearbyStructure = nearbyStructure; // Can be null
        this.inCombat = inCombat;
        this.nearBoss = nearBoss;
        this.healthLevel = Objects.requireNonNull(healthLevel, "healthLevel cannot be null");
        this.healthFraction = healthFraction;
        this.nearbyMobCount = nearbyMobCount;
        this.lightLevel = lightLevel;
        this.equipment = Objects.requireNonNull(equipment, "equipment cannot be null");
        this.mounted = mounted;
        this.timestamp = timestamp;

        // Calculate context hash for efficient comparison
        this.contextHash = calculateContextHash();
    }

    /**
     * Builder for convenient GameContext construction.
     */
    public static class Builder {
        private BiomeCategory biomeCategory = BiomeCategory.UNKNOWN;
        private String weather = "unknown";
        private String timeOfDay = "unknown";
        private String dimension = "unknown";
        private boolean underground = false;
        private String currentActivity = "unknown";
        private String heightBand = "unknown";
        private String nearbyStructure = null;
        private boolean inCombat = false;
        private boolean nearBoss = false;
        private String healthLevel = "unknown";
        private Double healthFraction = null;
        private int nearbyMobCount = 0;
        private int lightLevel = 0;
        private String equipment = "none";
        private boolean mounted = false;
        private long timestamp = System.currentTimeMillis();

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

        public Builder withHealthFraction(Double healthFraction) {
            this.healthFraction = healthFraction;
            return this;
        }

        public Builder withNearbyMobCount(int nearbyMobCount) {
            this.nearbyMobCount = nearbyMobCount;
            return this;
        }

        public Builder withLightLevel(int lightLevel) {
            this.lightLevel = lightLevel;
            return this;
        }

        public Builder withEquipment(String equipment) {
            this.equipment = equipment;
            return this;
        }

        public Builder withMounted(boolean mounted) {
            this.mounted = mounted;
            return this;
        }

        public Builder withTimestamp(long timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public GameContext build() {
            return new GameContext(biomeCategory, weather, timeOfDay, dimension,
                    underground, currentActivity, heightBand, nearbyStructure,
                    inCombat, nearBoss, healthLevel, healthFraction, nearbyMobCount,
                    lightLevel, equipment, mounted, timestamp);
        }
    }

    /**
     * Creates a new builder instance.
     */
    public static Builder builder() {
        return new Builder();
    }

    private int calculateContextHash() {
        return Objects.hash(
                biomeCategory, weather, timeOfDay, dimension, underground,
                currentActivity, heightBand, nearbyStructure, inCombat, nearBoss,
                healthLevel, healthFraction, nearbyMobCount, lightLevel, equipment, mounted);
    }

    // IGameContext implementation
    @Override
    public BiomeCategory getBiomeCategory() {
        return biomeCategory;
    }

    @Override
    public String getWeather() {
        return weather;
    }

    @Override
    public String getTimeOfDay() {
        return timeOfDay;
    }

    @Override
    public String getDimension() {
        return dimension;
    }

    @Override
    public boolean isUnderground() {
        return underground;
    }

    @Override
    public String getCurrentActivity() {
        return currentActivity;
    }

    @Override
    public String getHeightBand() {
        return heightBand;
    }

    @Override
    public String getNearbyStructure() {
        return nearbyStructure;
    }

    @Override
    public boolean isInCombat() {
        return inCombat;
    }

    @Override
    public boolean isNearBoss() {
        return nearBoss;
    }

    @Override
    public String getHealthLevel() {
        return healthLevel;
    }

    @Override
    public Double getHealthFraction() {
        return healthFraction;
    }

    @Override
    public int getNearbyMobCount() {
        return nearbyMobCount;
    }

    @Override
    public int getLightLevel() {
        return lightLevel;
    }

    @Override
    public String getEquipment() {
        return equipment;
    }

    @Override
    public boolean isMounted() {
        return mounted;
    }

    @Override
    public int getContextHash() {
        return contextHash;
    }

    @Override
    public long getTimestamp() {
        return timestamp;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        GameContext that = (GameContext) o;
        return underground == that.underground &&
                inCombat == that.inCombat &&
                nearBoss == that.nearBoss &&
                nearbyMobCount == that.nearbyMobCount &&
                lightLevel == that.lightLevel &&
                mounted == that.mounted &&
                contextHash == that.contextHash &&
                timestamp == that.timestamp &&
                biomeCategory == that.biomeCategory &&
                Objects.equals(weather, that.weather) &&
                Objects.equals(timeOfDay, that.timeOfDay) &&
                Objects.equals(dimension, that.dimension) &&
                Objects.equals(currentActivity, that.currentActivity) &&
                Objects.equals(heightBand, that.heightBand) &&
                Objects.equals(nearbyStructure, that.nearbyStructure) &&
                Objects.equals(healthLevel, that.healthLevel) &&
                Objects.equals(healthFraction, that.healthFraction) &&
                Objects.equals(equipment, that.equipment);
    }

    @Override
    public int hashCode() {
        return contextHash;
    }

    @Override
    public String toString() {
        return "GameContext{" +
                "biome=" + biomeCategory +
                ", weather='" + weather + '\'' +
                ", time='" + timeOfDay + '\'' +
                ", dimension='" + dimension + '\'' +
                ", heightBand='" + heightBand + '\'' +
                ", underground=" + underground +
                ", activity='" + currentActivity + '\'' +
                ", structure='" + nearbyStructure + '\'' +
                ", combat=" + inCombat +
                ", nearBoss=" + nearBoss +
                ", health='" + healthLevel + '\'' +
                ", mobs=" + nearbyMobCount +
                ", light=" + lightLevel +
                ", equipment='" + equipment + '\'' +
                ", mounted=" + mounted +
                ", hash=" + contextHash +
                ", timestamp=" + timestamp +
                '}';
    }
}
