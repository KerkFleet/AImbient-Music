package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Weather labels from rain, thunder, temperature, and biome precipitation.
 */
class SnapshotLabelsWeatherTest {

    private static final float WARM = 0.8f;
    private static final float COLD = 0.0f;

    @Test
    @DisplayName("Precipitation none during rain reports clear")
    void noneDuringRainReportsClear() {
        assertEquals("clear", SnapshotLabels.weather(false, true, WARM, "none"));
    }

    @Test
    @DisplayName("Precipitation none during thunder reports clear")
    void noneDuringThunderReportsClear() {
        assertEquals("clear", SnapshotLabels.weather(true, true, WARM, "none"));
    }

    @Test
    @DisplayName("Snow precipitation during thunder keeps thunderstorm")
    void snowDuringThunderKeepsThunderstorm() {
        assertEquals("thunderstorm", SnapshotLabels.weather(true, true, COLD, "snow"));
    }

    @Test
    @DisplayName("Rain precipitation in a cold biome reports snow")
    void rainPrecipitationInColdBiomeReportsSnow() {
        assertEquals("snow", SnapshotLabels.weather(false, true, COLD, "rain"));
    }

    @Test
    @DisplayName("Not raining reports clear")
    void notRainingReportsClear() {
        assertEquals("clear", SnapshotLabels.weather(false, false, WARM, "rain"));
        assertEquals("clear", SnapshotLabels.weather(false, false, COLD, "snow"));
        assertEquals("clear", SnapshotLabels.weather(false, false, WARM, "none"));
    }

    @Test
    @DisplayName("Rain precipitation in a warm biome still reports rain")
    void rainPrecipitationInWarmBiomeReportsRain() {
        assertEquals("rain", SnapshotLabels.weather(false, true, WARM, "rain"));
    }
}
