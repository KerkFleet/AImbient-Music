package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BossBarVisibilityTest {

    @Test
    @DisplayName("A non-empty bar map is visible even when the field is not named events")
    void visibleBarDoesNotDependOnOfficialFieldName() {
        FakeOverlay overlay = new FakeOverlay();
        overlay.bars.put("boss", "ender_dragon");

        assertTrue(BossBarVisibility.overlayHasVisibleBar(overlay));
    }

    @Test
    @DisplayName("An empty bar map is not visible")
    void emptyBarMapIsNotVisible() {
        assertFalse(BossBarVisibility.overlayHasVisibleBar(new FakeOverlay()));
        assertFalse(BossBarVisibility.overlayHasVisibleBar(null));
    }

    @Test
    @DisplayName("The production probe does not look up the official events field name")
    void probeDoesNotDependOnOfficialEventsName() throws Exception {
        String source = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/gather/BossBarVisibility.java"));

        assertFalse(source.contains("\"events\""));
        assertFalse(source.contains("getDeclaredField(\"events\")"));
        assertTrue(source.contains("Map.class.isAssignableFrom"));
        assertTrue(source.contains("overlayHasRaidBar"));
    }

    /**
     * Overlay stand-in whose map field uses a reobfuscated-style name.
     */
    private static final class FakeOverlay {
        private final Map<String, String> bars = new LinkedHashMap<>();
    }
}
