package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClientNearbyMobScanTest {

    @Test
    @DisplayName("Two zombie-classified samples report count and nearest distance")
    void twoZombieSamplesReportCountAndNearest() {
        HostileProximity.Result proximity = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 8.0),
                new HostileProximity.Sample(true, 6.0),
                new HostileProximity.Sample(false, 2.0)));

        assertEquals(2, proximity.count());
        assertEquals(6.0, proximity.nearestDistance());
        assertEquals(2, proximity.visibleCountWithin12());
        assertEquals(6.0, ClientNearbyMobScan.reportedNearest(proximity));
        assertFalse(ClientNearbyMobScan.needsRenderingFallback(proximity));
    }

    @Test
    @DisplayName("An empty AABB scan asks for the client rendering-list fallback")
    void emptyAabbScanNeedsRenderingFallback() {
        HostileProximity.Result empty = HostileProximity.measure(List.of());

        assertEquals(0, empty.count());
        assertEquals(-1.0, ClientNearbyMobScan.reportedNearest(empty));
        assertTrue(ClientNearbyMobScan.needsRenderingFallback(empty));
    }

    @Test
    @DisplayName("Missing boss radius uses the default search radius")
    void missingBossRadiusUsesDefault() {
        assertEquals(32.0, ClientNearbyMobScan.bossRadius(null));
        assertEquals(32.0, ClientNearbyMobScan.searchRadius(ClientNearbyMobScan.bossRadius(null)));
    }
}
