package com.kerkfleet.aimbientmusic.client.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.core.trigger.ContextSnapshot;
import com.kerkfleet.aimbientmusic.core.trigger.StructureSighting;

/**
 * Snapshot construction from fake client-safe observations.
 */
class ClientContextAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-20T08:00:00Z");

    @Test
    @DisplayName("Snapshot includes pause, Elytra, boss-bar, hostile proximity, and structure origin")
    void snapshotIncludesRequiredClientSafeSignals() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(observation(
                true,
                true,
                true,
                2,
                7.5,
                List.of(new StructureSighting("minecraft:village_plains", 4, 9)),
                true,
                true));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertTrue(snapshot.paused());
        assertTrue(snapshot.elytraFlying());
        assertTrue(snapshot.bossBarVisible());
        assertEquals(2, snapshot.nearbyHostileCount());
        assertEquals(7.5, snapshot.nearestHostileDistance());
        assertEquals(1, snapshot.structures().size());
        assertEquals("minecraft:village_plains", snapshot.structures().get(0).structureId());
        assertEquals(4, snapshot.structures().get(0).originChunkX());
        assertEquals(9, snapshot.structures().get(0).originChunkZ());
        assertEquals("minecraft:village_plains@4,9", snapshot.structures().get(0).locationKey());
    }

    @Test
    @DisplayName("Adapter does not tick when the player or level is missing")
    void noPlayerOrLevelDoesNotTick() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(RawClientObservation.unavailable());
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        Optional<ContextSnapshot> snapshot = adapter.capture();

        assertTrue(snapshot.isEmpty());
    }

    @Test
    @DisplayName("Missing structure data reports empty sightings")
    void missingStructureDataReportsEmptySightings() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(observation(
                false,
                false,
                false,
                0,
                Double.POSITIVE_INFINITY,
                List.of(new StructureSighting("minecraft:village_plains", 1, 1)),
                false,
                false));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertFalse(snapshot.structureDataAvailable());
        assertTrue(snapshot.structures().isEmpty());
    }

    @Test
    @DisplayName("Damage ages become absolute timestamps on the injected clock")
    void damageTimestampsUseInjectedClock() {
        FakeClientContextSource source = new FakeClientContextSource();
        source.setObservation(new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                1000L,
                false,
                false,
                0.8f,
                "exploring",
                false,
                false,
                18.0f,
                1_000L,
                500L,
                1,
                8.0,
                false,
                false,
                List.of(),
                true,
                false,
                true));
        ClientContextAdapter adapter = new ClientContextAdapter(
                source, Clock.fixed(NOW, ZoneOffset.UTC));

        ContextSnapshot snapshot = adapter.capture().orElseThrow();

        assertEquals(NOW.toEpochMilli() - 1_000L, snapshot.lastDamageTakenMillis());
        assertEquals(NOW.toEpochMilli() - 500L, snapshot.lastDamageDealtMillis());
        assertEquals("day", snapshot.timeOfDay());
        assertEquals("clear", snapshot.weather());
    }

    @Test
    @DisplayName("Adapter source does not perform disk, HTTP, or decoding")
    void adapterDoesNotTouchDiskHttpOrDecoding() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/trigger/ClientContextAdapter.java"));

        assertFalse(source.contains("java.nio.file"));
        assertFalse(source.contains("java.io.File"));
        assertFalse(source.contains("HttpURLConnection"));
        assertFalse(source.contains("HttpClient"));
        assertFalse(source.contains("AudioSystem"));
        assertTrue(source.contains("@OnlyIn(Dist.CLIENT)"));
    }

    private static RawClientObservation observation(
            boolean paused,
            boolean elytraFlying,
            boolean bossBarVisible,
            int hostileCount,
            double nearestHostile,
            List<StructureSighting> structures,
            boolean structureDataAvailable,
            boolean nearbyBoss) {
        return new RawClientObservation(
                true,
                "minecraft:overworld",
                "minecraft:plains",
                Set.of("minecraft:is_overworld"),
                64,
                15,
                true,
                false,
                6000L,
                false,
                false,
                0.8f,
                "exploring",
                elytraFlying,
                false,
                20.0f,
                -1L,
                -1L,
                hostileCount,
                nearestHostile,
                bossBarVisible,
                nearbyBoss,
                structures,
                structureDataAvailable,
                paused,
                !paused);
    }
}
