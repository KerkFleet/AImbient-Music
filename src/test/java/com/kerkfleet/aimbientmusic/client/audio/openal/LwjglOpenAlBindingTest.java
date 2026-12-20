package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.openal.AL10;
import org.mockito.MockedStatic;

/**
 * Regression: newly created music sources must be 2D listener-relative and non-attenuating.
 */
class LwjglOpenAlBindingTest {

    private static final int SOURCE_ID = 7;

    @Test
    @DisplayName("genSource configures a 2D listener-relative non-attenuating music source")
    void genSourceConfiguresListenerRelativeNonAttenuatingSource() {
        try (MockedStatic<AL10> al10 = mockStatic(AL10.class)) {
            al10.when(AL10::alGenSources).thenReturn(SOURCE_ID);

            int source = new LwjglOpenAlBinding().genSource();

            assertEquals(SOURCE_ID, source);
            al10.verify(() -> AL10.alSourcei(SOURCE_ID, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE));
            al10.verify(() -> AL10.alSource3f(SOURCE_ID, AL10.AL_POSITION, 0.0f, 0.0f, 0.0f));
            al10.verify(() -> AL10.alSourcef(SOURCE_ID, AL10.AL_ROLLOFF_FACTOR, 0.0f));
        }
    }
}
