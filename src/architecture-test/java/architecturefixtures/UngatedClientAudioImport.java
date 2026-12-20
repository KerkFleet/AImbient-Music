package architecturefixtures;

import net.minecraft.client.sounds.SoundManager;

/**
 * Fixture that imports client-only Minecraft audio from outside a client-gated package.
 */
public final class UngatedClientAudioImport {

    private UngatedClientAudioImport() {
    }

    public static Object soundManager() {
        return SoundManager.class;
    }
}
