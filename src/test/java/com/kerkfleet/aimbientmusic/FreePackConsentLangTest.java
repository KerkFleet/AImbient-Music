package com.kerkfleet.aimbientmusic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Consent body must disclose AI-generated Creator-Funded Catalog files and the
 * download host. Accept and Decline labels stay unchanged.
 */
class FreePackConsentLangTest {

    private static final Path LANG = Path.of(
            "src/main/resources/assets/aimbientmusic/lang/en_us.json");

    @Test
    @DisplayName("Consent body names AI-generated music and the Creator-Funded Catalog download host")
    void consentBodyDisclosesAiGeneratedPackAndDownloadHost() throws Exception {
        String body = langValue("aimbientmusic.consent.body");

        assertTrue(body.contains("Creator-Funded Catalog"), body);
        assertTrue(body.contains("AI-generated"), body);
        assertTrue(body.contains("cdn.aimbientmusic.com"), body);
        assertFalse(body.contains("hosted service"), body);
    }

    @Test
    @DisplayName("Accept and Decline consent labels stay unchanged")
    void acceptAndDeclineLabelsStayUnchanged() throws Exception {
        assertEquals("Accept download", langValue("aimbientmusic.consent.accept"));
        assertEquals("Decline and use Local Only", langValue("aimbientmusic.consent.decline"));
        assertEquals(
                "Decline keeps this client in Local Only mode with no pack download.",
                langValue("aimbientmusic.consent.declineHint"));
    }

    private static String langValue(String key) throws Exception {
        String json = Files.readString(LANG);
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\": \"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), "missing lang key " + key);
        return matcher.group(1);
    }
}
