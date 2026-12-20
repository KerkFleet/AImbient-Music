package architecturefixtures;

import net.minecraft.client.Minecraft;

/**
 * Fixture that imports a client Minecraft class from outside a client-gated package.
 */
public final class UngatedClientImport {

    private UngatedClientImport() {
    }

    public static Object minecraft() {
        return Minecraft.class;
    }
}
