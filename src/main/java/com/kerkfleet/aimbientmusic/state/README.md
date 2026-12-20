# 🔄 State Layer

**Purpose**: Manages complex state transitions and prevents conflicts

## 📁 What Belongs Here

### Core State Management
- `MusicState.java` - Hierarchical state enum
- `HierarchicalMusicStateMachine.java` - State machine implementation
- `StateTransitionValidator.java` - Validates transitions
- `StateChangeListener.java` - Handles state change events

## 📊 Required State Hierarchy
```
IDLE {
    MONITORING,           // Watching for context changes
    COOLDOWN_WAITING     // In cooldown period
},
ACTIVE {
    EVALUATING {
        CHECKING_COOLDOWN,
        ROLLING_PROBABILITY,
        SELECTING_TRACK
    },
    PROCESSING {
        GENERATING_TRACK,    // Calling external API
        LOADING_TRACK,       // Loading from disk
        PREPARING_PLAYBACK   // Setting up audio
    },
    PLAYING {
        AUDIO_ACTIVE,        // Music currently playing
        TRANSITIONING        // Fading in/out
    }
}
```

## 🚫 Rules
- MUST prevent invalid state transitions
- MUST publish StateTransitionEvent for all changes
- State machine MUST prevent overlapping operations
- NO business logic - only state management

## 🎯 Implementation Priority
**IMPLEMENT THIRD** - After Foundation and some Processing components
