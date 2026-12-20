package architecturefixtures;

import com.kerkfleet.aimbientmusic.client.shell.ClientStartup;

/**
 * Fixture that depends on the client package from outside client-gated code.
 */
public final class UngatedClientPackageDependency {

    private UngatedClientPackageDependency() {
    }

    public static boolean startsOnClient() {
        return ClientStartup.shouldStartClientPipeline(true);
    }
}
