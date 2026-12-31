package com.kerkfleet.aimbientmusic.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.kerkfleet.aimbientmusic.foundation.eventbus.EventHandler;
import com.kerkfleet.aimbientmusic.foundation.eventbus.ForgeEventBusAdapter;
import com.kerkfleet.aimbientmusic.foundation.events.ConfigurationChangedEvent;
import com.kerkfleet.aimbientmusic.foundation.events.MusicEvent;

/**
 * Changing YAML config must not log the empty-handler debug line for
 * {@link ConfigurationChangedEvent}. Production wiring publishes that event
 * with no subscribers.
 */
class ConfigurationChangedEmptyHandlerLogTest {

    private static final String EMPTY_HANDLER_CONFIG_LOG =
            "No handlers registered for event type: ConfigurationChangedEvent";

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Changing config produces no empty ConfigurationChangedEvent handler log")
    void changingConfigProducesNoEmptyConfigurationChangedEventHandlerLog() throws IOException {
        try (ConfigFixture fixture = ConfigFixture.open(tempDir);
                LogCapture logs = LogCapture.attach(ForgeEventBusAdapter.class)) {
            ConfigPath<Double> volumePath = ConfigPath.of(
                    "music_system.audio.volume.master", Double.class, 1.0);
            fixture.configManager.updateConfig(volumePath, 0.5);

            String captured = logs.joined();
            assertEquals(0.5, fixture.configManager.getConfig(volumePath));
            assertFalse(captured.contains(EMPTY_HANDLER_CONFIG_LOG), captured);
        }
    }

    @Test
    @DisplayName("Reloading config produces no empty ConfigurationChangedEvent handler log")
    void reloadingConfigProducesNoEmptyConfigurationChangedEventHandlerLog() throws IOException {
        try (ConfigFixture fixture = ConfigFixture.open(tempDir);
                LogCapture logs = LogCapture.attach(ForgeEventBusAdapter.class)) {
            Files.writeString(tempDir.resolve("config.yml"), """
                    music_system:
                      audio:
                        volume:
                          master: 0.7
                    """);
            fixture.configManager.reload();

            String captured = logs.joined();
            assertEquals(0.7, fixture.configManager.getConfig(
                    ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0)));
            assertFalse(captured.contains(EMPTY_HANDLER_CONFIG_LOG), captured);
        }
    }

    @Test
    @DisplayName("Registered ConfigurationChangedEvent handlers still receive config changes")
    void registeredHandlersStillReceiveConfigurationChangedEvents()
            throws IOException, InterruptedException {
        try (ConfigFixture fixture = ConfigFixture.open(tempDir)) {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<ConfigurationChangedEvent> received = new AtomicReference<>();
            AtomicInteger calls = new AtomicInteger();
            RecordingConfigHandler handler = new RecordingConfigHandler(latch, received, calls);

            fixture.eventBus.subscribe(ConfigurationChangedEvent.class, handler);
            fixture.configManager.updateConfig(
                    ConfigPath.of("music_system.audio.volume.master", Double.class, 1.0), 0.4);

            assertTrue(latch.await(5, TimeUnit.SECONDS), "Handler should receive the config change");
            assertEquals(1, calls.get());
            assertEquals("music_system.audio.volume.master", received.get().getConfigurationPath());
            assertEquals(0.9, received.get().getOldValue());
            assertEquals(0.4, received.get().getNewValue());
            assertEquals(1, fixture.eventBus.getHandlerCount(ConfigurationChangedEvent.class));
        }
    }

    @Test
    @DisplayName("Unhandled events other than configuration change still log the empty-handler line")
    void otherUnhandledEventsStillLogEmptyHandlerLine() throws IOException {
        try (ConfigFixture fixture = ConfigFixture.open(tempDir);
                LogCapture logs = LogCapture.attach(ForgeEventBusAdapter.class)) {
            fixture.eventBus.publish(new UnhandledTestEvent());

            String captured = logs.joined();
            assertTrue(
                    captured.contains("No handlers registered for event type: UnhandledTestEvent"),
                    captured);
        }
    }

    private static final class ConfigFixture implements AutoCloseable {
        final ForgeEventBusAdapter eventBus;
        final YamlConfigurationManager configManager;

        private ConfigFixture(
                ForgeEventBusAdapter eventBus,
                YamlConfigurationManager configManager) {
            this.eventBus = eventBus;
            this.configManager = configManager;
        }

        static ConfigFixture open(Path tempDir) throws IOException {
            Path configFile = tempDir.resolve("config.yml");
            Path defaultsFile = tempDir.resolve("defaults.yml");
            Files.writeString(defaultsFile, """
                    music_system:
                      audio:
                        volume:
                          master: 1.0
                    """);
            Files.writeString(configFile, """
                    music_system:
                      audio:
                        volume:
                          master: 0.9
                    """);
            ForgeEventBusAdapter eventBus = new ForgeEventBusAdapter();
            YamlConfigurationManager configManager =
                    new YamlConfigurationManager(configFile, defaultsFile, eventBus);
            return new ConfigFixture(eventBus, configManager);
        }

        @Override
        public void close() {
            configManager.shutdown();
            eventBus.shutdown();
        }
    }

    private static final class RecordingConfigHandler
            implements EventHandler<ConfigurationChangedEvent> {
        private final CountDownLatch latch;
        private final AtomicReference<ConfigurationChangedEvent> received;
        private final AtomicInteger calls;

        private RecordingConfigHandler(
                CountDownLatch latch,
                AtomicReference<ConfigurationChangedEvent> received,
                AtomicInteger calls) {
            this.latch = latch;
            this.received = received;
            this.calls = calls;
        }

        @Override
        public void handle(ConfigurationChangedEvent event) {
            received.set(event);
            calls.incrementAndGet();
            latch.countDown();
        }

        @Override
        public Class<ConfigurationChangedEvent> getEventType() {
            return ConfigurationChangedEvent.class;
        }
    }

    private static final class UnhandledTestEvent extends MusicEvent {
    }
}
