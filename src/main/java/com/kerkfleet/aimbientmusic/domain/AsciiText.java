package com.kerkfleet.aimbientmusic.domain;

/**
 * Locale-independent ASCII case folding for config keys, item ids, and tags.
 *
 * Minecraft identifiers are ASCII. Folding A-Z only avoids Turkish-locale
 * {@code toLowerCase()} / {@code equalsIgnoreCase()} bugs and keeps matching
 * stable across player locales.
 */
public final class AsciiText {

    private AsciiText() {
    }

    /**
     * Lowercases ASCII letters A-Z. Other characters are unchanged.
     *
     * @param value text to fold, or null
     * @return folded text, or null when {@code value} is null
     */
    public static String lower(String value) {
        if (value == null) {
            return null;
        }
        char[] chars = value.toCharArray();
        boolean changed = false;
        for (int i = 0; i < chars.length; i++) {
            char ch = chars[i];
            if (ch >= 'A' && ch <= 'Z') {
                chars[i] = (char) (ch + 32);
                changed = true;
            }
        }
        return changed ? new String(chars) : value;
    }

    /**
     * True when both strings are equal after ASCII case folding.
     *
     * @param left  first string, or null
     * @param right second string, or null
     * @return true when both are null or both fold to the same text
     */
    public static boolean equalsIgnoreCase(String left, String right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return lower(left).equals(lower(right));
    }
}
