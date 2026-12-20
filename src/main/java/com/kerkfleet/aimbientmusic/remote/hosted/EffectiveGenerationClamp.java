package com.kerkfleet.aimbientmusic.remote.hosted;

import com.kerkfleet.aimbientmusic.contract.v1.AccountTier;

/**
 * In-memory Generation Frequency clamp for hosted accounts.
 *
 * The saved YAML {@code player_settings.generation_frequency} is never rewritten.
 * {@code credits_remaining: null} does not invent a credit count.
 */
public final class EffectiveGenerationClamp {

    private EffectiveGenerationClamp() {
    }

    /**
     * Effective Generation Frequency after hosted account rules.
     *
     * @param savedFrequency YAML Generation Frequency, 0-100
     * @param snapshot       current hosted account snapshot, may be null
     * @return saved value, or {@code 0} when generation must not be requested
     */
    public static int effectiveFrequency(int savedFrequency, HostedAccountSnapshot snapshot) {
        if (savedFrequency <= 0) {
            return 0;
        }
        if (mustClamp(snapshot)) {
            return 0;
        }
        return savedFrequency;
    }

    /**
     * True when hosted generation requests must not be sent.
     *
     * @param snapshot current account snapshot, may be null
     * @return whether generation is clamped to {@code 0%}
     */
    public static boolean mustClamp(HostedAccountSnapshot snapshot) {
        if (snapshot == null || !snapshot.authenticated() || snapshot.tokenInvalid()) {
            return true;
        }
        if (snapshot.tier() != AccountTier.LIBRARY_PASS) {
            return true;
        }
        if (!snapshot.generationAllowed()) {
            return true;
        }
        if (snapshot.paymentRequired()) {
            return true;
        }
        Integer credits = snapshot.creditsRemaining();
        return credits != null && credits.intValue() == 0;
    }
}
