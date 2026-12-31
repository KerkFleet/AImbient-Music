package com.kerkfleet.aimbientmusic.configuration;

import java.util.List;

/**
 * Centralized configuration paths and defaults for the AImbient Music system.
 * 
 * This class defines all configuration paths used throughout the system
 * with type safety and default values. It serves as the single source
 * of truth for configuration structure.
 * Part of the Configuration Layer in the 5-layer architecture.
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public final class MusicConfigDefaults {

        // Prevent instantiation
        private MusicConfigDefaults() {
        }

        // ========================================
        // ALGORITHM CONFIGURATION PATHS
        // ========================================

        /**
         * Pipeline configuration section.
         */
        public static final class Pipeline {

                /** List of enabled pipeline stages in execution order. */
                public static final ConfigPath<List<String>> ENABLED_STAGES = ConfigPath.of(
                                "music_system.algorithm.pipeline.enabled_stages",
                                asListType(String.class),
                                List.of("context_validation", "debounce_filter", "trigger_detection",
                                                "state_validation", "cooldown_check", "probability_roll",
                                                "track_selection", "audio_processing"),
                                "Pipeline stages to execute in order");

                /** Number of retry attempts for failed pipeline operations. */
                public static final ConfigPath<Integer> RETRY_ATTEMPTS = ConfigPath.of(
                                "music_system.algorithm.pipeline.retry_attempts",
                                Integer.class,
                                3,
                                "Number of retry attempts for failed operations");

                /** Timeout for pipeline execution in milliseconds. */
                public static final ConfigPath<Integer> TIMEOUT_MS = ConfigPath.of(
                                "music_system.algorithm.pipeline.timeout_ms",
                                Integer.class,
                                5000,
                                "Pipeline execution timeout in milliseconds");

                /** Whether to continue pipeline execution on non-critical errors. */
                public static final ConfigPath<Boolean> CONTINUE_ON_ERROR = ConfigPath.of(
                                "music_system.algorithm.pipeline.continue_on_error",
                                Boolean.class,
                                false,
                                "Continue pipeline execution on non-critical errors");
        }

        /**
         * Context gathering configuration section.
         */
        public static final class Context {

                /** How often to check for context changes (in seconds). */
                public static final ConfigPath<Double> CHECK_FREQUENCY = ConfigPath.of(
                                "music_system.algorithm.context.check_frequency",
                                Double.class,
                                1.0,
                                "Context check frequency in seconds");

                /** Whether to enable context caching for efficiency. */
                public static final ConfigPath<Boolean> ENABLE_CACHING = ConfigPath.of(
                                "music_system.algorithm.context.enable_caching",
                                Boolean.class,
                                true,
                                "Enable context caching for performance");

                /** Context cache duration in seconds. */
                public static final ConfigPath<Integer> CACHE_DURATION_SECONDS = ConfigPath.of(
                                "music_system.algorithm.context.cache_duration_seconds",
                                Integer.class,
                                5,
                                "How long to cache context data");
        }

        // ========================================
        // STATE MACHINE CONFIGURATION PATHS
        // ========================================

        /**
         * State machine configuration section.
         */
        public static final class StateMachine {

                /** Initial state when the mod loads. */
                public static final ConfigPath<String> INITIAL_STATE = ConfigPath.of(
                                "music_system.state_machine.initial_state",
                                String.class,
                                "IDLE.MONITORING",
                                "Initial state when mod loads");

                /** Timeout for state transitions in milliseconds. */
                public static final ConfigPath<Integer> TRANSITION_TIMEOUT_MS = ConfigPath.of(
                                "music_system.state_machine.transition_timeout_ms",
                                Integer.class,
                                10000,
                                "Maximum time to wait for state transitions");

                /** States that can be preempted by high-priority triggers. */
                public static final ConfigPath<List<String>> ALLOWED_PREEMPTIVE_STATES = ConfigPath.of(
                                "music_system.state_machine.allowed_preemptive_states",
                                asListType(String.class),
                                List.of("IDLE.MONITORING", "IDLE.COOLDOWN_WAITING"),
                                "States that can be preempted by triggers");

                /** Whether to log state transitions for debugging. */
                public static final ConfigPath<Boolean> LOG_TRANSITIONS = ConfigPath.of(
                                "music_system.state_machine.log_transitions",
                                Boolean.class,
                                false,
                                "Enable state transition logging");
        }

        // ========================================
        // STATE MANAGEMENT CONFIGURATION PATHS
        // ========================================

        /**
         * State management configuration section for context and state control.
         */
        public static final class StateManagement {

                /** Number of previous contexts to store for similarity matching. */
                public static final ConfigPath<Integer> CONTEXT_HISTORY_SIZE = ConfigPath.of(
                                "music_system.state_management.context_history_size",
                                Integer.class,
                                10,
                                "Number of contexts to store for track selection");

                /** Whether to allow preemptive triggers to interrupt current processing. */
                public static final ConfigPath<Boolean> ALLOW_PREEMPTION = ConfigPath.of(
                                "music_system.state_management.allow_preemption",
                                Boolean.class,
                                true,
                                "Allow combat triggers to interrupt processing");

                /** List of trigger types that can preempt current state. */
                public static final ConfigPath<List<String>> PREEMPTIVE_TRIGGERS = ConfigPath.of(
                                "music_system.state_management.preemptive_triggers",
                                asListType(String.class),
                                List.of("BOSS_COMBAT", "NORMAL_COMBAT"),
                                "Trigger types that can preempt current state");

                /** Whether to reset context after successful pipeline completion. */
                public static final ConfigPath<Boolean> RESET_ON_SUCCESS = ConfigPath.of(
                                "music_system.state_management.reset_on_success",
                                Boolean.class,
                                true,
                                "Reset context after successful playback (Algorithm.md:76)");

                /** Whether to reset context after pipeline errors. */
                public static final ConfigPath<Boolean> RESET_ON_ERROR = ConfigPath.of(
                                "music_system.state_management.reset_on_error",
                                Boolean.class,
                                true,
                                "Reset context after pipeline errors (Algorithm.md:76)");
        }

        // ========================================
        // STRATEGY CONFIGURATION PATHS
        // ========================================

        /**
         * Debouncing strategy configuration section.
         */
        public static final class Debouncing {

                // Biome change debouncing - Time window
                public static final ConfigPath<String> BIOME_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.biome.type",
                                String.class,
                                "time_window",
                                "Biome debouncing strategy type");

                public static final ConfigPath<Double> BIOME_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.biome.window_seconds",
                                Double.class,
                                5.0,
                                "Biome change time window duration");

                public static final ConfigPath<Double> BIOME_MIN_TIME_BETWEEN_TRIGGERS = ConfigPath.of(
                                "music_system.strategies.debouncing.biome.min_time_between_triggers",
                                Double.class,
                                3.0,
                                "Minimum time between biome triggers");

                // Height band change debouncing - Time window
                public static final ConfigPath<String> HEIGHT_BAND_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.height_band.type",
                                String.class,
                                "time_window",
                                "Height band debouncing strategy type");

                public static final ConfigPath<Double> HEIGHT_BAND_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.height_band.window_seconds",
                                Double.class,
                                4.0,
                                "Height band change time window duration");

                public static final ConfigPath<Double> HEIGHT_BAND_MIN_TIME_BETWEEN_TRIGGERS = ConfigPath.of(
                                "music_system.strategies.debouncing.height_band.min_time_between_triggers",
                                Double.class,
                                2.0,
                                "Minimum time between height band triggers");

                // Combat debouncing - Time window
                public static final ConfigPath<String> COMBAT_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.combat.type",
                                String.class,
                                "time_window",
                                "Combat debouncing strategy type");

                public static final ConfigPath<Double> COMBAT_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.combat.window_seconds",
                                Double.class,
                                5.0,
                                "Combat change time window duration");

                public static final ConfigPath<Double> COMBAT_MIN_TIME_BETWEEN_TRIGGERS = ConfigPath.of(
                                "music_system.strategies.debouncing.combat.min_time_between_triggers",
                                Double.class,
                                3.0,
                                "Minimum time between combat triggers");

                // Dimension change debouncing - Time window
                public static final ConfigPath<String> DIMENSION_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.dimension.type",
                                String.class,
                                "time_window",
                                "Dimension debouncing strategy type");

                public static final ConfigPath<Double> DIMENSION_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.dimension.window_seconds",
                                Double.class,
                                10.0,
                                "Dimension change time window duration");

                public static final ConfigPath<Double> DIMENSION_MIN_TIME_BETWEEN_TRIGGERS = ConfigPath.of(
                                "music_system.strategies.debouncing.dimension.min_time_between_triggers",
                                Double.class,
                                5.0,
                                "Minimum time between dimension triggers");

                // Time of day debouncing - Time window
                public static final ConfigPath<String> TIME_OF_DAY_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.time_of_day.type",
                                String.class,
                                "time_window",
                                "Time of day debouncing strategy type");

                public static final ConfigPath<Double> TIME_OF_DAY_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.time_of_day.window_seconds",
                                Double.class,
                                30.0,
                                "Time of day change time window duration");

                public static final ConfigPath<Double> TIME_OF_DAY_MIN_TIME_BETWEEN_TRIGGERS = ConfigPath.of(
                                "music_system.strategies.debouncing.time_of_day.min_time_between_triggers",
                                Double.class,
                                30.0,
                                "Minimum time between time of day triggers");

                // Weather debouncing - Time window
                public static final ConfigPath<String> WEATHER_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.weather.type",
                                String.class,
                                "time_window",
                                "Weather debouncing strategy type");

                public static final ConfigPath<Double> WEATHER_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.weather.window_seconds",
                                Double.class,
                                30.0,
                                "Weather change time window duration");

                public static final ConfigPath<Double> WEATHER_MIN_TIME_BETWEEN_TRIGGERS = ConfigPath.of(
                                "music_system.strategies.debouncing.weather.min_time_between_triggers",
                                Double.class,
                                30.0,
                                "Minimum time between weather triggers");

                // Structure discovery debouncing - One-time per structure
                public static final ConfigPath<String> STRUCTURE_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.structure.type",
                                String.class,
                                "one_time",
                                "Structure debouncing strategy type");

                public static final ConfigPath<Boolean> STRUCTURE_TRACK_DISCOVERED = ConfigPath.of(
                                "music_system.strategies.debouncing.structure.track_discovered_structures",
                                Boolean.class,
                                true,
                                "Track discovered structures to prevent repeat triggers");

                public static final ConfigPath<Integer> STRUCTURE_MAX_TRACKED = ConfigPath.of(
                                "music_system.strategies.debouncing.structure.max_tracked_structures",
                                Integer.class,
                                100,
                                "Maximum number of discovered structures to track");

                // Health change debouncing - Hysteresis
                public static final ConfigPath<String> HEALTH_TYPE = ConfigPath.of(
                                "music_system.strategies.debouncing.health.type",
                                String.class,
                                "hysteresis",
                                "Health debouncing strategy type");

                public static final ConfigPath<Double> HEALTH_ENTER_THRESHOLD = ConfigPath.of(
                                "music_system.strategies.debouncing.health.enter_threshold",
                                Double.class,
                                0.30,
                                "Health threshold to enter critical state");

                public static final ConfigPath<Double> HEALTH_EXIT_THRESHOLD = ConfigPath.of(
                                "music_system.strategies.debouncing.health.exit_threshold",
                                Double.class,
                                0.60,
                                "Health threshold to exit critical state");

                public static final ConfigPath<Double> HEALTH_MIN_STATE_DURATION_SECONDS = ConfigPath.of(
                                "music_system.strategies.debouncing.health.min_state_duration_seconds",
                                Double.class,
                                2.0,
                                "Minimum duration in critical health state");
        }

        /**
         * Probability strategy configuration section.
         */
        public static final class Probability {

                /** Probability calculation strategy type. */
                public static final ConfigPath<String> TYPE = ConfigPath.of(
                                "music_system.strategies.probability.type",
                                String.class,
                                "adaptive",
                                "Probability calculation strategy");

                /** Base probability multiplier for recent activity. */
                public static final ConfigPath<Double> BASE_RECENT_ACTIVITY = ConfigPath.of(
                                "music_system.strategies.probability.base_multipliers.recent_activity",
                                Double.class,
                                0.7,
                                "Probability reduction for recent activity");

                /** Time bonus multiplier for long periods without music. */
                public static final ConfigPath<Double> BASE_TIME_BONUS = ConfigPath.of(
                                "music_system.strategies.probability.base_multipliers.time_bonus",
                                Double.class,
                                1.3,
                                "Probability bonus for long inactivity");

                /** Maximum bonus multiplier. */
                public static final ConfigPath<Double> BASE_MAX_BONUS = ConfigPath.of(
                                "music_system.strategies.probability.base_multipliers.max_bonus",
                                Double.class,
                                2.0,
                                "Maximum probability bonus");

                /** Minimum probability floor. */
                public static final ConfigPath<Double> BASE_MIN_PROBABILITY = ConfigPath.of(
                                "music_system.strategies.probability.base_multipliers.min_probability",
                                Double.class,
                                0.05,
                                "Minimum probability floor");

                /** Time threshold for bonus in minutes. */
                public static final ConfigPath<Integer> TIME_BONUS_THRESHOLD_MINUTES = ConfigPath.of(
                                "music_system.strategies.probability.time_adjustments.time_bonus_threshold_minutes",
                                Integer.class,
                                15,
                                "Minutes threshold for time bonus");

                /** Probability increase per minute. */
                public static final ConfigPath<Double> TIME_BONUS_PER_MINUTE = ConfigPath.of(
                                "music_system.strategies.probability.time_adjustments.time_bonus_per_minute",
                                Double.class,
                                0.1,
                                "Probability increase per minute");
        }

        /**
         * Track selection strategy configuration section.
         */
        public static final class TrackSelection {

                /** Track selection strategy type. */
                public static final ConfigPath<String> TYPE = ConfigPath.of(
                                "music_system.strategies.track_selection.type",
                                String.class,
                                "similarity_based",
                                "Track selection strategy");

                /** Minimum similarity score for track matching. */
                public static final ConfigPath<Double> MIN_SIMILARITY = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.min_similarity",
                                Double.class,
                                0.7,
                                "Minimum similarity for track reuse");

                /** Weight for biome factor in similarity calculation. */
                public static final ConfigPath<Double> WEIGHT_BIOME = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.weights.biome",
                                Double.class,
                                0.3,
                                "Biome weight in similarity calculation");

                /** Weight for weather factor in similarity calculation. */
                public static final ConfigPath<Double> WEIGHT_WEATHER = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.weights.weather",
                                Double.class,
                                0.15,
                                "Weather weight in similarity calculation");

                /** Weight for time factor in similarity calculation. */
                public static final ConfigPath<Double> WEIGHT_TIME = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.weights.time",
                                Double.class,
                                0.15,
                                "Time weight in similarity calculation");

                /** Weight for activity factor in similarity calculation. */
                public static final ConfigPath<Double> WEIGHT_ACTIVITY = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.weights.activity",
                                Double.class,
                                0.2,
                                "Activity weight in similarity calculation");

                /** Weight for combat factor in similarity calculation. */
                public static final ConfigPath<Double> WEIGHT_COMBAT = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.weights.combat",
                                Double.class,
                                0.1,
                                "Combat weight in similarity calculation");

                /** Weight for dimension factor in similarity calculation. */
                public static final ConfigPath<Double> WEIGHT_DIMENSION = ConfigPath.of(
                                "music_system.strategies.track_selection.similarity.weights.dimension",
                                Double.class,
                                0.1,
                                "Dimension weight in similarity calculation");

                /** Probability of generating new track vs reusing existing. */
                public static final ConfigPath<Double> NEW_GENERATION_PROBABILITY = ConfigPath.of(
                                "music_system.strategies.track_selection.generation.new_generation_probability",
                                Double.class,
                                0.3,
                                "Probability of generating new track");

                /** Whether to fallback to similar tracks if generation fails. */
                public static final ConfigPath<Boolean> FALLBACK_TO_SIMILAR = ConfigPath.of(
                                "music_system.strategies.track_selection.generation.fallback_to_similar",
                                Boolean.class,
                                true,
                                "Fallback to similar tracks on generation failure");

                /** Maximum generation attempts before giving up. */
                public static final ConfigPath<Integer> MAX_ATTEMPTS = ConfigPath.of(
                                "music_system.strategies.track_selection.generation.max_attempts",
                                Integer.class,
                                3,
                                "Maximum generation attempts");
        }

        /**
         * Context validation strategy configuration section.
         */
        public static final class ContextValidation {

                /** Context validation strategy type. */
                public static final ConfigPath<String> TYPE = ConfigPath.of(
                                "music_system.strategies.context_validation.type",
                                String.class,
                                "basic",
                                "Context validation strategy type");

                /** Whether to enable strict validation mode. */
                public static final ConfigPath<Boolean> STRICT_MODE = ConfigPath.of(
                                "music_system.strategies.context_validation.strict_mode",
                                Boolean.class,
                                false,
                                "Enable strict validation (all fields required)");

                /** Timeout for context validation in milliseconds. */
                public static final ConfigPath<Integer> TIMEOUT_MS = ConfigPath.of(
                                "music_system.strategies.context_validation.timeout_ms",
                                Integer.class,
                                1000,
                                "Context validation timeout");

                /** Maximum age of context data in seconds before considered stale. */
                public static final ConfigPath<Integer> MAX_CONTEXT_AGE_SECONDS = ConfigPath.of(
                                "music_system.strategies.context_validation.max_context_age_seconds",
                                Integer.class,
                                10,
                                "Maximum context age before considered stale");

                /** Whether to allow incomplete context data with warnings. */
                public static final ConfigPath<Boolean> ALLOW_INCOMPLETE_WITH_WARNINGS = ConfigPath.of(
                                "music_system.strategies.context_validation.allow_incomplete_with_warnings",
                                Boolean.class,
                                true,
                                "Allow incomplete context with warnings");

                /** Minimum light level (0-15) for valid context. */
                public static final ConfigPath<Integer> MIN_LIGHT_LEVEL = ConfigPath.of(
                                "music_system.strategies.context_validation.min_light_level",
                                Integer.class,
                                0,
                                "Minimum valid light level");

                /** Maximum light level (0-15) for valid context. */
                public static final ConfigPath<Integer> MAX_LIGHT_LEVEL = ConfigPath.of(
                                "music_system.strategies.context_validation.max_light_level",
                                Integer.class,
                                15,
                                "Maximum valid light level");

                /** Minimum Y coordinate for valid context. */
                public static final ConfigPath<Integer> MIN_HEIGHT = ConfigPath.of(
                                "music_system.strategies.context_validation.min_height",
                                Integer.class,
                                -64,
                                "Minimum valid Y coordinate");

                /** Maximum Y coordinate for valid context. */
                public static final ConfigPath<Integer> MAX_HEIGHT = ConfigPath.of(
                                "music_system.strategies.context_validation.max_height",
                                Integer.class,
                                320,
                                "Maximum valid Y coordinate");

                /** Required context fields that must be non-null/non-empty. */
                public static final ConfigPath<List<String>> REQUIRED_FIELDS = ConfigPath.of(
                                "music_system.strategies.context_validation.required_fields",
                                asListType(String.class),
                                List.of("biomeCategory", "dimension", "timeOfDay"),
                                "Context fields that must be present");

                /** Optional context fields that generate warnings if missing. */
                public static final ConfigPath<List<String>> OPTIONAL_FIELDS = ConfigPath.of(
                                "music_system.strategies.context_validation.optional_fields",
                                asListType(String.class),
                                List.of("weather", "currentActivity", "nearbyStructure"),
                                "Context fields that are optional but recommended");
        }

        /**
         * Cooldown strategy configuration section.
         */
        public static final class Cooldown {

                /** Cooldown strategy type. */
                public static final ConfigPath<String> TYPE = ConfigPath.of(
                                "music_system.strategies.cooldown.type",
                                String.class,
                                "adaptive",
                                "Cooldown strategy type");

                /** Base cooldown duration in minutes. */
                public static final ConfigPath<Integer> BASE_DURATION_MINUTES = ConfigPath.of(
                                "music_system.strategies.cooldown.base_duration_minutes",
                                Integer.class,
                                8,
                                "Base cooldown duration");

                /** Frequency setting for cooldown ranges. */
                public static final ConfigPath<String> FREQUENCY_SETTING = ConfigPath.of(
                                "music_system.strategies.cooldown.frequency_setting",
                                String.class,
                                "normal",
                                "Frequency setting (rare/normal/frequent)");

                /** Cooldown range for rare frequency. */
                public static final ConfigPath<List<Integer>> FREQUENCY_RARE = ConfigPath.of(
                                "music_system.strategies.cooldown.frequency_ranges.rare",
                                asListType(Integer.class),
                                List.of(8, 12),
                                "Rare frequency cooldown range [min, max]");

                /** Cooldown range for normal frequency. */
                public static final ConfigPath<List<Integer>> FREQUENCY_NORMAL = ConfigPath.of(
                                "music_system.strategies.cooldown.frequency_ranges.normal",
                                asListType(Integer.class),
                                List.of(6, 10),
                                "Normal frequency cooldown range [min, max]");

                /** Cooldown range for frequent frequency. */
                public static final ConfigPath<List<Integer>> FREQUENCY_FREQUENT = ConfigPath.of(
                                "music_system.strategies.cooldown.frequency_ranges.frequent",
                                asListType(Integer.class),
                                List.of(4, 8),
                                "Frequent frequency cooldown range [min, max]");

                /** Activity reduction multiplier for adaptive cooldown. */
                public static final ConfigPath<Double> ADAPTIVE_ACTIVITY_REDUCTION = ConfigPath.of(
                                "music_system.strategies.cooldown.adaptive.activity_reduction",
                                Double.class,
                                0.8,
                                "Cooldown reduction for high activity");

                /** Saturation increase multiplier for adaptive cooldown. */
                public static final ConfigPath<Double> ADAPTIVE_SATURATION_INCREASE = ConfigPath.of(
                                "music_system.strategies.cooldown.adaptive.saturation_increase",
                                Double.class,
                                1.5,
                                "Cooldown increase for saturation");

                /** Maximum cooldown multiplier. */
                public static final ConfigPath<Double> ADAPTIVE_MAX_MULTIPLIER = ConfigPath.of(
                                "music_system.strategies.cooldown.adaptive.max_multiplier",
                                Double.class,
                                2.0,
                                "Maximum cooldown multiplier");

                /**
                 * Seconds to wait when generation and the similar-track search both fail.
                 * This is not the play-duration roll.
                 */
                public static final ConfigPath<Integer> FAILURE_COOLDOWN_SECONDS = ConfigPath.of(
                                "music_system.strategies.cooldown.failure_cooldown_seconds",
                                Integer.class,
                                60,
                                "Seconds to wait after generation and similar-track search both fail");
        }

        // ========================================
        // TRIGGER CONFIGURATION PATHS
        // ========================================

        /**
         * Trigger configuration section with individual trigger settings.
         */
        public static final class Triggers {

                // Biome change trigger
                public static final ConfigPath<Double> BIOME_CHANGE_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.biome_change.probability",
                                Double.class,
                                0.1,
                                "Probability for biome change trigger");

                public static final ConfigPath<Boolean> BIOME_CHANGE_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.biome_change.preemptive",
                                Boolean.class,
                                false,
                                "Whether biome change is preemptive");

                public static final ConfigPath<Boolean> BIOME_CHANGE_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.biome_change.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for biome changes");

                // Time change trigger
                public static final ConfigPath<Double> TIME_CHANGE_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.time_change.probability",
                                Double.class,
                                0.1,
                                "Probability for time change trigger");

                public static final ConfigPath<Boolean> TIME_CHANGE_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.time_change.preemptive",
                                Boolean.class,
                                false,
                                "Whether time change is preemptive");

                public static final ConfigPath<Boolean> TIME_CHANGE_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.time_change.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for time changes");

                // Height change trigger
                public static final ConfigPath<Double> HEIGHT_CHANGE_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.height_change.probability",
                                Double.class,
                                0.1,
                                "Probability for height change trigger");

                public static final ConfigPath<Boolean> HEIGHT_CHANGE_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.height_change.preemptive",
                                Boolean.class,
                                false,
                                "Whether height change is preemptive");

                public static final ConfigPath<Boolean> HEIGHT_CHANGE_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.height_change.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for height changes");

                // Combat start trigger
                public static final ConfigPath<Double> COMBAT_START_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.combat_start.probability",
                                Double.class,
                                0.5,
                                "Probability for combat start trigger");

                public static final ConfigPath<Boolean> COMBAT_START_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.combat_start.preemptive",
                                Boolean.class,
                                true,
                                "Whether combat start is preemptive");

                public static final ConfigPath<Boolean> COMBAT_START_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.combat_start.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for combat starts");

                // Boss proximity trigger
                public static final ConfigPath<Double> BOSS_PROXIMITY_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.boss_proximity.probability",
                                Double.class,
                                1.0,
                                "Probability for boss proximity trigger");

                public static final ConfigPath<Boolean> BOSS_PROXIMITY_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.boss_proximity.preemptive",
                                Boolean.class,
                                true,
                                "Whether boss proximity is preemptive");

                public static final ConfigPath<Boolean> BOSS_PROXIMITY_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.boss_proximity.debounce_enabled",
                                Boolean.class,
                                false,
                                "Enable debouncing for boss proximity");

                // Dimension change trigger
                public static final ConfigPath<Double> DIMENSION_CHANGE_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.dimension_change.probability",
                                Double.class,
                                0.8,
                                "Probability for dimension change trigger");

                public static final ConfigPath<Boolean> DIMENSION_CHANGE_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.dimension_change.preemptive",
                                Boolean.class,
                                true,
                                "Whether dimension change is preemptive");

                public static final ConfigPath<Boolean> DIMENSION_CHANGE_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.dimension_change.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for dimension changes");

                // Critical health trigger
                public static final ConfigPath<Double> CRITICAL_HEALTH_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.critical_health.probability",
                                Double.class,
                                0.7,
                                "Probability for critical health trigger");

                public static final ConfigPath<Boolean> CRITICAL_HEALTH_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.critical_health.preemptive",
                                Boolean.class,
                                true,
                                "Whether critical health is preemptive");

                public static final ConfigPath<Boolean> CRITICAL_HEALTH_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.critical_health.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for critical health");

                // Weather change trigger
                public static final ConfigPath<Double> WEATHER_CHANGE_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.weather_change.probability",
                                Double.class,
                                0.1,
                                "Probability for weather change trigger");

                public static final ConfigPath<Boolean> WEATHER_CHANGE_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.weather_change.preemptive",
                                Boolean.class,
                                false,
                                "Whether weather change is preemptive");

                public static final ConfigPath<Boolean> WEATHER_CHANGE_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.weather_change.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for weather changes");

                // Structure discovery trigger
                public static final ConfigPath<Double> STRUCTURE_DISCOVERY_PROBABILITY = ConfigPath.of(
                                "music_system.triggers.structure_discovery.probability",
                                Double.class,
                                0.2,
                                "Probability for structure discovery trigger");

                public static final ConfigPath<Boolean> STRUCTURE_DISCOVERY_PREEMPTIVE = ConfigPath.of(
                                "music_system.triggers.structure_discovery.preemptive",
                                Boolean.class,
                                false,
                                "Whether structure discovery is preemptive");

                public static final ConfigPath<Boolean> STRUCTURE_DISCOVERY_DEBOUNCE_ENABLED = ConfigPath.of(
                                "music_system.triggers.structure_discovery.debounce_enabled",
                                Boolean.class,
                                true,
                                "Enable debouncing for structure discovery");
        }

        // ========================================
        // AUDIO CONFIGURATION PATHS
        // ========================================

        /**
         * Audio system configuration section.
         */
        public static final class Audio {

                // Volume settings
                public static final ConfigPath<Double> VOLUME_MASTER = ConfigPath.of(
                                "music_system.audio.volume.master",
                                Double.class,
                                1.0,
                                "Master volume (0.0-1.0)");

                public static final ConfigPath<Double> VOLUME_MUSIC = ConfigPath.of(
                                "music_system.audio.volume.music",
                                Double.class,
                                1.0,
                                "Music volume (0.0-1.0)");

                public static final ConfigPath<Boolean> VOLUME_RELATIVE_TO_MINECRAFT = ConfigPath.of(
                                "music_system.audio.volume.relative_to_minecraft",
                                Boolean.class,
                                true,
                                "Volume relative to Minecraft's music volume");

                // Playback settings
                public static final ConfigPath<Double> PLAYBACK_FADE_IN_DURATION = ConfigPath.of(
                                "music_system.audio.playback.fade_in_duration",
                                Double.class,
                                2.0,
                                "Fade in duration in seconds");

                public static final ConfigPath<Double> PLAYBACK_FADE_OUT_DURATION = ConfigPath.of(
                                "music_system.audio.playback.fade_out_duration",
                                Double.class,
                                6.0,
                                "Fade out duration in seconds (1.0-15.0)");

                public static final ConfigPath<String> PLAYBACK_CROSSFADE_CURVE = ConfigPath.of(
                                "music_system.audio.playback.crossfade_curve",
                                String.class,
                                "equal_power",
                                "Crossfade curve: equal_power or linear");

                public static final ConfigPath<Double> PLAYBACK_DUCK_LEVEL = ConfigPath.of(
                                "music_system.audio.playback.duck_level",
                                Double.class,
                                0.25,
                                "Ducked gain multiplier (0.0-1.0)");

                public static final ConfigPath<Integer> PLAYBACK_DUCK_DURATION_MS = ConfigPath.of(
                                "music_system.audio.playback.duck_duration_ms",
                                Integer.class,
                                500,
                                "Duck ramp duration in milliseconds");

                public static final ConfigPath<Boolean> PLAYBACK_DISABLE_VANILLA_MUSIC = ConfigPath.of(
                                "music_system.audio.playback.disable_vanilla_music",
                                Boolean.class,
                                true,
                                "Disable vanilla music when AI music plays");

                public static final ConfigPath<List<String>> PLAYBACK_PREFERRED_FORMATS = ConfigPath.of(
                                "music_system.audio.playback.preferred_formats",
                                asListType(String.class),
                                List.of("ogg", "mp3", "wav"),
                                "Preferred audio formats in order");

                // File management
                public static final ConfigPath<Integer> FILES_MAX_CACHED_TRACKS = ConfigPath.of(
                                "music_system.audio.files.max_cached_tracks",
                                Integer.class,
                                10,
                                "Maximum tracks to keep in memory");

                public static final ConfigPath<Boolean> FILES_PRELOAD_NEXT = ConfigPath.of(
                                "music_system.audio.files.preload_next",
                                Boolean.class,
                                true,
                                "Preload next track for smooth transitions");

                public static final ConfigPath<String> FILES_QUALITY = ConfigPath.of(
                                "music_system.audio.files.quality",
                                String.class,
                                "high",
                                "Audio quality setting (low/medium/high)");

                public static final ConfigPath<String> FILES_COMPRESSION = ConfigPath.of(
                                "music_system.audio.files.compression",
                                String.class,
                                "balanced",
                                "Compression setting (none/fast/balanced/max)");
        }

        // ========================================
        // SERVER CONFIGURATION PATHS
        // ========================================

        /**
         * External server configuration section.
         */
        public static final class Server {

                // API settings
                public static final ConfigPath<Integer> API_TIMEOUT_SECONDS = ConfigPath.of(
                                "music_system.server.api.timeout_seconds",
                                Integer.class,
                                30,
                                "API request timeout in seconds");

                public static final ConfigPath<Integer> API_MAX_RETRIES = ConfigPath.of(
                                "music_system.server.api.max_retries",
                                Integer.class,
                                3,
                                "Maximum API retry attempts");

                public static final ConfigPath<Integer> API_RETRY_DELAY_SECONDS = ConfigPath.of(
                                "music_system.server.api.retry_delay_seconds",
                                Integer.class,
                                2,
                                "Delay between API retries");

                // Authentication
                public static final ConfigPath<String> AUTH_API_KEY = ConfigPath.of(
                                "music_system.server.auth.api_key",
                                String.class,
                                "",
                                "API key for server authentication");

                public static final ConfigPath<String> AUTH_USER_ID = ConfigPath.of(
                                "music_system.server.auth.user_id",
                                String.class,
                                "",
                                "User ID for server authentication");

                public static final ConfigPath<String> AUTH_TIER = ConfigPath.of(
                                "music_system.server.auth.tier",
                                String.class,
                                "free",
                                "Subscription tier (free/basic/premium)");

                // Request settings
                public static final ConfigPath<Integer> REQUESTS_MAX_CONCURRENT = ConfigPath.of(
                                "music_system.server.requests.max_concurrent",
                                Integer.class,
                                1,
                                "Maximum concurrent generation requests");

                public static final ConfigPath<Integer> REQUESTS_QUEUE_SIZE = ConfigPath.of(
                                "music_system.server.requests.queue_size",
                                Integer.class,
                                5,
                                "Request queue size");

                public static final ConfigPath<Boolean> REQUESTS_COMPRESS = ConfigPath.of(
                                "music_system.server.requests.compress_requests",
                                Boolean.class,
                                true,
                                "Enable request compression");
        }

        // ========================================
        // CONTEXT COMPARISON CONFIGURATION PATHS
        // ========================================

        /**
         * Context comparison configuration section.
         * Controls which property changes are considered "trigger-worthy" and can
         * initiate music playback.
         */
        public static final class ContextComparison {

                /** Whether biome category changes are trigger-worthy. */
                public static final ConfigPath<Boolean> BIOME_CATEGORY_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.biome_category",
                                Boolean.class,
                                true,
                                "Whether biome category changes are trigger-worthy");

                /** Whether dimension changes are trigger-worthy. */
                public static final ConfigPath<Boolean> DIMENSION_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.dimension",
                                Boolean.class,
                                true,
                                "Whether dimension changes are trigger-worthy");

                /** Whether height band changes are trigger-worthy. */
                public static final ConfigPath<Boolean> HEIGHT_BAND_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.height_band",
                                Boolean.class,
                                true,
                                "Whether height band changes are trigger-worthy");

                /** Whether combat state changes are trigger-worthy. */
                public static final ConfigPath<Boolean> IN_COMBAT_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.in_combat",
                                Boolean.class,
                                true,
                                "Whether combat state changes are trigger-worthy");

                /** Whether structure proximity changes are trigger-worthy. */
                public static final ConfigPath<Boolean> NEARBY_STRUCTURE_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.nearby_structure",
                                Boolean.class,
                                true,
                                "Whether structure proximity changes are trigger-worthy");

                /** Whether time of day changes are trigger-worthy. */
                public static final ConfigPath<Boolean> TIME_OF_DAY_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.time_of_day",
                                Boolean.class,
                                true,
                                "Whether time of day changes are trigger-worthy");

                /** Whether weather changes are trigger-worthy. */
                public static final ConfigPath<Boolean> WEATHER_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.weather",
                                Boolean.class,
                                true,
                                "Whether weather changes are trigger-worthy");

                /** Whether health level changes are trigger-worthy. */
                public static final ConfigPath<Boolean> HEALTH_LEVEL_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.health_level",
                                Boolean.class,
                                true,
                                "Whether health level changes are trigger-worthy");

                /** Whether boss proximity changes are trigger-worthy. */
                public static final ConfigPath<Boolean> NEAR_BOSS_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.near_boss",
                                Boolean.class,
                                true,
                                "Whether boss proximity changes are trigger-worthy");

                /** Whether underground status changes are trigger-worthy. */
                public static final ConfigPath<Boolean> UNDERGROUND_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.underground",
                                Boolean.class,
                                false,
                                "Whether underground status changes are trigger-worthy");

                /** Whether activity changes are trigger-worthy. */
                public static final ConfigPath<Boolean> CURRENT_ACTIVITY_IS_TRIGGER = ConfigPath.of(
                                "music_system.algorithm.context_comparison.trigger_properties.current_activity",
                                Boolean.class,
                                false,
                                "Whether activity changes are trigger-worthy");
        }

        // ========================================
        // ALGORITHM-SPECIFIC DETECTION CONFIGURATION PATHS
        // ========================================

        /**
         * Combat detection configuration section.
         * Based on Algorithm.md combat detection rules.
         */
        public static final class CombatDetection {

                // Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
                public static final ConfigPath<Integer> RULE1_MOB_COUNT_THRESHOLD = ConfigPath.of(
                                "music_system.algorithm.combat_detection.rule1_mob_count_threshold",
                                Integer.class,
                                5,
                                "Mob count threshold for immediate combat (Rule 1)");

                // Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
                public static final ConfigPath<Integer> RULE2_MIN_MOB_COUNT = ConfigPath.of(
                                "music_system.algorithm.combat_detection.rule2_min_mob_count",
                                Integer.class,
                                3,
                                "Minimum mob count for Rule 2 combat detection");

                public static final ConfigPath<Integer> RULE2_MAX_MOB_COUNT = ConfigPath.of(
                                "music_system.algorithm.combat_detection.rule2_max_mob_count",
                                Integer.class,
                                4,
                                "Maximum mob count for Rule 2 combat detection");

                // Rule 3: 1-2 mobs targeting + multiple damage exchanges = COMBAT
                public static final ConfigPath<Integer> RULE3_MIN_MOB_COUNT = ConfigPath.of(
                                "music_system.algorithm.combat_detection.rule3_min_mob_count",
                                Integer.class,
                                1,
                                "Minimum mob count for Rule 3 combat detection");

                public static final ConfigPath<Integer> RULE3_MAX_MOB_COUNT = ConfigPath.of(
                                "music_system.algorithm.combat_detection.rule3_max_mob_count",
                                Integer.class,
                                2,
                                "Maximum mob count for Rule 3 combat detection");

                // Additional combat detection settings
                public static final ConfigPath<Integer> DAMAGE_EXCHANGE_COUNT_THRESHOLD = ConfigPath.of(
                                "music_system.algorithm.combat_detection.damage_exchange_count_threshold",
                                Integer.class,
                                2,
                                "Number of damage exchanges required for Rule 3");

                public static final ConfigPath<Double> DAMAGE_EXCHANGE_TIME_WINDOW_SECONDS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.damage_exchange_time_window_seconds",
                                Double.class,
                                5.0,
                                "Time window for counting damage exchanges (seconds)");

                // Boss proximity detection
                public static final ConfigPath<Double> BOSS_PROXIMITY_RADIUS_BLOCKS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.boss_proximity_radius_blocks",
                                Double.class,
                                32.0,
                                "Radius for boss proximity detection (blocks)");

                /**
                 * Seconds to wait for a combat generation before falling back
                 * to a saved combat track. Missing or unset uses 8.0 s.
                 */
                public static final ConfigPath<Double> GENERATION_WAIT_SECONDS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.generation_wait_seconds",
                                Double.class,
                                8.0,
                                "Combat generation wait in seconds (default 8.0)");

                /**
                 * Combat minimum play floor in seconds. Missing or unset uses 25.0.
                 */
                public static final ConfigPath<Double> MIN_PLAY_SECONDS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.min_play_seconds",
                                Double.class,
                                25.0,
                                "Combat minimum play floor in seconds (15.0-45.0)");

                /**
                 * Full plays allowed for one looping combat or boss track.
                 * Missing or unset uses 3.
                 */
                public static final ConfigPath<Integer> LOOP_CAP = ConfigPath.of(
                                "music_system.algorithm.combat_detection.loop_cap",
                                Integer.class,
                                3,
                                "Combat and boss loop cap (1-10)");

                /**
                 * Seconds to wait after combat music ends before another
                 * non-boss combat trigger can start music. Missing uses 60.0.
                 */
                public static final ConfigPath<Double> REENTRY_COOLDOWN_SECONDS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.reentry_cooldown_seconds",
                                Double.class,
                                60.0,
                                "Post-combat re-entry cooldown in seconds (45.0-60.0)");

                /**
                 * Continuous combat-music stretch in seconds. Missing uses 420.0.
                 */
                public static final ConfigPath<Double> MARATHON_SECONDS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.marathon_seconds",
                                Double.class,
                                420.0,
                                "Continuous combat stretch in seconds (360.0-480.0)");

                /**
                 * Combat-music cooldown after a marathon stretch, in seconds.
                 * Missing uses 150.0.
                 */
                public static final ConfigPath<Double> MARATHON_BREATHER_SECONDS = ConfigPath.of(
                                "music_system.algorithm.combat_detection.marathon_breather_seconds",
                                Double.class,
                                150.0,
                                "Marathon combat-music breather in seconds (120.0-180.0)");

                // Combat detection control
                public static final ConfigPath<Boolean> ENABLED = ConfigPath.of(
                                "music_system.algorithm.combat_detection.enabled",
                                Boolean.class,
                                true,
                                "Enable combat detection");

                public static final ConfigPath<Float> SENSITIVITY = ConfigPath.of(
                                "music_system.algorithm.combat_detection.sensitivity",
                                Float.class,
                                1.0f,
                                "Combat detection sensitivity (0.0-1.0)");
        }

        /**
         * Height band configuration section.
         * Based on Algorithm.md height band specifications.
         */
        public static final class HeightBands {

                // Bedrock band: Y < -32
                public static final ConfigPath<Integer> BEDROCK_MAX_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.bedrock.max_y",
                                Integer.class,
                                -32,
                                "Maximum Y level for bedrock band (exclusive)");

                public static final ConfigPath<String> BEDROCK_MUSICAL_CONTEXT = ConfigPath.of(
                                "music_system.algorithm.height_bands.bedrock.musical_context",
                                String.class,
                                "Deep underground, void proximity",
                                "Musical context description for bedrock band");

                // Deepslate band: -32 ≤ Y < 0
                public static final ConfigPath<Integer> DEEPSLATE_MIN_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.deepslate.min_y",
                                Integer.class,
                                -32,
                                "Minimum Y level for deepslate band (inclusive)");

                public static final ConfigPath<Integer> DEEPSLATE_MAX_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.deepslate.max_y",
                                Integer.class,
                                0,
                                "Maximum Y level for deepslate band (exclusive)");

                public static final ConfigPath<String> DEEPSLATE_MUSICAL_CONTEXT = ConfigPath.of(
                                "music_system.algorithm.height_bands.deepslate.musical_context",
                                String.class,
                                "Deepslate layer, deep caves",
                                "Musical context description for deepslate band");

                // Stone band: 0 ≤ Y < 63
                public static final ConfigPath<Integer> STONE_MIN_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.stone.min_y",
                                Integer.class,
                                0,
                                "Minimum Y level for stone band (inclusive)");

                public static final ConfigPath<Integer> STONE_MAX_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.stone.max_y",
                                Integer.class,
                                63,
                                "Maximum Y level for stone band (exclusive)");

                public static final ConfigPath<String> STONE_MUSICAL_CONTEXT = ConfigPath.of(
                                "music_system.algorithm.height_bands.stone.musical_context",
                                String.class,
                                "Stone layer, underground",
                                "Musical context description for stone band");

                // Surface band: 63 ≤ Y ≤ 100
                public static final ConfigPath<Integer> SURFACE_MIN_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.surface.min_y",
                                Integer.class,
                                63,
                                "Minimum Y level for surface band (inclusive)");

                public static final ConfigPath<Integer> SURFACE_MAX_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.surface.max_y",
                                Integer.class,
                                100,
                                "Maximum Y level for surface band (inclusive)");

                public static final ConfigPath<String> SURFACE_MUSICAL_CONTEXT = ConfigPath.of(
                                "music_system.algorithm.height_bands.surface.musical_context",
                                String.class,
                                "Sea level, surface world",
                                "Musical context description for surface band");

                // Mountains band: 100 < Y ≤ 250
                public static final ConfigPath<Integer> MOUNTAINS_MIN_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.mountains.min_y",
                                Integer.class,
                                100,
                                "Minimum Y level for mountains band (exclusive)");

                public static final ConfigPath<Integer> MOUNTAINS_MAX_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.mountains.max_y",
                                Integer.class,
                                250,
                                "Maximum Y level for mountains band (inclusive)");

                public static final ConfigPath<String> MOUNTAINS_MUSICAL_CONTEXT = ConfigPath.of(
                                "music_system.algorithm.height_bands.mountains.musical_context",
                                String.class,
                                "Mountain heights, elevated terrain",
                                "Musical context description for mountains band");

                // Sky band: Y > 250
                public static final ConfigPath<Integer> SKY_MIN_Y = ConfigPath.of(
                                "music_system.algorithm.height_bands.sky.min_y",
                                Integer.class,
                                250,
                                "Minimum Y level for sky band (exclusive)");

                public static final ConfigPath<String> SKY_MUSICAL_CONTEXT = ConfigPath.of(
                                "music_system.algorithm.height_bands.sky.musical_context",
                                String.class,
                                "Sky building, extreme heights",
                                "Musical context description for sky band");

                // Critical health threshold
                public static final ConfigPath<Double> CRITICAL_HEALTH_PERCENTAGE = ConfigPath.of(
                                "music_system.algorithm.health.critical_health_percentage",
                                Double.class,
                                0.3,
                                "Health percentage threshold for critical health trigger");
        }

        /**
         * Underground detection configuration section.
         * 
         * Advanced multi-factor underground detection using weighted scoring.
         * Considers sky visibility, Y-level, light level, biome type, and dimension.
         */
        public static final class UndergroundDetection {

                // Factor weights for underground detection scoring
                public static final ConfigPath<Double> SKY_VISIBILITY_WEIGHT = ConfigPath.of(
                                "music_system.algorithm.underground_detection.weights.sky_visibility",
                                Double.class,
                                0.5,
                                "Weight for sky visibility factor (0.0-1.0)");

                public static final ConfigPath<Double> Y_LEVEL_WEIGHT = ConfigPath.of(
                                "music_system.algorithm.underground_detection.weights.y_level",
                                Double.class,
                                0.25,
                                "Weight for Y-level factor (0.0-1.0)");

                public static final ConfigPath<Double> LIGHT_LEVEL_WEIGHT = ConfigPath.of(
                                "music_system.algorithm.underground_detection.weights.light_level",
                                Double.class,
                                0.15,
                                "Weight for light level factor (0.0-1.0)");

                public static final ConfigPath<Double> BIOME_WEIGHT = ConfigPath.of(
                                "music_system.algorithm.underground_detection.weights.biome",
                                Double.class,
                                0.1,
                                "Weight for cave biome detection factor (0.0-1.0)");

                public static final ConfigPath<Double> DIMENSION_WEIGHT = ConfigPath.of(
                                "music_system.algorithm.underground_detection.weights.dimension",
                                Double.class,
                                0.1,
                                "Weight for dimension ceiling factor (0.0-1.0)");

                // Detection thresholds
                public static final ConfigPath<Double> CONFIDENCE_THRESHOLD = ConfigPath.of(
                                "music_system.algorithm.underground_detection.confidence_threshold",
                                Double.class,
                                0.6,
                                "Minimum confidence score to consider player underground (0.0-1.0)");

                public static final ConfigPath<Double> CHANGE_MIN_CONFIDENCE = ConfigPath.of(
                                "music_system.algorithm.underground_detection.change_min_confidence",
                                Double.class,
                                0.7,
                                "Minimum confidence required for significant underground status change"
                                        + " (prevents flicker)");

                public static final ConfigPath<Integer> DARK_LIGHT_THRESHOLD = ConfigPath.of(
                                "music_system.algorithm.underground_detection.dark_light_threshold",
                                Integer.class,
                                7,
                                "Light level threshold for very dark areas (0-15)");

                public static final ConfigPath<Integer> AMBIENT_LIGHT_THRESHOLD = ConfigPath.of(
                                "music_system.algorithm.underground_detection.ambient_light_threshold",
                                Integer.class,
                                11,
                                "Light level threshold for ambient/moderate light (0-15)");
        }

        // ========================================
        // PLAYER SETTINGS CONFIGURATION PATHS
        // ========================================

        /**
         * Player-facing Phase 1a settings. Stored in YAML and editable on the status screen.
         */
        public static final class Player {

                /**
                 * Whether AImbient Music is on. Missing or invalid values mean on.
                 */
                public static final ConfigPath<Boolean> ENABLED = ConfigPath.of(
                                "music_system.player_settings.enabled",
                                Boolean.class,
                                true,
                                "Enable AImbient Music");

                /** How often ambient music plays. */
                public static final ConfigPath<String> MUSIC_FREQUENCY = ConfigPath.of(
                                "music_system.player_settings.music_frequency",
                                String.class,
                                "balanced",
                                "Music Frequency (sparse/balanced/frequent/continuous)");

                /** Track-length preference. */
                public static final ConfigPath<String> TRACK_LENGTH = ConfigPath.of(
                                "music_system.player_settings.track_length",
                                String.class,
                                "dynamic",
                                "Track Length (short/dynamic/long)");

                /**
                 * Chance that a missing local match may request generation, 0-100.
                 * {@code 0} means library reuse only.
                 */
                public static final ConfigPath<Integer> GENERATION_FREQUENCY = ConfigPath.of(
                                "music_system.player_settings.generation_frequency",
                                Integer.class,
                                100,
                                "Generation Frequency percent (0-100)");
        }

        // ========================================
        // DEBUG CONFIGURATION PATHS
        // ========================================

        /**
         * Debug and development configuration section.
         */
        public static final class Debug {

                // General debug settings
                public static final ConfigPath<Boolean> ENABLE_LOGGING = ConfigPath.of(
                                "music_system.debug.enable_logging",
                                Boolean.class,
                                false,
                                "Enable debug logging");

                // Component-specific logging
                public static final ConfigPath<Boolean> LOG_CONTEXT_GATHERING = ConfigPath.of(
                                "music_system.debug.log_components.context_gathering",
                                Boolean.class,
                                false,
                                "Log context gathering operations");

                public static final ConfigPath<Boolean> LOG_TRIGGER_DETECTION = ConfigPath.of(
                                "music_system.debug.log_components.trigger_detection",
                                Boolean.class,
                                false,
                                "Log trigger detection operations");

                public static final ConfigPath<Boolean> LOG_STATE_MACHINE = ConfigPath.of(
                                "music_system.debug.log_components.state_machine",
                                Boolean.class,
                                false,
                                "Log state machine operations");

                public static final ConfigPath<Boolean> LOG_PIPELINE_EXECUTION = ConfigPath.of(
                                "music_system.debug.log_components.pipeline_execution",
                                Boolean.class,
                                false,
                                "Log pipeline execution");

                public static final ConfigPath<Boolean> LOG_EVENT_FLOW = ConfigPath.of(
                                "music_system.debug.log_components.event_flow",
                                Boolean.class,
                                false,
                                "Log event flow");

                public static final ConfigPath<Boolean> LOG_AUDIO_SYSTEM = ConfigPath.of(
                                "music_system.debug.log_components.audio_system",
                                Boolean.class,
                                false,
                                "Log audio system operations");

                // Performance monitoring
                public static final ConfigPath<Boolean> PERFORMANCE_ENABLE_TIMING = ConfigPath.of(
                                "music_system.debug.performance.enable_timing",
                                Boolean.class,
                                false,
                                "Track execution times");

                public static final ConfigPath<Integer> PERFORMANCE_SLOW_OPERATION_THRESHOLD = ConfigPath.of(
                                "music_system.debug.performance.slow_operation_threshold",
                                Integer.class,
                                100,
                                "Slow operation threshold in milliseconds");

                public static final ConfigPath<Boolean> PERFORMANCE_MONITOR_MEMORY = ConfigPath.of(
                                "music_system.debug.performance.monitor_memory",
                                Boolean.class,
                                false,
                                "Monitor memory usage");

                // Testing features
                public static final ConfigPath<List<String>> TESTING_FORCE_TRIGGERS = ConfigPath.of(
                                "music_system.debug.testing.force_triggers",
                                asListType(String.class),
                                List.of(),
                                "Force specific triggers for testing");

                public static final ConfigPath<Boolean> TESTING_MOCK_GENERATION = ConfigPath.of(
                                "music_system.debug.testing.mock_generation",
                                Boolean.class,
                                false,
                                "Mock external music generation");
        }

        /**
         * Configuration paths for biome categorization.
         * 
         * These configurations map Minecraft biome tags to our BiomeCategory enum,
         * enabling data-driven biome categorization as specified in Algorithm.md.
         * 
         * @author KerkFleet
         * @since 1.0.0
         */
        public static class BiomeCategorization {

                /**
                 * Biome tags that map to FOREST category.
                 * Algorithm specification: "minecraft:is_forest", "forge:is_forest",
                 * "forge:is_coniferous", "forge:is_birch"
                 */
                public static final ConfigPath<List<String>> FOREST_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.forest_tags",
                                asListType(String.class),
                                List.of("minecraft:is_forest", "forge:is_forest", "forge:is_coniferous",
                                                "forge:is_birch"),
                                "Biome tags that categorize as FOREST");

                /**
                 * Biome tags that map to PLAINS category.
                 * Algorithm specification: "minecraft:is_plains", "forge:is_plains",
                 * "minecraft:is_meadow", "forge:is_meadow", "minecraft:is_sparse"
                 */
                public static final ConfigPath<List<String>> PLAINS_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.plains_tags",
                                asListType(String.class),
                                List.of("minecraft:is_plains", "forge:is_plains", "minecraft:is_meadow",
                                                "forge:is_meadow",
                                                "minecraft:is_sparse"),
                                "Biome tags that categorize as PLAINS (grasslands)");

                /**
                 * Biome tags that map to MOUNTAIN category.
                 * Algorithm specification: "minecraft:is_mountain", "forge:is_mountain",
                 * "minecraft:is_peak", "forge:is_peak", "minecraft:is_windswept",
                 * "forge:is_windswept"
                 */
                public static final ConfigPath<List<String>> MOUNTAIN_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.mountain_tags",
                                asListType(String.class),
                                List.of("minecraft:is_mountain", "forge:is_mountain", "minecraft:is_peak",
                                                "forge:is_peak",
                                                "minecraft:is_windswept", "forge:is_windswept"),
                                "Biome tags that categorize as MOUNTAIN (mountainous terrain)");

                /**
                 * Biome tags that map to DESERT category.
                 * Algorithm specification: "minecraft:is_desert", "forge:is_desert",
                 * "forge:is_dry", "forge:is_hot", "minecraft:is_badlands", "forge:is_badlands"
                 */
                public static final ConfigPath<List<String>> DESERT_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.desert_tags",
                                asListType(String.class),
                                List.of("minecraft:is_desert", "forge:is_desert", "forge:is_dry", "forge:is_hot",
                                                "minecraft:is_badlands", "forge:is_badlands"),
                                "Biome tags that categorize as DESERT (arid regions and badlands)");

                /**
                 * Biome tags that map to JUNGLE. These stay distinct from forest.
                 */
                public static final ConfigPath<List<String>> JUNGLE_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.jungle_tags",
                                asListType(String.class),
                                List.of("minecraft:is_jungle", "forge:is_jungle", "forge:is_dense", "forge:is_lush"),
                                "Biome tags that categorize as JUNGLE");

                /**
                 * Biome tags that map to SAVANNA. Checked before desert so a hot, dry
                 * savanna does not collapse into desert.
                 */
                public static final ConfigPath<List<String>> SAVANNA_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.savanna_tags",
                                asListType(String.class),
                                List.of("minecraft:is_savanna", "forge:is_savanna"),
                                "Biome tags that categorize as SAVANNA");

                /**
                 * Biome tags that map to WATER category.
                 * Common water-related biome tags for oceans, rivers, and water bodies.
                 */
                public static final ConfigPath<List<String>> WATER_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.water_tags",
                                asListType(String.class),
                                List.of("minecraft:is_ocean", "minecraft:is_deep_ocean", "minecraft:is_river",
                                                "forge:is_water",
                                                "forge:is_wet"),
                                "Biome tags that categorize as WATER (oceans, rivers, water bodies)");

                /**
                 * Biome tags that map to FROZEN category.
                 * Common frozen/cold biome tags for tundra, ice plains, and frozen areas.
                 */
                public static final ConfigPath<List<String>> FROZEN_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.frozen_tags",
                                asListType(String.class),
                                List.of("minecraft:is_taiga", "minecraft:is_snowy", "forge:is_cold", "forge:is_snowy",
                                                "minecraft:is_frozen", "forge:is_frozen"),
                                "Biome tags that categorize as FROZEN (tundra, ice plains, frozen areas)");

                /**
                 * Biome tags that map to SWAMP category.
                 * Common swamp and wetland biome tags.
                 */
                public static final ConfigPath<List<String>> SWAMP_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.swamp_tags",
                                asListType(String.class),
                                List.of("minecraft:is_swamp", "forge:is_swamp", "forge:is_wet", "forge:is_magical"),
                                "Biome tags that categorize as SWAMP (marshes, wetlands)");

                /**
                 * Biome tags that map to UNDERGROUND.
                 * Algorithm specification: CAVES_AND_UNDERGROUND → "forge:is_cave".
                 */
                public static final ConfigPath<List<String>> CAVE_TAGS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.cave_tags",
                                asListType(String.class),
                                List.of("forge:is_cave"),
                                "Biome tags that categorize as UNDERGROUND (caves)");

                /**
                 * Temperature threshold for fallback categorization when biome tags are
                 * unknown.
                 * Algorithm specification: "fallback to temperature comparison to determine
                 * major biome change"
                 */
                public static final ConfigPath<Double> TEMPERATURE_THRESHOLD = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.temperature_threshold",
                                Double.class,
                                0.3,
                                "Temperature difference threshold for fallback biome categorization");

                /**
                 * Enable temperature-based fallback when biome tags are not recognized.
                 */
                public static final ConfigPath<Boolean> ENABLE_TEMPERATURE_FALLBACK = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.enable_temperature_fallback",
                                Boolean.class,
                                true,
                                "Use temperature comparison as fallback for unknown biomes");

                /**
                 * Dimension-specific biome category overrides.
                 * Automatically categorize biomes based on dimension when tags are
                 * insufficient.
                 */
                public static final ConfigPath<String> NETHER_CATEGORY_OVERRIDE = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.nether_category_override",
                                String.class,
                                "nether",
                                "Category override for all Nether dimension biomes");

                public static final ConfigPath<String> END_CATEGORY_OVERRIDE = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.end_category_override",
                                String.class,
                                "end",
                                "Category override for all End dimension biomes");

                /**
                 * Log biome categorization decisions for debugging.
                 */
                public static final ConfigPath<Boolean> LOG_CATEGORIZATION_DECISIONS = ConfigPath.of(
                                "music_system.algorithm.biome_categorization.log_categorization_decisions",
                                Boolean.class,
                                false,
                                "Log biome categorization decisions for debugging");
        }

        /**
         * Connection mode, remote URLs, and cache caps. Secrets stay out of this file.
         */
        public static final class Connection {

                /** hosted, byok_stability, or local_only. */
                public static final ConfigPath<String> MODE = ConfigPath.of(
                                "connection.mode",
                                String.class,
                                "hosted",
                                "Connection mode (hosted/byok_stability/local_only)");

                /** Hosted API base URL. Production uses the hardcoded default. */
                public static final ConfigPath<String> SERVER_URL = ConfigPath.of(
                                "connection.server_url",
                                String.class,
                                "https://api.aimbientmusic.com",
                                "Hosted API base URL");

                /** Public Free Music Pack catalog URL. Production uses the hardcoded default. */
                public static final ConfigPath<String> FREE_PACK_CATALOG_URL = ConfigPath.of(
                                "connection.free_pack_catalog_url",
                                String.class,
                                "https://cdn.aimbientmusic.com/free-pack/catalog.json",
                                "Creator-Funded Catalog URL");

                /**
                 * One-time Free Music Pack download consent.
                 * {@code unset} waits for the first Hosted launch notice.
                 * {@code accepted} allows downloads. {@code declined} stays local-only.
                 */
                public static final ConfigPath<String> FREE_PACK_DOWNLOAD_CONSENT = ConfigPath.of(
                                "connection.free_pack_download_consent",
                                String.class,
                                "unset",
                                "Creator-Funded Catalog download consent (unset/accepted/declined)");

                /**
                 * Persistent Creator-Funded Catalog cache cap in megabytes.
                 * {@code 0} means unlimited.
                 */
                public static final ConfigPath<Integer> FREE_PACK_CACHE_MB = ConfigPath.of(
                                "connection.free_pack_cache_mb",
                                Integer.class,
                                0,
                                "Persistent Creator-Funded Catalog cache cap in megabytes; 0 is unlimited");

                /**
                 * One-time marker written after migrating the old 250 MB catalog
                 * cache default to unlimited.
                 */
                public static final ConfigPath<Boolean> FREE_PACK_CACHE_LIMIT_MIGRATED = ConfigPath.of(
                                "connection.free_pack_cache_limit_migrated",
                                Boolean.class,
                                Boolean.FALSE,
                                "True after the one-time catalog cache-limit migration");

                /** Session-only Library Pass cache cap in megabytes. */
                public static final ConfigPath<Integer> SESSION_CACHE_MB = ConfigPath.of(
                                "connection.session_cache_mb",
                                Integer.class,
                                200,
                                "Session Library Pass cache cap in megabytes");

                /** Optional BYOK LLM chat-completions URL. */
                public static final ConfigPath<String> LLM_BASE_URL = ConfigPath.of(
                                "connection.llm_base_url",
                                String.class,
                                "https://api.openai.com/v1/chat/completions",
                                "Optional BYOK LLM chat completions URL");

                /** Optional BYOK LLM model name. */
                public static final ConfigPath<String> LLM_MODEL = ConfigPath.of(
                                "connection.llm_model",
                                String.class,
                                "gpt-6-luna",
                                "Optional BYOK LLM model name");

                /**
                 * Optional BYOK Stable Audio model.
                 * {@code stable-audio-3} is the default. {@code stable-audio-2.5} keeps
                 * the synchronous text-to-audio call.
                 */
                public static final ConfigPath<String> STABILITY_MODEL = ConfigPath.of(
                                "connection.stability.model",
                                String.class,
                                "stable-audio-3",
                                "Optional BYOK Stable Audio model (stable-audio-3 or stable-audio-2.5)");

                /**
                 * Maximum BYOK generation requests sent per rolling hour.
                 * The request that reaches this limit is sent. Later requests in
                 * that hour wait until the window slides.
                 */
                public static final ConfigPath<Integer> HOURLY_GENERATION_CAP = ConfigPath.of(
                                "connection.stability.hourly_generation_cap",
                                Integer.class,
                                20,
                                "Maximum BYOK generation requests sent per rolling hour");
        }

        /**
         * Local track library configuration.
         */
        public static final class Library {

                /** Maximum size of cached remote/generated tracks in megabytes. */
                public static final ConfigPath<Integer> MAX_CACHE_MB = ConfigPath.of(
                                "library.max_cache_mb",
                                Integer.class,
                                500,
                                "Maximum cached remote/generated track storage in megabytes");
        }

        // ========================================
        // UTILITY METHODS
        // ========================================

        /**
         * Helper method to create a parameterized List class type.
         * This is needed because Java's type erasure makes it difficult to
         * create ConfigPath instances for generic types like List&lt;String&gt;.
         * 
         * @param elementType the type of elements in the list
         * @return Class object representing List&lt;elementType&gt;
         */
        @SuppressWarnings("unchecked")
        private static <T> Class<List<T>> asListType(Class<T> elementType) {
                return (Class<List<T>>) (Class<?>) List.class;
        }
}
