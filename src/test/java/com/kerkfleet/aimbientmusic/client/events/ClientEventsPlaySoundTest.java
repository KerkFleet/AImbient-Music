package com.kerkfleet.aimbientmusic.client.events;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.modpack.YieldPreference;
import com.kerkfleet.aimbientmusic.client.shell.ClientMusicShell;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.client.event.sound.PlaySoundEvent;

/**
 * Live {@code PlaySoundEvent} cancel must consult shell ownership and the
 * suppression policy. A handler that cancelled every sound, or cancelled
 * without ownership, fails these checks.
 */
class ClientEventsPlaySoundTest {

    @BeforeEach
    void installIdleShell() {
        ClientMusicShell.install(new ClientMusicShell(modId -> false, new YieldPreference()));
    }

    @AfterEach
    void releaseShell() {
        ClientMusicShell.get().releaseClaimWithoutStopping();
    }

    @Test
    @DisplayName("Owned vanilla music on MUSIC is cancelled through the live handler")
    void ownedVanillaMusicIsCancelled() {
        ownMusic();
        PlaySoundEvent event = playEvent("minecraft", "music.game", SoundSource.MUSIC);

        ClientEvents.onPlaySound(event);

        verify(event).setSound(null);
    }

    @Test
    @DisplayName("Vanilla music is not cancelled when AImbient does not own music")
    void unownedVanillaMusicPasses() {
        PlaySoundEvent event = playEvent("minecraft", "music.game", SoundSource.MUSIC);

        ClientEvents.onPlaySound(event);

        verify(event, never()).setSound(null);
    }

    @Test
    @DisplayName("Owned discs, note blocks, other sources, and other mods pass the live handler")
    void ownedNonVanillaMusicPasses() {
        ownMusic();

        PlaySoundEvent disc = playEvent("minecraft", "music_disc.cat", SoundSource.MUSIC);
        PlaySoundEvent discRecords = playEvent("minecraft", "music_disc.cat", SoundSource.RECORDS);
        PlaySoundEvent note = playEvent("minecraft", "block.note_block.harp", SoundSource.RECORDS);
        PlaySoundEvent otherMod = playEvent("musicmod", "theme", SoundSource.MUSIC);
        PlaySoundEvent recordsSource = playEvent("minecraft", "music.game", SoundSource.RECORDS);

        ClientEvents.onPlaySound(disc);
        ClientEvents.onPlaySound(discRecords);
        ClientEvents.onPlaySound(note);
        ClientEvents.onPlaySound(otherMod);
        ClientEvents.onPlaySound(recordsSource);

        verify(disc, never()).setSound(null);
        verify(discRecords, never()).setSound(null);
        verify(note, never()).setSound(null);
        verify(otherMod, never()).setSound(null);
        verify(recordsSource, never()).setSound(null);
    }

    private static void ownMusic() {
        ClientMusicShell.get().acceptClientTick(true, true, 20L, true, true, () -> {
        }, () -> {
        });
    }

    private static PlaySoundEvent playEvent(String namespace, String path, SoundSource source) {
        SoundInstance sound = mock(SoundInstance.class);
        when(sound.getLocation()).thenReturn(ResourceLocation.fromNamespaceAndPath(namespace, path));
        when(sound.getSource()).thenReturn(source);
        PlaySoundEvent event = mock(PlaySoundEvent.class);
        when(event.getSound()).thenReturn(sound);
        return event;
    }
}
