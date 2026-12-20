package com.kerkfleet.aimbientmusic.processing.context;

import java.util.Set;

import com.kerkfleet.aimbientmusic.domain.models.IGameContext;

/**
 * Interface for comparing game contexts to detect significant changes.
 * 
 * Context comparators analyze two game contexts and determine what
 * differences exist between them. This is crucial for the algorithm's
 * trigger detection system, which needs to identify when context changes
 * are significant enough to potentially trigger music playback.
 * 
 * The comparison system supports different levels of change detection:
 * - Major changes: Significant environmental shifts (biome, dimension, etc.)
 * - Minor changes: Small variations that might not trigger music
 * - Critical changes: Immediate action required (combat, boss, critical health)
 * 
 * @author KerkFleet
 * @since 1.0.0
 */
public interface IContextComparator {

    /**
     * Compares two game contexts and returns detailed comparison results.
     * 
     * This method performs a comprehensive comparison of all context
     * properties and identifies what has changed between the contexts.
     * 
     * @param oldContext the previous context (can be null for initial comparison)
     * @param newContext the current context
     * @return detailed comparison results
     * @throws IllegalArgumentException if newContext is null
     */
    ContextComparison compare(IGameContext oldContext, IGameContext newContext);

    /**
     * Checks if there are any significant changes between contexts.
     * 
     * This is a fast check that determines if the contexts differ
     * in ways that might trigger the music algorithm.
     * 
     * @param oldContext the previous context (can be null)
     * @param newContext the current context
     * @return true if significant changes detected, false otherwise
     */
    boolean hasSignificantChanges(IGameContext oldContext, IGameContext newContext);

    /**
     * Gets the set of properties that have changed between contexts.
     * 
     * This method identifies which specific context properties are
     * different between the old and new contexts.
     * 
     * @param oldContext the previous context (can be null)
     * @param newContext the current context
     * @return set of property names that have changed
     */
    Set<String> getChangedProperties(IGameContext oldContext, IGameContext newContext);

    /**
     * Calculates a similarity score between two contexts.
     * 
     * This method returns a value between 0.0 and 1.0 indicating
     * how similar the contexts are:
     * - 1.0: Identical contexts
     * - 0.5: Moderately similar
     * - 0.0: Completely different
     * 
     * This is useful for track selection algorithms that need to
     * find previously generated tracks with similar contexts.
     * 
     * @param context1 first context to compare
     * @param context2 second context to compare
     * @return similarity score between 0.0 and 1.0
     */
    double calculateSimilarity(IGameContext context1, IGameContext context2);

    /**
     * Determines the change magnitude between contexts.
     * 
     * This categorizes the overall level of change between contexts:
     * - NONE: No significant changes
     * - MINOR: Small changes that typically don't trigger music
     * - MODERATE: Medium changes that might trigger music
     * - MAJOR: Large changes that usually trigger music
     * - CRITICAL: Immediate changes that always trigger music
     * 
     * @param oldContext the previous context (can be null)
     * @param newContext the current context
     * @return change magnitude category
     */
    ChangeMagnitude getChangeMagnitude(IGameContext oldContext, IGameContext newContext);

    /**
     * Gets the configuration for this context comparator.
     * 
     * @return comparator configuration metadata
     */
    default ContextComparatorMetadata getMetadata() {
        return ContextComparatorMetadata.builder()
                .withName(getClass().getSimpleName())
                .withDescription("Context comparator: " + getClass().getSimpleName())
                .build();
    }

    /**
     * Enumeration of change magnitude levels.
     */
    enum ChangeMagnitude {
        /** No significant changes detected */
        NONE,

        /** Minor changes that typically don't trigger music */
        MINOR,

        /** Moderate changes that might trigger music based on probability */
        MODERATE,

        /** Major changes that usually trigger music */
        MAJOR,

        /** Critical changes that always trigger immediate music response */
        CRITICAL
    }
}