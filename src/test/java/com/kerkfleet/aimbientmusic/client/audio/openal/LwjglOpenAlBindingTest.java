package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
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

    @Test
    @DisplayName("isSource is false for name 0 and does not query OpenAL")
    void isSourceRejectsZeroWithoutQuery() {
        try (MockedStatic<AL10> al10 = mockStatic(AL10.class)) {
            assertFalse(new LwjglOpenAlBinding().isSource(0));
            al10.verifyNoInteractions();
        }
    }

    @Test
    @DisplayName("isSource throws when no OpenAL context is current")
    void isSourceThrowsWhenContextUnavailable() {
        try (MockedStatic<ALC10> alc10 = mockStatic(ALC10.class);
                MockedStatic<AL10> al10 = mockStatic(AL10.class)) {
            alc10.when(ALC10::alcGetCurrentContext).thenReturn(0L);

            try {
                new LwjglOpenAlBinding().isSource(SOURCE_ID);
                throw new AssertionError("expected unavailable context to fail isSource");
            } catch (IllegalStateException expected) {
                al10.verifyNoInteractions();
            }
        }
    }

    @Test
    @DisplayName("isSource follows alIsSource when a context is current")
    void isSourceQueriesLiveName() {
        try (MockedStatic<ALC10> alc10 = mockStatic(ALC10.class);
                MockedStatic<AL10> al10 = mockStatic(AL10.class)) {
            alc10.when(ALC10::alcGetCurrentContext).thenReturn(1L);
            al10.when(() -> AL10.alIsSource(SOURCE_ID)).thenReturn(true);

            assertTrue(new LwjglOpenAlBinding().isSource(SOURCE_ID));
            al10.verify(() -> AL10.alIsSource(SOURCE_ID));
        }
    }
}
