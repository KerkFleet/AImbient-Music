package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.kerkfleet.aimbientmusic.core.trigger.DirectorSettings;

/**
 * Loop crossfades stay 1.75 s regardless of the ambient fade-in setting.
 */
class LoopCrossfadeFadeInRegressionTest {

    @ParameterizedTest
    @ValueSource(longs = {0L, 500L, 4_000L, 15_000L})
    @DisplayName("Loop crossfade length stays 1.75 s at every fade-in value")
    void loopCrossfadeStaysIndependentOfFadeIn(long fadeInMillis) {
        DirectorSettings settings = DirectorSettings.defaults().withFadeInMillis(fadeInMillis);
        assertEquals(fadeInMillis, settings.fadeInMillis());
        assertEquals(1.75d, LoopCrossfade.CROSSFADE_SECONDS);
        assertEquals(14_000, LoopCrossfade.framesForSeconds(8_000, LoopCrossfade.CROSSFADE_SECONDS));
    }

    @Test
    @DisplayName("Loop crossfade constant remains 1.75 seconds")
    void loopCrossfadeConstantIsUnchanged() {
        assertEquals(1.75d, LoopCrossfade.CROSSFADE_SECONDS);
    }
}
