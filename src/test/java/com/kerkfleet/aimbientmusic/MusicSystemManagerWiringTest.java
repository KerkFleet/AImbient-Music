package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.foundation.infrastructure.AudioEngine;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.HttpServerConnector;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.LocalFixtureServerConnector;
import com.kerkfleet.aimbientmusic.foundation.infrastructure.ServerConnector;
import com.kerkfleet.aimbientmusic.state.MusicState;

/**
 * Wiring rules that do not need a Minecraft client.
 *
 * @author KerkFleet
 */
class MusicSystemManagerWiringTest {

    @Test
    @DisplayName("Only monitoring and cooldown waiting accept a tick")
    void acceptsTickOnlyWhileIdle() {
        assertTrue(MusicSystemManager.acceptsTick(MusicState.IDLE_MONITORING));
        assertTrue(MusicSystemManager.acceptsTick(MusicState.IDLE_COOLDOWN_WAITING));
        assertFalse(MusicSystemManager.acceptsTick(MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE));
        assertFalse(MusicSystemManager.acceptsTick(MusicState.ACTIVE_PLAYING_TRANSITIONING));
        assertFalse(MusicSystemManager.acceptsTick(MusicState.ACTIVE_EVALUATING_CHECKING_COOLDOWN));
        assertFalse(MusicSystemManager.acceptsTick(MusicState.ACTIVE_PROCESSING_GENERATING_TRACK));
        assertFalse(MusicSystemManager.acceptsTick(null));
    }

    @Test
    @DisplayName("Playback end leaves playing for the idle state that matches the cooldown clock")
    void playbackEndLeavesPlaying() {
        assertNull(MusicSystemManager.stateAfterPlayback(
                MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE, true, true));
        assertEquals(MusicState.IDLE_MONITORING, MusicSystemManager.stateAfterPlayback(
                MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE, false, true));
        assertEquals(MusicState.IDLE_COOLDOWN_WAITING, MusicSystemManager.stateAfterPlayback(
                MusicState.ACTIVE_PLAYING_TRANSITIONING, false, false));
        assertNull(MusicSystemManager.stateAfterPlayback(
                MusicState.IDLE_COOLDOWN_WAITING, false, true));
        assertNull(MusicSystemManager.stateAfterPlayback(null, false, true));
    }

    @Test
    @DisplayName("A passed cooldown deadline returns cooldown waiting to monitoring")
    void cooldownDeadlineReturnsToMonitoring() {
        assertEquals(MusicState.IDLE_MONITORING, MusicSystemManager.stateAfterCooldownDeadline(
                MusicState.IDLE_COOLDOWN_WAITING, true));
        assertNull(MusicSystemManager.stateAfterCooldownDeadline(
                MusicState.IDLE_COOLDOWN_WAITING, false));
        assertNull(MusicSystemManager.stateAfterCooldownDeadline(
                MusicState.IDLE_MONITORING, true));
        assertNull(MusicSystemManager.stateAfterCooldownDeadline(
                MusicState.ACTIVE_PLAYING_AUDIO_ACTIVE, true));
    }

    @Test
    @DisplayName("Defaults are read from the classpath resource, not the source tree")
    void defaultsComeFromClasspath() throws Exception {
        Path defaults = MusicSystemManager.classpathDefaultsFile();
        assertNotNull(defaults);
        String path = defaults.toString().replace('\\', '/');
        assertFalse(path.contains("src/main/resources"), path);
        assertTrue(Files.isRegularFile(defaults), path);
        String yaml = Files.readString(defaults);
        assertTrue(yaml.contains("music_system"), "classpath defaults should contain music_system");
        assertTrue(yaml.contains("disable_vanilla_music"));
        assertTrue(yaml.contains("failure_cooldown_seconds: 60"));
        int dimensionChange = yaml.indexOf("dimension_change:");
        assertTrue(dimensionChange >= 0);
        String dimensionTrigger = yaml.substring(dimensionChange, yaml.indexOf("critical_health:", dimensionChange));
        assertTrue(dimensionTrigger.contains("debounce_enabled: true"), dimensionTrigger);
        int debouncing = yaml.indexOf("debouncing:");
        int dimensionWindow = yaml.indexOf("dimension:", debouncing);
        String dimensionDebounce = yaml.substring(dimensionWindow, yaml.indexOf("time_of_day:", dimensionWindow));
        assertTrue(dimensionDebounce.contains("window_seconds: 30.0"), dimensionDebounce);
    }

    @Test
    @DisplayName("Session end stops the clip and cancels in-flight generation")
    void sessionEndStopsClipAndCancelsGeneration() {
        AudioEngine engine = mock(AudioEngine.class);
        ServerConnector connector = mock(ServerConnector.class);
        doNothing().when(engine).suppressPlayback();
        when(engine.stop()).thenReturn(CompletableFuture.completedFuture(null));
        when(connector.cancelGeneration("session-end"))
                .thenReturn(CompletableFuture.completedFuture(Boolean.TRUE));

        MusicSystemManager.stopClipAndCancelGeneration(engine, connector);

        verify(engine).suppressPlayback();
        verify(engine).stop();
        verify(connector).cancelGeneration("session-end");
    }

    @Test
    @DisplayName("A URL and API key select the remote connector")
    void remoteConnectorRequiresUrlAndKey() {
        assertFalse(MusicSystemManager.isRemoteGenerationConfigured(null, null));
        assertFalse(MusicSystemManager.isRemoteGenerationConfigured("http://127.0.0.1:9", " "));
        assertFalse(MusicSystemManager.isRemoteGenerationConfigured("  ", "test-key"));
        assertTrue(MusicSystemManager.isRemoteGenerationConfigured("http://127.0.0.1:9", "test-key"));

        ServerConnector local = MusicSystemManager.connectorFor("http://127.0.0.1:9", "", 1);
        assertTrue(local instanceof LocalFixtureServerConnector);
        local.close();

        ServerConnector remote = MusicSystemManager.connectorFor("http://127.0.0.1:9/generate", "test-key", 1);
        assertTrue(remote instanceof HttpServerConnector);
        remote.close();
    }
}