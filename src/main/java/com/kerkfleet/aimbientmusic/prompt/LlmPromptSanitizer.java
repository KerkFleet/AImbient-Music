package com.kerkfleet.aimbientmusic.prompt;

import java.util.Locale;

/**
 * Cleans optional LLM prompt text before it is sent to Stability.
 *
 * Output is trimmed, control characters are collapsed, length is capped, and
 * the instrumental guardrail is appended when missing.
 */
public final class LlmPromptSanitizer {

    /** Instrumental guardrail required on every BYOK Stability prompt. */
    public static final String GUARDRAIL = "No vocals, no lyrics, no speech.";

    /** Maximum prompt length after sanitizing, including the guardrail. */
    public static final int MAX_LENGTH = 1000;

    private LlmPromptSanitizer() {
    }

    /**
     * Sanitizes LLM output. Blank or empty results stay empty so callers can
     * fall back to {@link ContextPromptBuilder}.
     *
     * @param raw LLM text, may be null
     * @return sanitized prompt, or empty when nothing usable remains
     */
    public static String sanitize(String raw) {
        if (raw == null) {
            return "";
        }
        String collapsed = collapseControls(raw).trim();
        if (collapsed.isEmpty()) {
            return "";
        }
        String withGuardrail = appendGuardrail(collapsed);
        return cap(withGuardrail);
    }

    static String collapseControls(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        boolean pendingSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch < 0x20 || ch == 0x7F) {
                pendingSpace = out.length() > 0;
                continue;
            }
            if (Character.isWhitespace(ch)) {
                pendingSpace = out.length() > 0;
                continue;
            }
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.append(ch);
        }
        return out.toString();
    }

    private static String appendGuardrail(String text) {
        if (containsGuardrail(text)) {
            return text;
        }
        return text + ". " + GUARDRAIL;
    }

    private static boolean containsGuardrail(String text) {
        String folded = text.toLowerCase(Locale.ROOT);
        return folded.contains("no vocals")
                && folded.contains("no lyrics")
                && folded.contains("no speech");
    }

    private static String cap(String text) {
        if (text.length() <= MAX_LENGTH) {
            return text;
        }
        String suffix = ". " + GUARDRAIL;
        int budget = MAX_LENGTH - suffix.length();
        if (budget < 1) {
            return GUARDRAIL;
        }
        String head = text.substring(0, Math.min(text.length(), budget)).trim();
        if (containsGuardrail(head) && head.length() <= MAX_LENGTH) {
            return head;
        }
        if (head.endsWith(".")) {
            head = head.substring(0, head.length() - 1).trim();
        }
        if (head.isEmpty()) {
            return GUARDRAIL;
        }
        String capped = head + suffix;
        return capped.length() <= MAX_LENGTH ? capped : capped.substring(0, MAX_LENGTH);
    }
}
