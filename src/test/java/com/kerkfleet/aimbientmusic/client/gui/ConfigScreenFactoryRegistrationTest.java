package com.kerkfleet.aimbientmusic.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.shell.ClientModLifecycle;

import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.ConfigScreenHandler;

/**
 * Forge Mods → Config opens the status screen and returns to the parent.
 */
class ConfigScreenFactoryRegistrationTest {

    @Test
    @DisplayName("Client-only factory registration returns AimbientStatusScreen with the given parent")
    void factoryReturnsStatusScreenWithParent() throws Exception {
        String lifecycle = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/client/shell/ClientModLifecycle.java"));
        String mod = Files.readString(Path.of(
                "src/main/java/com/kerkfleet/aimbientmusic/AImbientMusic.java"));

        assertTrue(lifecycle.contains("ConfigScreenHandler.ConfigScreenFactory"));
        assertTrue(lifecycle.contains("registerExtensionPoint"));
        assertTrue(lifecycle.contains("new AimbientStatusScreen(parent)"));
        assertTrue(lifecycle.contains("registerConfigScreen()"));
        assertTrue(mod.contains("DistExecutor.unsafeRunWhenOn(Dist.CLIENT"));
        assertTrue(mod.contains("ClientModLifecycle.hook"));
        assertFalse(mod.contains("ConfigScreenHandler"));
        assertFalse(mod.contains("registerConfigScreen"));

        ConfigScreenHandler.ConfigScreenFactory factory = ClientModLifecycle.configScreenFactory();
        assertNotNull(factory);
        assertNotNull(factory.screenFunction());

        Screen parent = mock(Screen.class);
        Screen created = factory.screenFunction().apply(null, parent);
        assertTrue(created instanceof AimbientStatusScreen);
        assertSame(parent, ((AimbientStatusScreen) created).parentScreen());

        Screen keybindStyle = factory.screenFunction().apply(null, null);
        assertTrue(keybindStyle instanceof AimbientStatusScreen);
        assertEquals(null, ((AimbientStatusScreen) keybindStyle).parentScreen());
    }
}
