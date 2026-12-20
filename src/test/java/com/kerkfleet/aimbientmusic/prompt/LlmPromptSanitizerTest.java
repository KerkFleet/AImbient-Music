package com.kerkfleet.aimbientmusic.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Trim, cap, control-character collapse, and instrumental guardrail.
 */
class LlmPromptSanitizerTest {

    @Test
    @DisplayName("Trim, collapse control characters, and append the guardrail when missing")
    void sanitizesAndAppendsGuardrail() {
        String sanitized = LlmPromptSanitizer.sanitize("  Calm\nforest\tambience\u0001  ");
        assertEquals("Calm forest ambience. " + LlmPromptSanitizer.GUARDRAIL, sanitized);
        assertFalse(sanitized.contains("\n"));
        assertFalse(sanitized.contains("\t"));
    }

    @Test
    @DisplayName("Existing instrumental guardrail is kept")
    void keepsExistingGuardrail() {
        String raw = "Driving combat drums. No vocals, no lyrics, no speech.";
        assertEquals(raw, LlmPromptSanitizer.sanitize(raw));
    }

    @Test
    @DisplayName("Oversized text is capped and still ends with the guardrail")
    void capsLengthAndKeepsGuardrail() {
        String raw = "Calm ".repeat(400);
        String sanitized = LlmPromptSanitizer.sanitize(raw);
        assertTrue(sanitized.length() <= LlmPromptSanitizer.MAX_LENGTH);
        assertTrue(sanitized.endsWith(LlmPromptSanitizer.GUARDRAIL));
    }

    @Test
    @DisplayName("Blank LLM text stays empty")
    void blankStaysEmpty() {
        assertEquals("", LlmPromptSanitizer.sanitize(" \n\t "));
        assertEquals("", LlmPromptSanitizer.sanitize(null));
    }
}
