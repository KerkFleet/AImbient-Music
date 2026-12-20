package com.kerkfleet.aimbientmusic.foundation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LogSanitizerTest {

    @Test
    @DisplayName("CR and LF are replaced so a log line cannot be split")
    void sanitizeReplacesLineBreaks() {
        assertEquals("stage__failed_now", LogSanitizer.sanitize("stage\r\nfailed\nnow"));
        assertEquals("plain", LogSanitizer.sanitize("plain"));
        assertNull(LogSanitizer.sanitize(null));
    }
}
