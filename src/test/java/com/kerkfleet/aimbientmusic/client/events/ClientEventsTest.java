package com.kerkfleet.aimbientmusic.client.events;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for client event handlers.
 * 
 * Note: These tests use mocking since we can't easily test
 * client-side Minecraft code in a unit test environment.
 */
class ClientEventsTest {

    @BeforeEach
    void setUp() {
        // Reset any static state before each test
        ClientEvents.enableVanillaMusic();
    }

    @Test
    @DisplayName("Enable vanilla music should work without exceptions")
    void testEnableVanillaMusicSafety() {
        assertDoesNotThrow(() -> {
            ClientEvents.enableVanillaMusic();
        });
    }

    @Test
    @DisplayName("Multiple calls to enable vanilla music should be safe")
    void testMultipleEnableVanillaMusicCalls() {
        assertDoesNotThrow(() -> {
            ClientEvents.enableVanillaMusic();
            ClientEvents.enableVanillaMusic();
            ClientEvents.enableVanillaMusic();
        });
    }
}
