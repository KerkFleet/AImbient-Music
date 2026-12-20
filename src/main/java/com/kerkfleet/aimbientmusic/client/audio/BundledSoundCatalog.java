package com.kerkfleet.aimbientmusic.client.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.kerkfleet.aimbientmusic.AImbientMusic;

/**
 * Names of bundled streamed events. SoundEvents are registered only when the ogg exists.
 * The jar currently ships none of these files, so the registration list stays empty.
 */
public final class BundledSoundCatalog {

    public static final List<BundledSound> CANDIDATES = List.of(
            new BundledSound("ambient_forest", "/assets/aimbientmusic/sounds/ambient/forest_1.ogg"),
            new BundledSound("ambient_cave", "/assets/aimbientmusic/sounds/ambient/cave_1.ogg"),
            new BundledSound("ambient_ocean", "/assets/aimbientmusic/sounds/ambient/ocean_1.ogg"),
            new BundledSound("ambient_night", "/assets/aimbientmusic/sounds/ambient/night_1.ogg"));

    private BundledSoundCatalog() {
    }

    public static List<String> eventsToRegister(Predicate<String> resourceExists) {
        if (resourceExists == null) {
            return List.of();
        }
        List<String> ready = new ArrayList<>();
        for (BundledSound sound : CANDIDATES) {
            try {
                if (resourceExists.test(sound.resourcePath())) {
                    ready.add(sound.eventName());
                }
            } catch (Exception failure) {
                AImbientMusic.LOGGER.debug("Sound resource check failed for {}: {}",
                        sound.eventName(), failure.getMessage());
            }
        }
        return List.copyOf(ready);
    }

    public static void logRegistrationPlan(Predicate<String> resourceExists) {
        List<String> ready = eventsToRegister(resourceExists);
        if (ready.isEmpty()) {
            AImbientMusic.LOGGER.info("No SoundEvents registered; bundled ogg files are not in the jar");
            return;
        }
        AImbientMusic.LOGGER.info("Bundled ogg files present for events: {}", ready);
    }

    public record BundledSound(String eventName, String resourcePath) {
    }
}
