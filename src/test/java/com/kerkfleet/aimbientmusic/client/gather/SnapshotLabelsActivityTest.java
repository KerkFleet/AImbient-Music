package com.kerkfleet.aimbientmusic.client.gather;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Method;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ordered activity labels: first true rule wins.
 */
class SnapshotLabelsActivityTest {

    @Test
    @DisplayName("Each ordered rule returns its label when it is the first true condition")
    void eachOrderedRuleWinsAlone() {
        for (Case row : orderedRules()) {
            assertEquals(row.expected, label(row), row.name);
        }
    }

    @Test
    @DisplayName("Vehicle types map to minecart, horse, strider, pig, or riding")
    void vehicleTypesMapToSplitMountLabels() {
        assertEquals("minecart", SnapshotLabels.vehicleActivity("minecraft:minecart"));
        assertEquals("minecart", SnapshotLabels.vehicleActivity("minecraft:chest_minecart"));
        assertEquals("minecart", SnapshotLabels.vehicleActivity("minecraft:furnace_minecart"));
        assertEquals("minecart", SnapshotLabels.vehicleActivity("minecraft:hopper_minecart"));
        assertEquals("minecart", SnapshotLabels.vehicleActivity("minecraft:tnt_minecart"));
        assertEquals("horse", SnapshotLabels.vehicleActivity("minecraft:horse"));
        assertEquals("horse", SnapshotLabels.vehicleActivity("minecraft:donkey"));
        assertEquals("horse", SnapshotLabels.vehicleActivity("minecraft:mule"));
        assertEquals("horse", SnapshotLabels.vehicleActivity("minecraft:camel"));
        assertEquals("horse", SnapshotLabels.vehicleActivity("minecraft:llama"));
        assertEquals("strider", SnapshotLabels.vehicleActivity("minecraft:strider"));
        assertEquals("pig", SnapshotLabels.vehicleActivity("minecraft:pig"));
        assertEquals("riding", SnapshotLabels.vehicleActivity("minecraft:skeleton_horse"));
        assertEquals("riding", SnapshotLabels.vehicleActivity("examplemod:airship"));
        assertEquals("riding", SnapshotLabels.vehicleActivity(""));
        assertEquals("sailing", SnapshotLabels.activity(
                false, false, true, "riding", false, false, false, false, false, false, false, 0.0));
        assertEquals("sailing", SnapshotLabels.activity(
                false, false, true, "", false, false, false, false, false, false, false, 0.0));
    }

    @Test
    @DisplayName("Boats stay sailing even when a vehicle label is also present")
    void boatsStaySailing() {
        assertEquals("sailing", SnapshotLabels.activity(
                false, false, true, SnapshotLabels.vehicleActivity("minecraft:boat"),
                true, true, true, true, true, true, true, 1.0));
        assertEquals("sailing", SnapshotLabels.activity(
                false, false, true, SnapshotLabels.vehicleActivity("minecraft:chest_boat"),
                false, false, false, false, false, false, false, 0.0));
    }

    @Test
    @DisplayName("Priority is transport, then swim, fish, sleep, sneak, build, mine, explore, idle")
    void precedenceFollowsTheOrderedTable() {
        assertEquals("gliding", activity(true, true, true, "horse", true, true, true, true, true, true));
        assertEquals("flying", activity(false, true, true, "horse", true, true, true, true, true, true));
        assertEquals("sailing", activity(false, false, true, "horse", true, true, true, true, true, true));
        assertEquals("minecart", activity(false, false, false, "minecart", true, true, true, true, true, true));
        assertEquals("horse", activity(false, false, false, "horse", true, true, true, true, true, true));
        assertEquals("strider", activity(false, false, false, "strider", true, true, true, true, true, true));
        assertEquals("pig", activity(false, false, false, "pig", true, true, true, true, true, true));
        assertEquals("riding", activity(false, false, false, "riding", true, true, true, true, true, true));
        assertEquals("swimming", activity(false, false, false, "", true, true, true, true, true, true));
        assertEquals("fishing", activity(false, false, false, "", false, true, true, true, true, true));
        assertEquals("sleeping", activity(false, false, false, "", false, false, true, true, true, true));
        assertEquals("sneaking", activity(false, false, false, "", false, false, false, true, true, true));
        assertEquals("building", activity(false, false, false, "", false, false, false, false, true, true));
        assertEquals("mining", activity(false, false, false, "", false, false, false, false, false, true));
        assertEquals("exploring", SnapshotLabels.activity(
                false, false, false, "", false, false, false, false, false, false, true, 0.0));
        assertEquals("exploring", SnapshotLabels.activity(
                false, false, false, "", false, false, false, false, false, false, false, 0.02));
        assertEquals("idle", SnapshotLabels.activity(
                false, false, false, "", false, false, false, false, false, false, false, 0.01));
        assertEquals("idle", SnapshotLabels.activity(
                false, false, false, "", false, false, false, false, false, false, false, 0.0));
    }

