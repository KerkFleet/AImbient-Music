package com.kerkfleet.aimbientmusic.remote.hosted;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Loads device-flow fixtures from {@code src/test/resources/device-flow/}.
 */
final class DeviceFlowTestSupport {

    static final String DEVICE_CODE = "device-code-fixture-value";
    static final String TOKEN = "hosted-device-flow-token-value";
    static final String USER_CODE = "BCDF-GHJK";

    private DeviceFlowTestSupport() {
    }

    static String fixture(String name) throws IOException {
        String path = "/device-flow/" + name;
        try (InputStream in = DeviceFlowTestSupport.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Missing fixture " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static String startBody(String baseUrl) throws IOException {
        return fixture("device-start.valid.json")
                .replace("https://api.aimbientmusic.com/link?code=BCDF-GHJK",
                        baseUrl + "/link?code=BCDF-GHJK")
                .replace("https://api.aimbientmusic.com/link", baseUrl + "/link");
    }

    static DeviceFlowSnapshot await(CompletableFuture<DeviceFlowSnapshot> future) {
        return future.orTimeout(5, TimeUnit.SECONDS).join();
    }
}
