package com.kerkfleet.aimbientmusic.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BundledSoundCatalogTest {

    @Test
    @DisplayName("Missing ogg files are not registered")
    void missingFilesAreSkipped() {
        List<String> registered = new ArrayList<>();
        for (String event : BundledSoundCatalog.eventsToRegister(path -> false)) {
            registered.add(event);
        }

        assertTrue(registered.isEmpty());
    }

    @Test
    @DisplayName("A present ogg is the only event eligible for registration")
    void presentFileIsEligible() {
        String present = BundledSoundCatalog.CANDIDATES.get(0).resourcePath();

        List<String> events = BundledSoundCatalog.eventsToRegister(present::equals);

        assertEquals(List.of("ambient_forest"), events);
    }

    @Test
    @DisplayName("The jar does not contain the bundled ogg files")
    void jarHasNoBundledOggs() {
        List<String> events = BundledSoundCatalog.eventsToRegister(
                path -> BundledSoundCatalog.class.getResource(path) != null);

        assertTrue(events.isEmpty());
    }

    @Test
    @DisplayName("A null resource check registers nothing")
    void nullCheck() {
        assertTrue(BundledSoundCatalog.eventsToRegister(null).isEmpty());
    }
}
