package com.kerkfleet.aimbientmusic.client.audio.openal;

/**
 * Fade curves for slot gain. Equal-power is the default; linear is optional.
 *
 * @author KerkFleet
 * @since 1.0.0
 */
public final class CrossfadeCurve {

    /**
     * Named fade shapes.
     */
    public enum Type {
        EQUAL_POWER,
        LINEAR
    }

    private final Type type;

    /**
     * Creates a curve of {@code type}. Null becomes {@link Type#EQUAL_POWER}.
     *
     * @param type fade shape
     */
    public CrossfadeCurve(Type type) {
        this.type = type == null ? Type.EQUAL_POWER : type;
    }

    /**
     * Parses a YAML curve name. Unknown values use equal-power.
     *
     * @param name {@code equal_power} or {@code linear}
     * @return curve type
     */
    public static Type parse(String name) {
        if ("linear".equals(name) || "LINEAR".equals(name)) {
            return Type.LINEAR;
        }
        return Type.EQUAL_POWER;
    }

    /**
     * Incoming-slot gain at normalized time {@code t} in {@code [0, 1]}.
     *
     * @param t fade progress
     * @return gain in {@code [0, 1]}
     */
    public float fadeIn(float t) {
        float clamped = clamp(t);
        if (type == Type.LINEAR) {
            return clamped;
        }
        return (float) Math.sin(clamped * Math.PI * 0.5d);
    }

    /**
     * Outgoing-slot gain at normalized time {@code t} in {@code [0, 1]}.
     *
     * @param t fade progress
     * @return gain in {@code [0, 1]}
     */
    public float fadeOut(float t) {
        float clamped = clamp(t);
        if (type == Type.LINEAR) {
            return 1.0f - clamped;
        }
        return (float) Math.cos(clamped * Math.PI * 0.5d);
    }

    /**
     * Returns the configured curve type.
     *
     * @return curve type
     */
    public Type type() {
        return type;
    }

    private static float clamp(float t) {
        if (t <= 0.0f) {
            return 0.0f;
        }
        if (t >= 1.0f) {
            return 1.0f;
        }
        return t;
    }
}
