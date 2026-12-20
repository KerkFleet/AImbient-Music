package com.kerkfleet.aimbientmusic.client.shell;

/**
 * Client pipeline startup gate. A dedicated server must class-load the mod
 * and must not start the client music pipeline.
 */
public final class ClientStartup {

    private ClientStartup() {
    }

    public static boolean shouldStartClientPipeline(boolean runningOnClient) {
        return runningOnClient;
    }
}
