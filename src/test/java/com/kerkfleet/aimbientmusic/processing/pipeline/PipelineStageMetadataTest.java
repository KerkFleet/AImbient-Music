package com.kerkfleet.aimbientmusic.processing.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for PipelineStageMetadata class.
 * 
 * This test ensures that PipelineStageMetadata properly captures
 * and provides access to stage metadata information.
 * 
 * @author KerkFleet
 */
class PipelineStageMetadataTest {

    @Test
    @DisplayName("Should create metadata with builder pattern")
    void shouldCreateMetadataWithBuilderPattern() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("TestStage")
                .withDescription("Test stage description")
                .withRequiredConfig("config.path.1")
                .withOptionalConfig("config.path.2")
                .withPublishedEvent("TestEvent")
                .withConsumedEvent("InputEvent")
                .withAlgorithmMapping("Algorithm Line 5", "Test implementation")
                .withAsyncSupport(true)
                .withPriority(50)
                .build();

        assertEquals("TestStage", metadata.getName());
        assertEquals("Test stage description", metadata.getDescription());
        assertTrue(metadata.getRequiredConfigPaths().contains("config.path.1"));
        assertTrue(metadata.getOptionalConfigPaths().contains("config.path.2"));
        assertTrue(metadata.getPublishedEventTypes().contains("TestEvent"));
        assertTrue(metadata.getConsumedEventTypes().contains("InputEvent"));
        assertTrue(metadata.getAlgorithmMapping().containsKey("Algorithm Line 5"));
        assertTrue(metadata.isAsync());
        assertEquals(50, metadata.getPriority());
    }

    @Test
    @DisplayName("Should require name in builder")
    void shouldRequireNameInBuilder() {
        PipelineStageMetadata.Builder builder = PipelineStageMetadata.builder()
                .withDescription("Description without name");

        assertThrows(IllegalStateException.class, builder::build);
    }

    @Test
    @DisplayName("Should have default values")
    void shouldHaveDefaultValues() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("MinimalStage")
                .build();

        assertEquals("MinimalStage", metadata.getName());
        assertEquals("", metadata.getDescription());
        assertTrue(metadata.getRequiredConfigPaths().isEmpty());
        assertTrue(metadata.getOptionalConfigPaths().isEmpty());
        assertTrue(metadata.getPublishedEventTypes().isEmpty());
        assertTrue(metadata.getConsumedEventTypes().isEmpty());
        assertTrue(metadata.getAlgorithmMapping().isEmpty());
        assertFalse(metadata.isAsync());
        assertEquals(100, metadata.getPriority());
    }

    @Test
    @DisplayName("Should add multiple configuration paths")
    void shouldAddMultipleConfigurationPaths() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("ConfigStage")
                .withRequiredConfigs("config.path.1", "config.path.2", "config.path.3")
                .withOptionalConfigs("optional.1", "optional.2")
                .build();

        Set<String> requiredPaths = metadata.getRequiredConfigPaths();
        assertEquals(3, requiredPaths.size());
        assertTrue(requiredPaths.contains("config.path.1"));
        assertTrue(requiredPaths.contains("config.path.2"));
        assertTrue(requiredPaths.contains("config.path.3"));

        Set<String> optionalPaths = metadata.getOptionalConfigPaths();
        assertEquals(2, optionalPaths.size());
        assertTrue(optionalPaths.contains("optional.1"));
        assertTrue(optionalPaths.contains("optional.2"));
    }

    @Test
    @DisplayName("Should add multiple event types")
    void shouldAddMultipleEventTypes() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("EventStage")
                .withPublishedEvents("Event1", "Event2", "Event3")
                .withConsumedEvents("InputEvent1", "InputEvent2")
                .build();

        Set<String> publishedEvents = metadata.getPublishedEventTypes();
        assertEquals(3, publishedEvents.size());
        assertTrue(publishedEvents.contains("Event1"));
        assertTrue(publishedEvents.contains("Event2"));
        assertTrue(publishedEvents.contains("Event3"));

        Set<String> consumedEvents = metadata.getConsumedEventTypes();
        assertEquals(2, consumedEvents.size());
        assertTrue(consumedEvents.contains("InputEvent1"));
        assertTrue(consumedEvents.contains("InputEvent2"));
    }

    @Test
    @DisplayName("Should combine required and optional config paths")
    void shouldCombineRequiredAndOptionalConfigPaths() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("CombinedConfigStage")
                .withRequiredConfig("required.1")
                .withRequiredConfig("required.2")
                .withOptionalConfig("optional.1")
                .withOptionalConfig("optional.2")
                .build();

        Set<String> allPaths = metadata.getAllConfigPaths();
        assertEquals(4, allPaths.size());
        assertTrue(allPaths.contains("required.1"));
        assertTrue(allPaths.contains("required.2"));
        assertTrue(allPaths.contains("optional.1"));
        assertTrue(allPaths.contains("optional.2"));
    }

    @Test
    @DisplayName("Should store algorithm mapping information")
    void shouldStoreAlgorithmMappingInformation() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("AlgorithmStage")
                .withAlgorithmMapping("Algorithm Line 1", "Gather context implementation")
                .withAlgorithmMapping("Algorithm Line 5", "Check cooldown implementation")
                .withAlgorithmMapping("Algorithm Line 10", "Probability roll implementation")
                .build();

        Map<String, String> mapping = metadata.getAlgorithmMapping();
        assertEquals(3, mapping.size());
        assertEquals("Gather context implementation", mapping.get("Algorithm Line 1"));
        assertEquals("Check cooldown implementation", mapping.get("Algorithm Line 5"));
        assertEquals("Probability roll implementation", mapping.get("Algorithm Line 10"));
    }

    @Test
    @DisplayName("Should return immutable collections")
    void shouldReturnImmutableCollections() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("ImmutableStage")
                .withRequiredConfig("config.path")
                .withPublishedEvent("TestEvent")
                .build();

        // Required config paths should be immutable
        Set<String> requiredPaths = metadata.getRequiredConfigPaths();
        assertThrows(UnsupportedOperationException.class, () -> {
            requiredPaths.add("new.config.path");
        });

        // Published event types should be immutable
        Set<String> publishedEvents = metadata.getPublishedEventTypes();
        assertThrows(UnsupportedOperationException.class, () -> {
            publishedEvents.add("NewEvent");
        });

        // Algorithm mapping should be immutable
        Map<String, String> algorithmMapping = metadata.getAlgorithmMapping();
        assertThrows(UnsupportedOperationException.class, () -> {
            algorithmMapping.put("New Algorithm", "New Implementation");
        });
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        PipelineStageMetadata metadata1 = PipelineStageMetadata.builder()
                .withName("TestStage")
                .withDescription("Test description")
                .withPriority(50)
                .build();

        PipelineStageMetadata metadata2 = PipelineStageMetadata.builder()
                .withName("TestStage")
                .withDescription("Test description")
                .withPriority(50)
                .build();

        PipelineStageMetadata metadata3 = PipelineStageMetadata.builder()
                .withName("DifferentStage")
                .withDescription("Test description")
                .withPriority(50)
                .build();

        assertEquals(metadata1, metadata2);
        assertEquals(metadata1.hashCode(), metadata2.hashCode());

        assertNotEquals(metadata1, metadata3);
        assertNotEquals(metadata1.hashCode(), metadata3.hashCode());

        assertNotEquals(metadata1, null);
        assertNotEquals(metadata1, "not metadata");
    }

    @Test
    @DisplayName("Should have proper toString implementation")
    void shouldHaveProperToStringImplementation() {
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("ToStringStage")
                .withDescription("Test description")
                .withRequiredConfig("config.path")
                .withAsyncSupport(true)
                .withPriority(25)
                .build();

        String toString = metadata.toString();

        assertNotNull(toString);
        assertTrue(toString.contains("PipelineStageMetadata"));
        assertTrue(toString.contains("ToStringStage"));
        assertTrue(toString.contains("Test description"));
        assertTrue(toString.contains("config.path"));
        assertTrue(toString.contains("true")); // async support
        assertTrue(toString.contains("25")); // priority
    }

    @Test
    @DisplayName("Should handle builder method chaining")
    void shouldHandleBuilderMethodChaining() {
        // This test verifies that all builder methods return the builder instance
        // for proper method chaining
        PipelineStageMetadata metadata = PipelineStageMetadata.builder()
                .withName("ChainedStage")
                .withDescription("Chained description")
                .withRequiredConfig("config1")
                .withRequiredConfig("config2")
                .withOptionalConfig("optional1")
                .withPublishedEvent("Event1")
                .withConsumedEvent("InputEvent1")
                .withAlgorithmMapping("Line 1", "Implementation 1")
                .withAsyncSupport(true)
                .withPriority(75)
                .build();

        assertEquals("ChainedStage", metadata.getName());
        assertEquals("Chained description", metadata.getDescription());
        assertEquals(2, metadata.getRequiredConfigPaths().size());
        assertEquals(1, metadata.getOptionalConfigPaths().size());
        assertEquals(1, metadata.getPublishedEventTypes().size());
        assertEquals(1, metadata.getConsumedEventTypes().size());
        assertEquals(1, metadata.getAlgorithmMapping().size());
        assertTrue(metadata.isAsync());
        assertEquals(75, metadata.getPriority());
    }
}