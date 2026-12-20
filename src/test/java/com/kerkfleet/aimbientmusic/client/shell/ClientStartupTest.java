package com.kerkfleet.aimbientmusic.client.shell;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.AImbientMusic;

class ClientStartupTest {

    @Test
    @DisplayName("Dedicated server does not start the client pipeline")
    void dedicatedServerDoesNotStartPipeline() {
        assertFalse(ClientStartup.shouldStartClientPipeline(false));
        assertTrue(ClientStartup.shouldStartClientPipeline(true));
        assertNull(AImbientMusic.getSystemManager());
    }
}
