package com.kerkfleet.aimbientmusic.remote.hosted;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Device-flow fixtures live under {@code src/test/resources/device-flow/}.
 * The shared {@code contracts/v1/} tree stays unchanged.
 */
class DeviceFlowFixtureLocationTest {

    @Test
    @DisplayName("Device-flow fixtures live under src/test/resources/device-flow")
    void fixturesLiveInDeviceFlowFolder() throws Exception {
        Path folder = Path.of("src/test/resources/device-flow");
        assertTrue(Files.isDirectory(folder));
        assertTrue(Files.isRegularFile(folder.resolve("device-start.valid.json")));
        assertTrue(Files.isRegularFile(folder.resolve("device-poll.pending.json")));
        assertTrue(Files.isRegularFile(folder.resolve("device-poll.approved.json")));
        try (Stream<Path> files = Files.list(folder)) {
            assertTrue(files.findAny().isPresent());
        }
    }

    @Test
    @DisplayName("contracts/v1 does not contain device-flow fixtures")
    void contractsTreeHasNoDeviceFlowFixtures() throws Exception {
        Path contracts = Path.of("contracts/v1");
        assertTrue(Files.isDirectory(contracts));
        try (Stream<Path> files = Files.walk(contracts)) {
            assertFalse(files.anyMatch(path -> {
                Path name = path.getFileName();
                return name != null && name.toString().contains("device");
            }));
        }
        assertFalse(Files.exists(contracts.resolve("backend")));
    }
}