    @Test
    @DisplayName("Sustained sneaking beats building, mining, exploring, and idle")
    void sustainedSneakingBeatsLowerLabels() {
        assertEquals("sneaking", activity(false, false, false, "", false, false, false, true, true, true));
        assertEquals("sneaking", SnapshotLabels.activity(
                false, false, false, "", false, false, false, true, false, false, true, 1.0));
        assertEquals("sneaking", activity(false, false, false, "", false, false, false, true, false, false));
    }

    @Test
    @DisplayName("Sustained sneaking loses to riding, fishing, and sleeping")
    void sustainedSneakingLosesToRidingFishingAndSleeping() {
        assertEquals("riding", activity(false, false, false, "riding", false, false, false, true, true, true));
        assertEquals("horse", activity(false, false, false, "horse", false, false, false, true, false, false));
        assertEquals("fishing", activity(false, false, false, "", false, true, false, true, true, true));
        assertEquals("sleeping", activity(false, false, false, "", false, false, true, true, true, true));
    }

    @Test
    @DisplayName("Held pickaxe, blocks, or a fishing rod without a cast bobber are not activity inputs")
    void heldItemsAreNotActivityInputs() throws Exception {
        Method activity = SnapshotLabels.class.getMethod(
                "activity",
                boolean.class,
                boolean.class,
                boolean.class,
                String.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                double.class);
        int stringParams = 0;
        for (Class<?> parameter : activity.getParameterTypes()) {
            if (parameter == String.class) {
                stringParams++;
            }
        }
        assertEquals(1, stringParams, "only the vehicle label may be a string input");
        assertEquals("idle", SnapshotLabels.activity(
                false, false, false, false, false, false, false, false, 0.0));
        assertEquals("exploring", SnapshotLabels.activity(
                false, false, false, false, false, false, false, true, 0.0));
        assertFalse(SnapshotLabels.CANONICAL_ACTIVITIES.contains("combat"));
    }

    private static String activity(
            boolean elytraFlying,
            boolean flying,
            boolean sailing,
            String vehicleLabel,
            boolean swimming,
            boolean fishing,
            boolean sleeping,
            boolean sneaking,
            boolean building,
            boolean mining) {
        return SnapshotLabels.activity(
                elytraFlying,
                flying,
                sailing,
                vehicleLabel,
                swimming,
                fishing,
                sleeping,
                sneaking,
                building,
                mining,
                true,
                1.0);
    }

    private static List<Case> orderedRules() {
        return List.of(
                new Case("gliding", true, false, false, "", false, false, false, false, false, false, false, 0.0,
                        "gliding"),
                new Case("flying", false, true, false, "", false, false, false, false, false, false, false, 0.0,
                        "flying"),
                new Case("sailing", false, false, true, "riding", false, false, false, false, false, false, false,
                        0.0, "sailing"),
                new Case("minecart", false, false, false, "minecart", false, false, false, false, false, false,
                        false, 0.0, "minecart"),
                new Case("horse", false, false, false, "horse", false, false, false, false, false, false, false,
                        0.0, "horse"),
                new Case("riding", false, false, false, "riding", false, false, false, false, false, false, false,
                        0.0, "riding"),
                new Case("swimming", false, false, false, "", true, false, false, false, false, false, false, 0.0,
                        "swimming"),
                new Case("fishing", false, false, false, "", false, true, false, false, false, false, false, 0.0,
                        "fishing"),
                new Case("sleeping", false, false, false, "", false, false, true, false, false, false, false, 0.0,
                        "sleeping"),
                new Case("sneaking", false, false, false, "", false, false, false, true, false, false, false, 0.0,
                        "sneaking"),
                new Case("building", false, false, false, "", false, false, false, false, true, false, false, 0.0,
                        "building"),
                new Case("mining", false, false, false, "", false, false, false, false, false, true, false, 0.0,
                        "mining"),
                new Case("exploring sprint", false, false, false, "", false, false, false, false, false, false,
                        true, 0.0, "exploring"),
                new Case("exploring speed", false, false, false, "", false, false, false, false, false, false,
                        false, 0.02, "exploring"),
                new Case("idle", false, false, false, "", false, false, false, false, false, false, false, 0.0,
                        "idle"));
    }

    private static String label(Case row) {
        return SnapshotLabels.activity(
                row.elytraFlying,
                row.flying,
                row.sailing,
                row.vehicleLabel,
                row.swimming,
                row.fishing,
                row.sleeping,
                row.sneaking,
                row.building,
                row.mining,
                row.sprinting,
                row.movementSpeed);
    }

    private record Case(
            String name,
            boolean elytraFlying,
            boolean flying,
            boolean sailing,
            String vehicleLabel,
            boolean swimming,
            boolean fishing,
            boolean sleeping,
            boolean sneaking,
            boolean building,
            boolean mining,
            boolean sprinting,
            double movementSpeed,
            String expected) {
    }
}
