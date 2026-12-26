package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HostileProximityTest {

    @Test
    @DisplayName("No hostiles reports infinite nearest distance")
    void noHostiles() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(false, 2.0)));

        assertEquals(0, result.count());
        assertTrue(Double.isInfinite(result.nearestDistance()));
        assertEquals(0, result.visibleCountWithin12());
    }

    @Test
    @DisplayName("Passive animals never count as visible hostiles")
    void passiveAnimalsNeverCount() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(false, 4.0, true),
                new HostileProximity.Sample(false, 6.0, true)));

        assertEquals(0, result.count());
        assertEquals(0, result.visibleCountWithin12());
    }

    @Test
    @DisplayName("A hostile behind a solid block is counted nearby but not visible")
    void hostileBehindWallIsNotVisible() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 10.0, false),
                new HostileProximity.Sample(true, 14.0, false)));

        assertEquals(2, result.count());
        assertEquals(10.0, result.nearestDistance());
        assertEquals(0, result.visibleCountWithin12());
    }

    @Test
    @DisplayName("One visible hostile within 12 blocks is not a proximity pair")
    void oneVisibleHostileWithinTwelve() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 8.0, true),
                new HostileProximity.Sample(true, 9.0, false)));

        assertEquals(2, result.count());
        assertEquals(1, result.visibleCountWithin12());
    }

    @Test
    @DisplayName("Hostiles beyond 12 blocks are not visible close hostiles")
    void hostilesBeyondTwelveAreNotVisibleClose() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 13.0, true),
                new HostileProximity.Sample(true, 15.0, true)));

        assertEquals(2, result.count());
        assertEquals(13.0, result.nearestDistance());
        assertEquals(0, result.visibleCountWithin12());
    }

    @Test
    @DisplayName("Two visible hostiles within 12 blocks are counted")
    void twoVisibleHostilesWithinTwelve() {
        HostileProximity.Result result = HostileProximity.measure(List.of(
                new HostileProximity.Sample(true, 6.0, true),
                new HostileProximity.Sample(true, 12.0, true),
                new HostileProximity.Sample(false, 3.0, true)));

        assertEquals(2, result.count());
        assertEquals(6.0, result.nearestDistance());
        assertEquals(2, result.visibleCountWithin12());
    }
}
