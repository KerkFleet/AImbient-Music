package com.kerkfleet.aimbientmusic.core.trigger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.gather.NearbyStructureScan;
import com.kerkfleet.aimbientmusic.domain.models.MusicFrequency;
import com.kerkfleet.aimbientmusic.domain.models.TrackRequest;

/**
 * Fingerprint {@code structure_id} must name the structure the player is in,
 * otherwise the nearest within 48 blocks, not the first chunk-scan hit.
 */
class NearestStructureFingerprintRegressionTest {

    private static final long SEED = 36L;

    @Test
    @DisplayName("Chunk-scan order still names the structure the player is inside")
    void insideStructureWinsOverChunkScanOrder() {
        StructureSighting scannedFirst = new StructureSighting(
                "minecraft:ancient_city", 1, 1, 40.0);
        StructureSighting inside = new StructureSighting(
                "minecraft:village_plains", 4, 9, 0.0);

        TrackRequest insideRequest = fingerprintRequest(scannedFirst, inside);
        assertEquals("minecraft:village_plains", insideRequest.context().structureId());
        assertTrue(insideRequest.insideStructure());
        assertEquals(
                "minecraft:village_plains",
                fingerprintStructureId(scannedFirst, inside));
        assertEquals(
                List.of("minecraft:village_plains", "minecraft:ancient_city"),
                NearbyStructureScan.nearestFirst(List.of(
                        sighting(scannedFirst),
                        sighting(inside))));
    }

    @Test
    @DisplayName("When the player is outside, fingerprint names the nearest structure within 48 blocks")
    void nearestWithinFortyEightWinsWhenOutside() {
        StructureSighting scannedFirst = new StructureSighting(
                "minecraft:ancient_city", 2, 2, 40.0);
        StructureSighting nearest = new StructureSighting(
                "minecraft:village_plains", 8, 3, 12.0);

        TrackRequest nearestRequest = fingerprintRequest(scannedFirst, nearest);
        assertEquals("minecraft:village_plains", nearestRequest.context().structureId());
        assertFalse(nearestRequest.insideStructure());
        assertEquals(
                "minecraft:village_plains",
                fingerprintStructureId(scannedFirst, nearest));
    }

    @Test
    @DisplayName("Equal distances break ties by structure id, then origin chunk")
    void equalDistanceTiesAreDeterministic() {
        StructureSighting laterId = new StructureSighting(
                "minecraft:village_plains", 1, 1, 20.0);
        StructureSighting earlierId = new StructureSighting(
                "minecraft:ancient_city", 9, 9, 20.0);
        StructureSighting laterOrigin = new StructureSighting(
                "minecraft:shipwreck", 8, 1, 16.0);
        StructureSighting earlierOrigin = new StructureSighting(
                "minecraft:shipwreck", 2, 4, 16.0);

        assertEquals(
                "minecraft:ancient_city",
                fingerprintStructureId(laterId, earlierId));
        assertEquals(
                "minecraft:ancient_city",
                fingerprintStructureId(earlierId, laterId));
        assertEquals(
                "minecraft:shipwreck",
                fingerprintStructureId(laterOrigin, earlierOrigin));
        assertEquals(
                List.of("minecraft:shipwreck"),
                NearbyStructureScan.nearestFirst(List.of(
                        sighting(laterOrigin),
                        sighting(earlierOrigin))));
    }

    @Test
    @DisplayName("Unavailable structure data leaves structure_id null")
    void unavailableStructureDataLeavesStructureIdNull() {
        DirectorHarness harness = fingerprintHarness();
        ContextSnapshot missing = Snapshots.builder()
                .structureDataAvailable(false)
                .structures(new StructureSighting("minecraft:village_plains", 4, 9, 0.0))
                .build();

        harness.hold(missing, 8_000L);
        harness.completeEntryDelay();

        assertNull(lastRequest(harness).context().structureId());
    }

    @Test
    @DisplayName("Structure trigger dedup still keys on locationKey")
    void structureDedupStillUsesLocationKey() {
        StabilizerHarness harness = new StabilizerHarness(SEED);
        StructureSighting village = new StructureSighting("minecraft:village", 3, 7, 0.0);
        ContextSnapshot inside = Snapshots.builder().structures(village).build();

        harness.observe(Snapshots.plains());
        StabilizerTick first = harness.observe(inside);
        StabilizerTick again = harness.observe(inside);

        assertEquals("minecraft:village@3,7", village.locationKey());
        assertEquals(1, count(first, StabilizedTrigger.STRUCTURE_DISCOVERY));
        assertEquals(0, count(again, StabilizedTrigger.STRUCTURE_DISCOVERY));
    }

    private static String fingerprintStructureId(StructureSighting... scanOrder) {
        return fingerprintRequest(scanOrder).context().structureId();
    }

    private static TrackRequest fingerprintRequest(StructureSighting... scanOrder) {
        DirectorHarness harness = fingerprintHarness();
        ContextSnapshot snapshot = Snapshots.builder().structures(scanOrder).build();
        harness.hold(snapshot, 8_000L);
        harness.completeEntryDelay();
        return lastRequest(harness);
    }

    private static DirectorHarness fingerprintHarness() {
        DirectorHarness harness = new DirectorHarness(
                SEED,
                DirectorSettings.defaults().withMusicFrequency(MusicFrequency.CONTINUOUS));
        harness.finishWarmupWithoutAmbient();
        harness.library.matchAvailable = true;
        return harness;
    }

    private static TrackRequest lastRequest(DirectorHarness harness) {
        return harness.library.requests.get(harness.library.requests.size() - 1);
    }

    private static NearbyStructureScan.Sighting sighting(StructureSighting sighting) {
        return new NearbyStructureScan.Sighting(
                sighting.structureId(),
                sighting.distance(),
                sighting.originChunkX(),
                sighting.originChunkZ());
    }

    private static int count(StabilizerTick tick, StabilizedTrigger trigger) {
        int total = 0;
        for (StabilizedTrigger candidate : tick.triggers()) {
            if (candidate == trigger) {
                total++;
            }
        }
        return total;
    }
}
