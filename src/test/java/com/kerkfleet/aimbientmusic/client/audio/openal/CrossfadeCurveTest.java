package com.kerkfleet.aimbientmusic.client.audio.openal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Spec 2 DW-3: equal-power and linear fade curves.
 */
class CrossfadeCurveTest {

    @Test
    @DisplayName("Equal-power fade-in and fade-out stay complementary in power")
    void equalPowerIsComplementary() {
        CrossfadeCurve curve = new CrossfadeCurve(CrossfadeCurve.Type.EQUAL_POWER);
        assertEquals(0.0f, curve.fadeIn(0.0f), 0.0001f);
        assertEquals(1.0f, curve.fadeOut(0.0f), 0.0001f);
        assertEquals(1.0f, curve.fadeIn(1.0f), 0.0001f);
        assertEquals(0.0f, curve.fadeOut(1.0f), 0.0001f);
        float midIn = curve.fadeIn(0.5f);
        float midOut = curve.fadeOut(0.5f);
        assertEquals(1.0f, midIn * midIn + midOut * midOut, 0.0001f);
        assertTrue(midIn > 0.7f && midIn < 0.72f);
    }

    @Test
    @DisplayName("Linear curve is a straight ramp and YAML parse accepts linear")
    void linearCurveAndParse() {
        CrossfadeCurve curve = new CrossfadeCurve(CrossfadeCurve.parse("linear"));
        assertEquals(CrossfadeCurve.Type.LINEAR, curve.type());
        assertEquals(0.25f, curve.fadeIn(0.25f), 0.0001f);
        assertEquals(0.75f, curve.fadeOut(0.25f), 0.0001f);
        assertEquals(CrossfadeCurve.Type.EQUAL_POWER, CrossfadeCurve.parse("equal_power"));
        assertEquals(CrossfadeCurve.Type.EQUAL_POWER, CrossfadeCurve.parse(null));
    }
}
