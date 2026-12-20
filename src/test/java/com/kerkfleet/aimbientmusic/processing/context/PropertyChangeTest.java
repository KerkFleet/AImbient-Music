package com.kerkfleet.aimbientmusic.processing.context;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tests for PropertyChange class.
 * 
 * This test ensures that PropertyChange correctly captures and provides
 * access to property change information for context comparison.
 * 
 * @author KerkFleet
 */
class PropertyChangeTest {

    @Test
    @DisplayName("Should create property change with all parameters")
    void shouldCreatePropertyChangeWithAllParameters() {
        String propertyName = "biome";
        String oldValue = "forest";
        String newValue = "desert";
        IContextComparator.ChangeMagnitude magnitude = IContextComparator.ChangeMagnitude.MAJOR;
        boolean isTriggerWorthy = true;
        String description = "Biome changed from forest to desert";

        PropertyChange change = new PropertyChange(propertyName, oldValue, newValue, magnitude, isTriggerWorthy,
                description);

        assertEquals(propertyName, change.getPropertyName());
        assertTrue(change.getOldValue().isPresent());
        assertEquals(oldValue, change.getOldValue().get());
        assertTrue(change.getNewValue().isPresent());
        assertEquals(newValue, change.getNewValue().get());
        assertEquals(magnitude, change.getMagnitude());
        assertTrue(change.isTriggerWorthy());
        assertTrue(change.getDescription().isPresent());
        assertEquals(description, change.getDescription().get());
    }

    @Test
    @DisplayName("Should create property change with default description")
    void shouldCreatePropertyChangeWithDefaultDescription() {
        String propertyName = "health";
        Integer oldValue = 100;
        Integer newValue = 25;
        IContextComparator.ChangeMagnitude magnitude = IContextComparator.ChangeMagnitude.CRITICAL;
        boolean isTriggerWorthy = true;

        PropertyChange change = new PropertyChange(propertyName, oldValue, newValue, magnitude, isTriggerWorthy);

        assertEquals(propertyName, change.getPropertyName());
        assertTrue(change.getOldValue().isPresent());
        assertEquals(oldValue, change.getOldValue().get());
        assertTrue(change.getNewValue().isPresent());
        assertEquals(newValue, change.getNewValue().get());
        assertEquals(magnitude, change.getMagnitude());
        assertTrue(change.isTriggerWorthy());
        assertTrue(change.getDescription().isPresent());
        assertTrue(change.getDescription().get().contains("health"));
        assertTrue(change.getDescription().get().contains("100"));
        assertTrue(change.getDescription().get().contains("25"));
    }

    @Test
    @DisplayName("Should detect property addition")
    void shouldDetectPropertyAddition() {
        PropertyChange change = new PropertyChange("newProperty", null, "newValue",
                IContextComparator.ChangeMagnitude.MINOR, false);

        assertTrue(change.isAddition());
        assertFalse(change.isRemoval());
        assertFalse(change.isModification());
        assertEquals(PropertyChange.ChangeType.ADDITION, change.getChangeType());

        assertFalse(change.getOldValue().isPresent());
        assertTrue(change.getNewValue().isPresent());
        assertEquals("newValue", change.getNewValue().get());
    }

    @Test
    @DisplayName("Should detect property removal")
    void shouldDetectPropertyRemoval() {
        PropertyChange change = new PropertyChange("removedProperty", "oldValue", null,
                IContextComparator.ChangeMagnitude.MODERATE, true);

        assertFalse(change.isAddition());
        assertTrue(change.isRemoval());
        assertFalse(change.isModification());
        assertEquals(PropertyChange.ChangeType.REMOVAL, change.getChangeType());

        assertTrue(change.getOldValue().isPresent());
        assertEquals("oldValue", change.getOldValue().get());
        assertFalse(change.getNewValue().isPresent());
    }

    @Test
    @DisplayName("Should detect property modification")
    void shouldDetectPropertyModification() {
        PropertyChange change = new PropertyChange("modifiedProperty", "oldValue", "newValue",
                IContextComparator.ChangeMagnitude.MAJOR, true);

        assertFalse(change.isAddition());
        assertFalse(change.isRemoval());
        assertTrue(change.isModification());
        assertEquals(PropertyChange.ChangeType.MODIFICATION, change.getChangeType());

        assertTrue(change.getOldValue().isPresent());
        assertEquals("oldValue", change.getOldValue().get());
        assertTrue(change.getNewValue().isPresent());
        assertEquals("newValue", change.getNewValue().get());
    }

    @Test
    @DisplayName("Should handle different value types")
    void shouldHandleDifferentValueTypes() {
        PropertyChange stringChange = new PropertyChange("stringProp", "old", "new",
                IContextComparator.ChangeMagnitude.MINOR, false);
        PropertyChange intChange = new PropertyChange("intProp", 10, 20,
                IContextComparator.ChangeMagnitude.MODERATE, false);
        PropertyChange boolChange = new PropertyChange("boolProp", false, true,
                IContextComparator.ChangeMagnitude.MAJOR, true);

        assertEquals("old", stringChange.getOldValue().get());
        assertEquals("new", stringChange.getNewValue().get());

        assertEquals(10, intChange.getOldValue().get());
        assertEquals(20, intChange.getNewValue().get());

        assertEquals(false, boolChange.getOldValue().get());
        assertEquals(true, boolChange.getNewValue().get());
    }

