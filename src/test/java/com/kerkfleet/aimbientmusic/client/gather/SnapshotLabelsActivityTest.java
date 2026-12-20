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
    @DisplayName("Precedence is gliding > flying > sailing > riding > swimming > fishing > sleeping > exploring > idle")
    void precedenceFollowsTheOrderedTable() {
        assertEquals("gliding", SnapshotLabels.activity(
                true, true, true, true, true, true, true, true, 1.0));
        assertEquals("flying", SnapshotLabels.activity(
                false, true, true, true, true, true, true, true, 1.0));
        assertEquals("sailing", SnapshotLabels.activity(
                false, false, true, true, true, true, true, true, 1.0));
        assertEquals("riding", SnapshotLabels.activity(
                false, false, false, true, true, true, true, true, 1.0));
        assertEquals("swimming", SnapshotLabels.activity(
                false, false, false, false, true, true, true, true, 1.0));
        assertEquals("fishing", SnapshotLabels.activity(
                false, false, false, false, false, true, true, true, 1.0));
        assertEquals("sleeping", SnapshotLabels.activity(
                false, false, false, false, false, false, true, true, 1.0));
        assertEquals("exploring", SnapshotLabels.activity(
                false, false, false, false, false, false, false, true, 0.0));
        assertEquals("exploring", SnapshotLabels.activity(
                false, false, false, false, false, false, false, false, 0.02));
        assertEquals("idle", SnapshotLabels.activity(
                false, false, false, false, false, false, false, false, 0.01));
        assertEquals("idle", SnapshotLabels.activity(
                false, false, false, false, false, false, false, false, 0.0));
    }

    @Test
    @DisplayName("Held pickaxe, blocks, or a fishing rod without a cast bobber are not activity inputs")
    void heldItemsAreNotActivityInputs() throws Exception {
        Method activity = SnapshotLabels.class.getMethod(
                "activity",
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                boolean.class,
                double.class);
        for (Class<?> parameter : activity.getParameterTypes()) {
            assertFalse(parameter == String.class, "activity must not take held item ids");
        }
        assertEquals("idle", SnapshotLabels.activity(
                false, false, false, false, false, false, false, false, 0.0));
        assertEquals("exploring", SnapshotLabels.activity(
                false, false, false, false, false, false, false, true, 0.0));
    }

    private static List<Case> orderedRules() {
        return List.of(
                new Case("gliding", true, false, false, false, false, false, false, false, 0.0, "gliding"),
                new Case("flying", false, true, false, false, false, false, false, false, 0.0, "flying"),
                new Case("sailing", false, false, true, true, false, false, false, false, 0.0, "sailing"),
                new Case("riding", false, false, false, true, false, false, false, false, 0.0, "riding"),
                new Case("swimming", false, false, false, false, true, false, false, false, 0.0, "swimming"),
                new Case("fishing", false, false, false, false, false, true, false, false, 0.0, "fishing"),
                new Case("sleeping", false, false, false, false, false, false, true, false, 0.0, "sleeping"),
                new Case("exploring sprint", false, false, false, false, false, false, false, true, 0.0,
                        "exploring"),
                new Case("exploring speed", false, false, false, false, false, false, false, false, 0.02,
                        "exploring"),
                new Case("idle", false, false, false, false, false, false, false, false, 0.0, "idle"));
    }

    private static String label(Case row) {
        return SnapshotLabels.activity(
                row.elytraFlying,
                row.flying,
                row.sailing,
                row.riding,
                row.swimming,
                row.fishing,
                row.sleeping,
                row.sprinting,
                row.movementSpeed);
    }

    private record Case(
            String name,
            boolean elytraFlying,
            boolean flying,
            boolean sailing,
            boolean riding,
            boolean swimming,
            boolean fishing,
            boolean sleeping,
            boolean sprinting,
            double movementSpeed,
            String expected) {
    }
}
