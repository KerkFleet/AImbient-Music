package com.kerkfleet.aimbientmusic.architecture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Guards the architecture Gradle tasks against missing test-class includes.
 */
class ArchitectureGradleTasksTest {

    @Test
    @DisplayName("Broken layer and event architecture tasks are gone")
    void missingLayerTasksAreRemoved() throws Exception {
        String gradle = Files.readString(Path.of("architecture-validation.gradle"));
        assertFalse(gradle.contains("checkProcessingLayer"));
        assertFalse(gradle.contains("checkStateLayer"));
        assertFalse(gradle.contains("checkStrategyLayer"));
        assertFalse(gradle.contains("checkConfigurationLayer"));
        assertFalse(gradle.contains("validateEventFlow"));
        assertFalse(gradle.contains("checkEventHandlers"));
        assertFalse(gradle.contains("ProcessingLayerTest"));
        assertFalse(gradle.contains("StateLayerTest"));
        assertFalse(gradle.contains("StrategyLayerTest"));
        assertFalse(gradle.contains("ConfigurationLayerTest"));
        assertFalse(gradle.contains("EventFlowTest"));
        assertFalse(gradle.contains("EventHandlerTest"));
    }

    @Test
    @DisplayName("Remaining architecture tasks include real test classes")
    void remainingTasksIncludeRealTests() throws Exception {
        String gradle = Files.readString(Path.of("architecture-validation.gradle"));
        assertTrue(gradle.contains("task checkArchitecture"));
        assertTrue(gradle.contains("task checkFoundationLayer"));
        assertTrue(gradle.contains("include '**/FoundationLayerTest.class'"));
        assertTrue(gradle.contains("task checkClientIsolation"));
        assertTrue(gradle.contains("include '**/ClientIsolationTest.class'"));
        assertTrue(gradle.contains("check.dependsOn checkArchitecture"));
        assertTrue(Files.isRegularFile(Path.of(
                "src/architecture-test/java/com/kerkfleet/aimbientmusic/architecture/FoundationLayerTest.java")));
        assertTrue(Files.isRegularFile(Path.of(
                "src/architecture-test/java/com/kerkfleet/aimbientmusic/architecture/ClientIsolationTest.java")));
        assertTrue(gradle.contains("failOnNoMatchingTests = true"));
        assertFalse(gradle.contains("include '**/ProcessingLayerTest.class'"));
    }

    @Test
    @DisplayName("Core packages still ban Minecraft and Forge imports")
    void foundationLayerKeepsMinecraftBan() throws Exception {
        String source = Files.readString(Path.of(
                "src/architecture-test/java/com/kerkfleet/aimbientmusic/architecture/FoundationLayerTest.java"));
        assertTrue(source.contains("minecraft_dependencies_only_in_foundation_and_client"));
        assertTrue(source.contains("net.minecraft.."));
        assertTrue(source.contains("net.minecraftforge.."));
        assertTrue(source.contains("..processing.."));
        assertTrue(source.contains("..state.."));
        assertTrue(source.contains("..strategy.."));
        assertTrue(source.contains("..configuration.."));
        assertTrue(source.contains("..core.."));
        assertTrue(source.contains("com.mojang.."));
        assertTrue(source.contains("org.lwjgl.."));
        assertTrue(source.contains("..remote.."));
        assertTrue(source.contains("remote_should_stay_free_of_minecraft_forge_mojang_and_lwjgl"));
    }
}