    @Test
    @DisplayName("Should generate proper summary for different change types")
    void shouldGenerateProperSummaryForDifferentChangeTypes() {
        PropertyChange addition = new PropertyChange("newProp", null, "value",
                IContextComparator.ChangeMagnitude.MINOR, false);
        String additionSummary = addition.getSummary();
        assertTrue(additionSummary.contains("newProp"));
        assertTrue(additionSummary.contains("added"));
        assertTrue(additionSummary.contains("value"));
        assertTrue(additionSummary.contains("MINOR"));

        PropertyChange removal = new PropertyChange("removedProp", "value", null,
                IContextComparator.ChangeMagnitude.MODERATE, false);
        String removalSummary = removal.getSummary();
        assertTrue(removalSummary.contains("removedProp"));
        assertTrue(removalSummary.contains("removed"));
        assertTrue(removalSummary.contains("value"));
        assertTrue(removalSummary.contains("MODERATE"));

        PropertyChange modification = new PropertyChange("modProp", "old", "new",
                IContextComparator.ChangeMagnitude.MAJOR, true);
        String modificationSummary = modification.getSummary();
        assertTrue(modificationSummary.contains("modProp"));
        assertTrue(modificationSummary.contains("old"));
        assertTrue(modificationSummary.contains("new"));
        assertTrue(modificationSummary.contains("MAJOR"));
        assertTrue(modificationSummary.contains("*trigger*"));
    }

    @Test
    @DisplayName("Should generate default descriptions for different change types")
    void shouldGenerateDefaultDescriptionsForDifferentChangeTypes() {
        PropertyChange addition = new PropertyChange("newProp", null, "value",
                IContextComparator.ChangeMagnitude.MINOR, false);
        String additionDesc = addition.getDescription().get();
        assertTrue(additionDesc.contains("newProp"));
        assertTrue(additionDesc.contains("added"));
        assertTrue(additionDesc.contains("value"));

        PropertyChange removal = new PropertyChange("removedProp", "value", null,
                IContextComparator.ChangeMagnitude.MODERATE, false);
        String removalDesc = removal.getDescription().get();
        assertTrue(removalDesc.contains("removedProp"));
        assertTrue(removalDesc.contains("removed"));
        assertTrue(removalDesc.contains("value"));

        PropertyChange modification = new PropertyChange("modProp", "old", "new",
                IContextComparator.ChangeMagnitude.MAJOR, true);
        String modificationDesc = modification.getDescription().get();
        assertTrue(modificationDesc.contains("modProp"));
        assertTrue(modificationDesc.contains("changed"));
        assertTrue(modificationDesc.contains("old"));
        assertTrue(modificationDesc.contains("new"));
    }

    @Test
    @DisplayName("Should require non-null property name")
    void shouldRequireNonNullPropertyName() {
        assertThrows(NullPointerException.class, () -> {
            new PropertyChange(null, "old", "new", IContextComparator.ChangeMagnitude.MINOR, false);
        });
    }

    @Test
    @DisplayName("Should require non-null magnitude")
    void shouldRequireNonNullMagnitude() {
        assertThrows(NullPointerException.class, () -> {
            new PropertyChange("prop", "old", "new", null, false);
        });
    }

    @Test
    @DisplayName("Should implement equals and hashCode correctly")
    void shouldImplementEqualsAndHashCodeCorrectly() {
        PropertyChange change1 = new PropertyChange("prop", "old", "new",
                IContextComparator.ChangeMagnitude.MAJOR, true, "desc");
        PropertyChange change2 = new PropertyChange("prop", "old", "new",
                IContextComparator.ChangeMagnitude.MAJOR, true, "desc");
        PropertyChange change3 = new PropertyChange("prop", "old", "different",
                IContextComparator.ChangeMagnitude.MAJOR, true, "desc");

        assertEquals(change1, change2);
        assertEquals(change1.hashCode(), change2.hashCode());

        assertNotEquals(change1, change3);
        assertNotEquals(change1.hashCode(), change3.hashCode());

        assertNotEquals(change1, null);
        assertNotEquals(change1, "not a property change");
    }

    @Test
    @DisplayName("Should have proper toString implementation")
    void shouldHaveProperToStringImplementation() {
        PropertyChange change = new PropertyChange("testProp", "oldVal", "newVal",
                IContextComparator.ChangeMagnitude.MODERATE, true, "test description");

        String toString = change.toString();

        assertNotNull(toString);
        assertTrue(toString.contains("PropertyChange"));
        assertTrue(toString.contains("testProp"));
        assertTrue(toString.contains("oldVal"));
        assertTrue(toString.contains("newVal"));
        assertTrue(toString.contains("MODERATE"));
        assertTrue(toString.contains("true"));
        assertTrue(toString.contains("test description"));
    }

    @Test
    @DisplayName("Should handle all change magnitude types")
    void shouldHandleAllChangeMagnitudeTypes() {
        for (IContextComparator.ChangeMagnitude magnitude : IContextComparator.ChangeMagnitude.values()) {
            PropertyChange change = new PropertyChange("prop", "old", "new", magnitude, false);
            assertEquals(magnitude, change.getMagnitude());
            assertTrue(change.getSummary().contains(magnitude.toString()));
        }
    }
}