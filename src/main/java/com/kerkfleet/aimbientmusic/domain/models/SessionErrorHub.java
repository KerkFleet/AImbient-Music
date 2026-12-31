package com.kerkfleet.aimbientmusic.domain.models;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Once-per-game-session error memory for client chat notices.
 *
 * A game session lasts from process start until shutdown. World leave and
 * rejoin do not clear raised types. Chat posting stays on the client.
 */
public final class SessionErrorHub {

    /** Chat prefix applied by the client sink. */
    public static final String CHAT_PREFIX = "[AImbient] ";

    public static final String LLM_KEY_REJECTED = "aimbientmusic.notice.llmKeyRejected";
    public static final String STABILITY_KEY_REJECTED = "aimbientmusic.notice.stabilityKeyRejected";
    public static final String STABILITY_CREDITS = "aimbientmusic.notice.stabilityCredits";
    public static final String HOSTED_SIGN_IN_EXPIRED = "aimbientmusic.notice.hostedSignInExpired";
    public static final String HOSTED_CREDITS = "aimbientmusic.notice.hostedCredits";
    public static final String LIBRARY_PASS_ENDED = "aimbientmusic.notice.libraryPassEnded";
    public static final String HOSTED_UNREACHABLE = "aimbientmusic.notice.hostedUnreachable";
    public static final String SAVE_FAILED = "aimbientmusic.notice.saveFailed";
    public static final String BYOK_HOURLY_CAP = "aimbientmusic.notice.byokHourlyCap";
    public static final String BYOK_PAUSED = "aimbientmusic.notice.byokPaused";
    public static final String HOSTED_RATE_LIMITED = "aimbientmusic.notice.hostedRateLimited";
    public static final String HOSTED_SPEND_CAP = "aimbientmusic.notice.hostedSpendCap";

    private final Set<String> raised = new LinkedHashSet<>();
    private final Set<String> posted = new LinkedHashSet<>();
    private boolean llmKeyRejected;
    private boolean llmKeyRejectedWarned;
    private boolean stabilityAuthRejected;
    private boolean stabilityCreditsExhausted;
    private boolean hostedCreditsOrPassRaised;
    private boolean sawLibraryPass;

    /**
     * Records an LLM 401/403. Later LLM calls stay off for this game session.
     */
    public synchronized void markLlmKeyRejected() {
        llmKeyRejected = true;
        raised.add(LLM_KEY_REJECTED);
    }

    /**
     * True after an LLM 401/403 in this game session.
     *
     * @return whether LLM calls stay off
     */
    public synchronized boolean llmKeyRejected() {
        return llmKeyRejected;
    }

    /**
     * True the first time the LLM rejection WARN should be logged.
     *
     * @return whether this call should emit the WARN
     */
    public synchronized boolean markLlmKeyRejectedWarned() {
        if (llmKeyRejectedWarned) {
            return false;
        }
        llmKeyRejectedWarned = true;
        return true;
    }

    /**
     * Records a Stability 401/403 and suppresses the BYOK breaker notice.
     */
    public synchronized void markStabilityKeyRejected() {
        stabilityAuthRejected = true;
        raised.add(STABILITY_KEY_REJECTED);
    }

    /**
     * Records a Stability 402 or insufficient-credit response.
     */
    public synchronized void markStabilityCreditsExhausted() {
        stabilityCreditsExhausted = true;
        raised.add(STABILITY_CREDITS);
    }

    /**
     * True when Stability auth or credit failure already paused generation.
     *
     * @return whether type 8 must not also post for the same pause
     */
    public synchronized boolean stabilityAuthOrCreditPaused() {
        return stabilityAuthRejected || stabilityCreditsExhausted;
    }

    /**
     * True when Stability generation stays off for this game session.
     *
     * @return whether a new Stability port should start unavailable
     */
    public synchronized boolean stabilitySessionBlocked() {
        return stabilityAuthRejected || stabilityCreditsExhausted;
    }

    /**
     * Records a hosted 401 from generate or account status.
     */
    public synchronized void markHostedSignInExpired() {
        raised.add(HOSTED_SIGN_IN_EXPIRED);
    }

    /**
     * Records hosted credit exhaustion. Shares type 5 with Library Pass ended.
     */
    public synchronized void markHostedCreditsExhausted() {
        raiseHostedCreditsOrPass(HOSTED_CREDITS);
    }

    /**
     * Records that a Library Pass tier ended. Shares type 5 with credits.
     */
    public synchronized void markLibraryPassEnded() {
        raiseHostedCreditsOrPass(LIBRARY_PASS_ENDED);
    }

    /**
     * Observes Library Pass catalog use so a later drop can raise type 5.
     *
     * @param usesLibraryPassCatalog current snapshot flag
     * @param tokenInvalid           true when the hosted token is invalid
     */
    public synchronized void observeLibraryPass(boolean usesLibraryPassCatalog, boolean tokenInvalid) {
        if (tokenInvalid) {
            return;
        }
        if (usesLibraryPassCatalog) {
            sawLibraryPass = true;
            return;
        }
        if (sawLibraryPass) {
            sawLibraryPass = false;
            raiseHostedCreditsOrPass(LIBRARY_PASS_ENDED);
        }
    }

    /**
     * Records hosted generate unreachability after retries are exhausted.
     */
    public synchronized void markHostedUnreachable() {
        raised.add(HOSTED_UNREACHABLE);
    }

    /**
     * Records a tracks-folder save failure.
     */
    public synchronized void markSaveFailed() {
        raised.add(SAVE_FAILED);
    }

    /**
     * Records a type 8 spending-cap, rate-limit, or breaker alert key.
     *
     * @param langKey existing notice key
     */
    public synchronized void markExistingAlert(String langKey) {
        if (langKey == null || langKey.isBlank()) {
            return;
        }
        if (BYOK_PAUSED.equals(langKey) && stabilityAuthOrCreditPaused()) {
            return;
        }
        raised.add(langKey);
    }

    /**
     * Pending keys that have been raised and not yet posted.
     *
     * @param playerInWorld true when chat can be shown
     * @return keys to post now
     */
    public synchronized List<String> drainPending(boolean playerInWorld) {
        if (!playerInWorld) {
            return List.of();
        }
        List<String> pending = new ArrayList<>();
        for (String key : raised) {
            if (posted.add(key)) {
                pending.add(key);
            }
        }
        return List.copyOf(pending);
    }

    /**
     * Keys already posted in this game session. Tests use this.
     *
     * @return posted keys
     */
    public synchronized List<String> postedKeys() {
        return List.copyOf(posted);
    }

    /**
     * Keys raised in this game session, posted or still pending.
     *
     * @return raised keys
     */
    public synchronized List<String> raisedKeys() {
        return List.copyOf(raised);
    }

    private void raiseHostedCreditsOrPass(String langKey) {
        if (hostedCreditsOrPassRaised) {
            return;
        }
        hostedCreditsOrPassRaised = true;
        raised.add(langKey);
    }
}
