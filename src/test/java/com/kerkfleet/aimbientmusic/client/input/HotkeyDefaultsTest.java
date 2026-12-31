package com.kerkfleet.aimbientmusic.client.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;

/**
 * Default F6, F7, and F8 mappings, Controls labels, and client-only registration.
 * Toggle and flag actions are out of scope here.
 */
class HotkeyDefaultsTest {

    private static final Path LANG = Path.of(
            "src/main/resources/assets/aimbientmusic/lang/en_us.json");
    private static final Path KEYS = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/input/AimbientKeyMappings.java");
    private static final Path LIFECYCLE = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java");
    private static final Path MOD = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/AImbientMusic.java");
    private static final Path EVENTS = Path.of(
            "src/main/java/com/kerkfleet/aimbientmusic/client/events/ClientEvents.java");

    @Test
    @DisplayName("Toggle, flag, and open-config mappings default to F6, F7, and F8")
    void defaultsAreF6F7AndF8InAimbientCategory() {
        assertMapping(
                AimbientKeyMappings.TOGGLE,
                "key.aimbientmusic.toggle",
                InputConstants.KEY_F6);
        assertMapping(
                AimbientKeyMappings.FLAG_SKIP,
                "key.aimbientmusic.flag_skip",
                InputConstants.KEY_F7);
        assertMapping(
                AimbientKeyMappings.OPEN_STATUS,
                "key.aimbientmusic.open_status",
                InputConstants.KEY_F8);
        assertEquals("key.categories.aimbientmusic", AimbientKeyMappings.CATEGORY);
    }

    @Test
    @DisplayName("Lang file has the category and all three Controls labels")
    void langFileHasCategoryAndThreeKeyLabels() throws Exception {
        assertEquals("AImbient Music", langValue("key.categories.aimbientmusic"));
        assertEquals("Toggle AImbient Music On/Off", langValue("key.aimbientmusic.toggle"));
        assertEquals("Flag & Skip Track", langValue("key.aimbientmusic.flag_skip"));
        assertEquals("Open Config Screen", langValue("key.aimbientmusic.open_status"));
    }

    @Test
    @DisplayName("Open Config Screen label is exact and OPEN_STATUS keeps its mapping key")
    void openStatusKeepsMappingKeyAndUsesOpenConfigScreenLabel() throws Exception {
        assertEquals("key.aimbientmusic.open_status", AimbientKeyMappings.OPEN_STATUS.getName());
        assertEquals("Open Config Screen", langValue("key.aimbientmusic.open_status"));
        String keys = Files.readString(KEYS);
        assertTrue(keys.contains("\"key.aimbientmusic.open_status\""));
        assertFalse(keys.contains("key.aimbientmusic.open_config"));
    }

    @Test
    @DisplayName("Existing player binding for open_status is kept, including unbound")
    void existingOpenStatusBindingIsPreserved() throws Exception {
        KeyMapping mapping = AimbientKeyMappings.OPEN_STATUS;
        InputConstants.Key previous = mapping.getKey();
        try {
            mapping.setKey(InputConstants.UNKNOWN);
            assertTrue(mapping.isUnbound());
            assertEquals("key.aimbientmusic.open_status", mapping.getName());
            assertEquals(InputConstants.KEY_F8, mapping.getDefaultKey().getValue());

            InputConstants.Key rebound = InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_K);
            mapping.setKey(rebound);
            assertEquals(InputConstants.KEY_K, mapping.getKey().getValue());
            assertEquals("key.aimbientmusic.open_status", mapping.getName());
        } finally {
            mapping.setKey(previous);
        }

        String keys = Files.readString(KEYS);
        String lifecycle = Files.readString(LIFECYCLE);
        String events = Files.readString(EVENTS);
        assertFalse(keys.contains("setKey("));
        assertFalse(lifecycle.contains("setKey("));
        assertFalse(events.contains("OPEN_STATUS.setKey"));
        assertFalse(keys.contains("options.txt"));
        assertFalse(lifecycle.contains("options.txt"));
    }

    @Test
    @DisplayName("All three mappings register on RegisterKeyMappingsEvent from client-only startup")
    void allThreeMappingsRegisterClientOnly() throws Exception {
        String lifecycle = Files.readString(LIFECYCLE);
        String mod = Files.readString(MOD);
        String keys = Files.readString(KEYS);
        String events = Files.readString(EVENTS);

        assertTrue(lifecycle.contains("RegisterKeyMappingsEvent"));
        assertTrue(lifecycle.contains("event.register(AimbientKeyMappings.TOGGLE)"));
        assertTrue(lifecycle.contains("event.register(AimbientKeyMappings.FLAG_SKIP)"));
        assertTrue(lifecycle.contains("event.register(AimbientKeyMappings.OPEN_STATUS)"));
        assertTrue(mod.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"));
        assertTrue(mod.contains("ClientModLifecycle.hook"));
        assertFalse(mod.contains("RegisterKeyMappingsEvent"));
        assertFalse(mod.contains("AimbientKeyMappings"));
        assertTrue(keys.contains("package com.kerkfleet.aimbientmusic.client.input;"));
        assertTrue(events.contains("AimbientKeyMappings.TOGGLE.consumeClick()"));
        assertTrue(events.contains("AimbientKeyMappings.FLAG_SKIP.consumeClick()"));
    }

    private static void assertMapping(KeyMapping mapping, String name, int defaultKey) {
        assertEquals(name, mapping.getName());
        assertEquals(AimbientKeyMappings.CATEGORY, mapping.getCategory());
        assertEquals(defaultKey, mapping.getDefaultKey().getValue());
        assertEquals(InputConstants.Type.KEYSYM, mapping.getDefaultKey().getType());
    }

    private static String langValue(String key) throws Exception {
        String json = Files.readString(LANG);
        Matcher matcher = Pattern.compile("\"" + Pattern.quote(key) + "\": \"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find(), "missing lang key " + key);
        return matcher.group(1);
    }
}
