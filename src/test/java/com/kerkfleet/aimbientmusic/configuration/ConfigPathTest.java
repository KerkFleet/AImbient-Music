package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for ConfigPath.
 * 
 * Tests the type-safe configuration path functionality including
 * path creation, default values, and sub-path operations.
 * 
 * @author KerkFleet
 */
class ConfigPathTest {

    @Test
    @DisplayName("Should create config path with default value")
    void shouldCreateConfigPathWithDefaultValue() {
        // Arrange & Act
        ConfigPath<String> path = ConfigPath.of("test.path", String.class, "default");

        // Assert
        assertEquals("test.path", path.getPath());
        assertEquals(String.class, path.getType());
        assertEquals("default", path.getDefaultValue());
        assertTrue(path.hasDefaultValue());
        assertFalse(path.hasDescription());
    }

    @Test
    @DisplayName("Should create config path with default value and description")
    void shouldCreateConfigPathWithDefaultValueAndDescription() {
        // Arrange & Act
        ConfigPath<Integer> path = ConfigPath.of("test.number", Integer.class, 42, "Test description");

        // Assert
        assertEquals("test.number", path.getPath());
        assertEquals(Integer.class, path.getType());
        assertEquals(42, path.getDefaultValue());
        assertEquals("Test description", path.getDescription());
        assertTrue(path.hasDefaultValue());
        assertTrue(path.hasDescription());
    }

    @Test
    @DisplayName("Should create config path without default value")
    void shouldCreateConfigPathWithoutDefaultValue() {
        // Arrange & Act
        ConfigPath<Boolean> path = ConfigPath.of("test.flag", Boolean.class);

        // Assert
        assertEquals("test.flag", path.getPath());
        assertEquals(Boolean.class, path.getType());
        assertNull(path.getDefaultValue());
        assertFalse(path.hasDefaultValue());
        assertFalse(path.hasDescription());
    }

    @Test
    @DisplayName("Should create sub-path with default value")
    void shouldCreateSubPathWithDefaultValue() {
        // Arrange
        ConfigPath<String> parentPath = ConfigPath.of("parent", String.class);

        // Act
        ConfigPath<Integer> subPath = parentPath.subPath("child", Integer.class, 100);

        // Assert
        assertEquals("parent.child", subPath.getPath());
        assertEquals(Integer.class, subPath.getType());
        assertEquals(100, subPath.getDefaultValue());
        assertTrue(subPath.hasDefaultValue());
    }

    @Test
    @DisplayName("Should create sub-path without default value")
    void shouldCreateSubPathWithoutDefaultValue() {
        // Arrange
        ConfigPath<String> parentPath = ConfigPath.of("parent", String.class);

        // Act
        ConfigPath<Double> subPath = parentPath.subPath("child", Double.class);

        // Assert
        assertEquals("parent.child", subPath.getPath());
        assertEquals(Double.class, subPath.getType());
        assertNull(subPath.getDefaultValue());
        assertFalse(subPath.hasDefaultValue());
    }

    @Test
    @DisplayName("Should handle null path parameter")
    void shouldHandleNullPathParameter() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> {
            ConfigPath.of(null, String.class, "default");
        });
    }

    @Test
    @DisplayName("Should handle null type parameter")
    void shouldHandleNullTypeParameter() {
        // Act & Assert
        assertThrows(NullPointerException.class, () -> {
            ConfigPath.of("test.path", null, "default");
        });
    }

    @Test
    @DisplayName("Should handle null default value gracefully")
    void shouldHandleNullDefaultValueGracefully() {
        // Arrange & Act
        ConfigPath<String> path = ConfigPath.of("test.path", String.class, null);

        // Assert
        assertEquals("test.path", path.getPath());
        assertEquals(String.class, path.getType());
        assertNull(path.getDefaultValue());
        assertFalse(path.hasDefaultValue());
    }

    @Test
    @DisplayName("Should handle empty description")
    void shouldHandleEmptyDescription() {
        // Arrange & Act
        ConfigPath<String> path1 = ConfigPath.of("test.path", String.class, "default", "");
        ConfigPath<String> path2 = ConfigPath.of("test.path2", String.class, "default", "   ");

        // Assert
        assertFalse(path1.hasDescription());
        assertFalse(path2.hasDescription());
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        // Arrange
        ConfigPath<String> path1 = ConfigPath.of("test.path", String.class, "default");
        ConfigPath<String> path2 = ConfigPath.of("test.path", String.class, "different");
        ConfigPath<String> path3 = ConfigPath.of("different.path", String.class, "default");
        ConfigPath<Integer> path4 = ConfigPath.of("test.path", Integer.class, 42);

        // Assert - same path and type should be equal regardless of default value
        assertEquals(path1, path2);
        assertEquals(path1.hashCode(), path2.hashCode());

        // Assert - different path should not be equal
        assertNotEquals(path1, path3);

        // Assert - different type should not be equal
        assertNotEquals(path1, path4);

        // Assert - null comparison
        assertNotEquals(path1, null);

        // Assert - different class comparison
        assertNotEquals(path1, "not a config path");
    }

    @Test
    @DisplayName("Should provide meaningful toString representation")
    void shouldProvideMeaningfulToStringRepresentation() {
        // Arrange
        ConfigPath<String> pathWithDefault = ConfigPath.of("test.path", String.class, "default");
        ConfigPath<String> pathWithoutDefault = ConfigPath.of("test.path", String.class);

        // Act
        String toStringWithDefault = pathWithDefault.toString();
        String toStringWithoutDefault = pathWithoutDefault.toString();

        // Assert
        assertTrue(toStringWithDefault.contains("test.path"));
        assertTrue(toStringWithDefault.contains("String"));
        assertTrue(toStringWithDefault.contains("hasDefault=true"));

        assertTrue(toStringWithoutDefault.contains("test.path"));
        assertTrue(toStringWithoutDefault.contains("String"));
        assertTrue(toStringWithoutDefault.contains("hasDefault=false"));
    }

    @Test
    @DisplayName("Should create nested sub-paths correctly")
    void shouldCreateNestedSubPathsCorrectly() {
        // Arrange
        ConfigPath<String> rootPath = ConfigPath.of("root", String.class);

        // Act
        ConfigPath<Integer> childPath = rootPath.subPath("child", Integer.class, 1);
        ConfigPath<Boolean> grandchildPath = childPath.subPath("grandchild", Boolean.class, true);

        // Assert
        assertEquals("root.child", childPath.getPath());
        assertEquals("root.child.grandchild", grandchildPath.getPath());
        assertEquals(Boolean.class, grandchildPath.getType());
        assertTrue(grandchildPath.getDefaultValue());
    }
}
