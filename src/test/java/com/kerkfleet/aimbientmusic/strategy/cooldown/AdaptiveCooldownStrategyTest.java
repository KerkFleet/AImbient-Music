package com.kerkfleet.aimbientmusic.strategy.cooldown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import com.kerkfleet.aimbientmusic.configuration.IConfigurationManager;
import com.kerkfleet.aimbientmusic.configuration.MusicConfigDefaults;

/**
 * Tests for the adaptive cooldown clock.
 *
 * An unstubbed configuration mock returns null, and the strategy then uses
 * the defaults on {@link MusicConfigDefaults.Cooldown}.
 *
 * @author KerkFleet
 */
class AdaptiveCooldownStrategyTest {

    private static final long MINUTE = AdaptiveCooldownStrategy.MILLIS_PER_MINUTE;

    @Mock
    private IConfigurationManager configManager;

    @Mock
    private Random random;

    private AdaptiveCooldownStrategy strategy;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(random.nextInt(org.mockito.ArgumentMatchers.anyInt())).thenReturn(0);
        strategy = new AdaptiveCooldownStrategy(configManager, random);
    }

    @Test
    @DisplayName("Should be complete before any successful play")
    void shouldBeCompleteBeforeAnyPlay() {
        assertTrue(strategy.isCooldownComplete(0L));
        assertEquals(0L, strategy.getRemainingMillis(1_000L));
        assertTrue(strategy.hasCooldownDeadlinePassed());
        assertEquals(CooldownFrequency.NORMAL, strategy.getFrequency());
        assertEquals("AdaptiveCooldownStrategy", strategy.getStrategyName());
    }

    @Test
    @DisplayName("Should report the deadline from the system clock")
    void shouldReportDeadlineFromSystemClock() {
        long now = System.currentTimeMillis();
        strategy.recordSuccessfulPlay(now);

        assertFalse(strategy.hasCooldownDeadlinePassed());

        strategy.reset();
        assertTrue(strategy.hasCooldownDeadlinePassed());
    }

    @Test
    @DisplayName("Should reject a null configuration manager or random source")
    void shouldRejectNullDependencies() {
        assertThrows(NullPointerException.class, () -> new AdaptiveCooldownStrategy(null));
        assertThrows(NullPointerException.class, () -> new AdaptiveCooldownStrategy(configManager, null));
    }

    @Test
    @DisplayName("Should roll the normal minimum when configuration is missing")
    void shouldUseNormalMinimumWhenConfigIsMissing() {
        strategy.recordSuccessfulPlay(1_000L);

        assertFalse(strategy.isCooldownComplete(1_000L + (6 * MINUTE) - 1));
        assertEquals(1L, strategy.getRemainingMillis(1_000L + (6 * MINUTE) - 1));
        assertTrue(strategy.isCooldownComplete(1_000L + (6 * MINUTE)));
        assertEquals(0L, strategy.getRemainingMillis(1_000L + (6 * MINUTE)));
    }

    @Test
    @DisplayName("Should replace the window on the next successful play")
    void shouldReplaceWindowOnNextPlay() {
        strategy.recordSuccessfulPlay(0L);
        strategy.recordSuccessfulPlay(MINUTE);

        assertFalse(strategy.isCooldownComplete(MINUTE + (6 * MINUTE) - 1));
        assertTrue(strategy.isCooldownComplete(MINUTE + (6 * MINUTE)));
    }

    @Test
    @DisplayName("Should keep the same window across repeated checks")
    void shouldNotChangeWindowWhenChecked() {
        strategy.recordSuccessfulPlay(0L);

        assertEquals(6 * MINUTE, strategy.getRemainingMillis(0L));
        assertEquals(6 * MINUTE, strategy.getRemainingMillis(0L));
        assertFalse(strategy.isCooldownComplete(0L));
    }

    @Test
    @DisplayName("Should use the rare range")
    void shouldUseRareRange() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_SETTING)).thenReturn("rare");
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_RARE)).thenReturn(List.of(8, 12));

        strategy.recordSuccessfulPlay(0L);

        assertEquals(CooldownFrequency.RARE, strategy.getFrequency());
        assertFalse(strategy.isCooldownComplete((8 * MINUTE) - 1));
        assertTrue(strategy.isCooldownComplete(8 * MINUTE));
    }

    @Test
    @DisplayName("Should use the frequent range regardless of setting case")
    void shouldUseFrequentRange() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_SETTING)).thenReturn("FREQUENT");
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_FREQUENT)).thenReturn(List.of(4, 8));

        strategy.recordSuccessfulPlay(0L);

        assertEquals(CooldownFrequency.FREQUENT, strategy.getFrequency());
        assertTrue(strategy.isCooldownComplete(4 * MINUTE));
        assertFalse(strategy.isCooldownComplete((4 * MINUTE) - 1));
    }

    @Test
    @DisplayName("Should fall back to normal for an unknown frequency")
    void shouldFallBackToNormalForUnknownFrequency() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_SETTING)).thenReturn("weekly");

        assertEquals(CooldownFrequency.NORMAL, strategy.getFrequency());
        strategy.recordSuccessfulPlay(0L);
        assertEquals(6 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should treat an empty range as a zero-length window")
    void shouldTreatEmptyRangeAsZero() {
        List<Integer> emptyRange = List.of();
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL)).thenReturn(emptyRange);

        strategy.recordSuccessfulPlay(5_000L);

        assertTrue(strategy.isCooldownComplete(5_000L));
        assertEquals(0L, strategy.getRemainingMillis(5_000L));
    }

    @Test
    @DisplayName("Should treat a range of only nulls as empty")
    void shouldTreatNullBoundsAsEmpty() {
        List<Integer> range = new ArrayList<>();
        range.add(null);
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL)).thenReturn(range);

        strategy.recordSuccessfulPlay(0L);

        assertTrue(strategy.isCooldownComplete(0L));
    }

    @Test
    @DisplayName("Should swap a reversed min and max")
    void shouldSwapReversedRange() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL)).thenReturn(List.of(10, 6));
        when(random.nextInt(org.mockito.ArgumentMatchers.anyInt())).thenAnswer(invocation -> {
            assertEquals(Integer.valueOf(5), invocation.getArgument(0));
            return 0;
        });

        strategy.recordSuccessfulPlay(0L);

        assertEquals(6 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should include the maximum minute in the roll")
    void shouldIncludeMaximumMinute() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL)).thenReturn(List.of(6, 10));
        when(random.nextInt(org.mockito.ArgumentMatchers.anyInt())).thenAnswer(invocation -> {
            assertEquals(Integer.valueOf(5), invocation.getArgument(0));
            return 4;
        });

        strategy.recordSuccessfulPlay(0L);

        assertEquals(10 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should use a single configured bound for both ends")
    void shouldUseSingleBound() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL)).thenReturn(List.of(7));

        strategy.recordSuccessfulPlay(0L);

        assertEquals(7 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should skip null entries and clamp negatives")
    void shouldSkipNullsAndClampNegatives() {
        List<Integer> range = new ArrayList<>();
        range.add(null);
        range.add(-4);
        range.add(5);
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL)).thenReturn(range);

        strategy.recordSuccessfulPlay(0L);

        assertEquals(0L, strategy.getRemainingMillis(0L));
        assertTrue(strategy.isCooldownComplete(0L));
        assertFalse(strategy.isCooldownComplete(-1L));
    }

    @Test
    @DisplayName("Should shorten the window when the player is very active")
    void shouldShortenWindowForHighActivity() {
        strategy.recordSuccessfulPlay(0L, true);

        assertEquals(Math.round(6 * 0.8d * MINUTE), strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should lengthen the window after three recent plays")
    void shouldLengthenWindowWhenSaturated() {
        strategy.recordSuccessfulPlay(0L);
        strategy.recordSuccessfulPlay(0L);
        strategy.recordSuccessfulPlay(0L);

        assertEquals(Math.round(6 * 1.5d * MINUTE), strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should cap the adaptive multiplier")
    void shouldCapAdaptiveMultiplier() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.ADAPTIVE_SATURATION_INCREASE)).thenReturn(5.0d);
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.ADAPTIVE_MAX_MULTIPLIER)).thenReturn(2.0d);

        strategy.recordSuccessfulPlay(0L);
        strategy.recordSuccessfulPlay(0L);
        strategy.recordSuccessfulPlay(0L);

        assertEquals(12 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should ignore a non-finite activity factor")
    void shouldIgnoreNonFiniteActivityFactor() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.ADAPTIVE_ACTIVITY_REDUCTION))
                .thenReturn(Double.NaN);

        strategy.recordSuccessfulPlay(0L, true);

        assertEquals(6 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should use defaults when configuration access throws")
    void shouldUseDefaultsWhenConfigThrows() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_SETTING))
                .thenThrow(new IllegalStateException("unavailable"));
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FREQUENCY_NORMAL))
                .thenThrow(new IllegalStateException("unavailable"));

        strategy.recordSuccessfulPlay(0L);

        assertEquals(CooldownFrequency.NORMAL, strategy.getFrequency());
        assertEquals(6 * MINUTE, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should wait about a minute after generation fails, not the play cooldown")
    void shouldUseShortFailureCooldown() {
        strategy.recordGenerationFailure(0L);

        assertFalse(strategy.isCooldownComplete(59_999L));
        assertEquals(1L, strategy.getRemainingMillis(59_999L));
        assertTrue(strategy.isCooldownComplete(60_000L));

        strategy.recordSuccessfulPlay(60_000L);
        assertFalse(strategy.isCooldownComplete(60_000L + (6 * MINUTE) - 1));
        assertTrue(strategy.isCooldownComplete(60_000L + (6 * MINUTE)));
    }

    @Test
    @DisplayName("Should keep a longer play cooldown when a failure is recorded during it")
    void shouldNotReplaceALongerPlayCooldownWithTheFailureWindow() {
        strategy.recordSuccessfulPlay(0L);
        strategy.recordGenerationFailure(1_000L);

        assertEquals((6 * MINUTE) - 1_000L, strategy.getRemainingMillis(1_000L));
    }

    @Test
    @DisplayName("Should read the configured failure cooldown and ignore failures for saturation")
    void shouldReadConfiguredFailureCooldown() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FAILURE_COOLDOWN_SECONDS)).thenReturn(15);

        strategy.recordGenerationFailure(1_000L);
        strategy.recordGenerationFailure(1_000L);
        strategy.recordGenerationFailure(1_000L);
        assertEquals(15_000L, strategy.getRemainingMillis(1_000L));

        strategy.recordSuccessfulPlay(20_000L);
        assertEquals(6 * MINUTE, strategy.getRemainingMillis(20_000L));
    }

    @Test
    @DisplayName("Should treat a negative failure cooldown as immediate")
    void shouldClampNegativeFailureCooldown() {
        when(configManager.getConfig(MusicConfigDefaults.Cooldown.FAILURE_COOLDOWN_SECONDS)).thenReturn(-5);

        strategy.recordGenerationFailure(0L);

        assertTrue(strategy.isCooldownComplete(0L));
    }

    @Test
    @DisplayName("Should clear the window on reset")
    void shouldClearWindowOnReset() {
        strategy.recordSuccessfulPlay(0L);
        strategy.reset();

        assertTrue(strategy.isCooldownComplete(0L));
        assertEquals(0L, strategy.getRemainingMillis(0L));
    }

    @Test
    @DisplayName("Should resolve frequency names")
    void shouldResolveFrequencyNames() {
        assertEquals(CooldownFrequency.RARE, CooldownFrequency.fromSetting(" RARE "));
        assertEquals(CooldownFrequency.NORMAL, CooldownFrequency.fromSetting(null));
        assertEquals(CooldownFrequency.NORMAL, CooldownFrequency.fromSetting("nope"));
        assertEquals("frequent", CooldownFrequency.FREQUENT.getConfigKey());
    }
}
