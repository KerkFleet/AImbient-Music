<!-- a3700263-cad4-4422-b97a-f15c883d6920 d2a3fdd2-2cd9-450d-9c17-d0da017a9369 -->
# Fix Debounce Context Update and Store Filtered Changes

## Problem

Currently, when changes are debounced, the context doesn't update. This causes delayed triggers when the player stays in a new state long enough for the debounce window to expire. The context comparison "freezes" and creates artificial triggers later.

## Solution

1. Always update context to current reality (even when debounced)
2. Store filtered PropertyChange map so TriggerDetectionStage knows which changes passed
3. This prevents delayed triggers: if player stays in same state, next comparison shows "no changes"

## Changes Required

### File: `src/main/java/com/kerkfleet/aimbientmusic/processing/stages/DebounceFilterStage.java`

#### Change 1: Update `applyDebouncing()` signature (line 177)

Add `PipelineContext context` parameter and store filtered changes:

```java
private boolean applyDebouncing(ContextComparison comparison, IGameContext newContext, PipelineContext context) {
    long currentTime = System.currentTimeMillis();
    IGameContext previousContext = contextStateManager.getPreviousContext();
    
    // Track which properties passed debouncing
    Map<String, PropertyChange> allowedChanges = new HashMap<>();
    
    for (String propertyName : comparison.getChangedPropertyNames()) {
        boolean allowed = strategyManager.shouldAllowChange(
                propertyName, previousContext, newContext, currentTime);
        
        if (allowed) {
            LOGGER.debug("{} change allowed by debouncing strategy", propertyName);
            comparison.getPropertyChange(propertyName).ifPresent(
                change -> allowedChanges.put(propertyName, change)
            );
        } else {
            LOGGER.debug("{} change debounced by strategy", propertyName);
        }
    }
    
    // Always store filtered changes (even if empty) for consistency
    context.setSharedData(SHARED_DATA_DEBOUNCED_CHANGES, allowedChanges);
    
    return !allowedChanges.isEmpty();
}
```

#### Change 2: Update call site (line 130)

```java
// Old:
boolean shouldContinue = applyDebouncing(comparison, input);

// New:
boolean shouldContinue = applyDebouncing(comparison, input, context);
```

#### Change 3: Move context update BEFORE debounce check (lines 129-156)

Reorder logic so context always updates regardless of debounce result:

```java
// 5. Apply debouncing to each type of change
boolean shouldContinue = applyDebouncing(comparison, input, context);

// 6. ALWAYS update context to current reality (prevents delayed triggers)
contextStateManager.updateContext(input);

long processingTime = System.currentTimeMillis() - startTime;
context.setSharedData(SHARED_DATA_DEBOUNCE_TIME, processingTime);

if (!shouldContinue) {
    // Debounced - stop pipeline (but context already updated)
    LOGGER.debug("Context changes debounced - stopping pipeline");
    
    context.setSharedData(SHARED_DATA_DEBOUNCE_RESULT, "debounced");
    
    context.getEventBus().publish(new PipelineStageCompletedEvent(
            getStageName(), true, "Changes debounced - stopping pipeline", processingTime));
    
    return PipelineResult.stop(input, "Context changes debounced");
}

// 7. Debouncing passed - continue to trigger detection
LOGGER.debug("Debouncing passed - continuing pipeline");
context.setSharedData(SHARED_DATA_DEBOUNCE_RESULT, "passed");

context.getEventBus().publish(new PipelineStageCompletedEvent(
        getStageName(), true, "Debouncing passed", processingTime));

return PipelineResult.continueWith(input, "Debouncing passed");
```

#### Change 4: Update imports if needed

Add `HashMap` import at top if not already present:

```java
import java.util.HashMap;
import java.util.Map;
```

#### Change 5: Update documentation (lines 19-47)

Update the class javadoc to reflect new behavior:

```java
/**
 * Pipeline stage that applies debouncing to context changes to prevent
 * excessive triggering.
 * 
 * This stage is the second step in the main algorithm pipeline and implements
 * Algorithm Lines 2-3: "Check for Triggering Change" debouncing component.
 * 
 * Key Behaviors:
 * - Context ALWAYS updates to current reality (prevents delayed triggers)
 * - Debouncing only controls whether pipeline continues to TriggerDetectionStage
 * - Filtered PropertyChange map stored in shared data for trigger detection
 * - If player stays in same state after debounce, next tick shows "no changes"
 * 
 * ... (rest of existing docs)
 */
```

## Expected Outcome

After changes:

- Context updates on every tick (debounced or not)
- No delayed triggers when player remains in same state
- TriggerDetectionStage receives filtered map of allowed changes
- Clean separation: debouncing controls pipeline flow, not context tracking