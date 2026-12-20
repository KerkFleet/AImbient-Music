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
    }
}
