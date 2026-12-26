package com.kerkfleet.aimbientmusic.contract.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.kerkfleet.aimbientmusic.client.gather.SnapshotLabels;

/**
 * Client activity labels match the shared contracts list.
 */
class ActivityLabelsContractTest {

    private static final Path ACTIVITY_LABELS = Path.of("contracts/v1/activity-labels.json");
    private static final String SHARED_SHA256 =
            "cab47b00f75c0c59759bc71a6821938add3c44fab41a7d94ddffb3615bd4241f";

    @Test
    @DisplayName("contracts/v1/activity-labels.json is present and matches the shared hash")
    void activityLabelsFileMatchesSharedHash() throws Exception {
        assertTrue(Files.isRegularFile(ACTIVITY_LABELS), "missing activity-labels.json");
        byte[] bytes = Files.readAllBytes(ACTIVITY_LABELS);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        assertEquals(SHARED_SHA256, hash);
        Map<String, Object> table = ContractJson.asObject(
                ContractJson.parse(Files.readString(ACTIVITY_LABELS, StandardCharsets.UTF_8)));
        assertEquals(1L, table.get("schema_version"));
    }

    @Test
    @DisplayName("Client activity set matches activity-labels.json and omits combat")
    void clientSetMatchesActivityLabelsFile() throws Exception {
        Map<String, Object> table = ContractJson.asObject(
                ContractJson.parse(Files.readString(ACTIVITY_LABELS, StandardCharsets.UTF_8)));
        List<String> fileLabels = ContractJson.asArray(table.get("labels")).stream()
                .map(String::valueOf)
                .toList();
        assertEquals(SnapshotLabels.CANONICAL_ACTIVITIES, fileLabels);
        assertFalse(fileLabels.contains("combat"));
        assertEquals("minecart", SnapshotLabels.vehicleActivity("minecraft:minecart"));
        assertEquals("horse", SnapshotLabels.vehicleActivity("minecraft:horse"));
        assertEquals("strider", SnapshotLabels.vehicleActivity("minecraft:strider"));
        assertEquals("pig", SnapshotLabels.vehicleActivity("minecraft:pig"));
        assertEquals("sailing", SnapshotLabels.activity(
                false, false, true, "", false, false, false, false, false, false, false, 0.0));
        assertEquals("sneaking", SnapshotLabels.activity(
                false, false, false, "", false, false, false, true, false, false, false, 0.0));
        assertEquals("building", SnapshotLabels.activity(
                false, false, false, "", false, false, false, false, true, false, false, 0.0));
        assertEquals("mining", SnapshotLabels.activity(
                false, false, false, "", false, false, false, false, false, true, false, 0.0));
    }
}
