package com.kerkfleet.aimbientmusic.remote;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Removes Authorization headers, bearer tokens, API keys, and device codes from text.
 */
public final class SecretRedactor {

    private static final String REDACTED = "[redacted]";

    private SecretRedactor() {
    }

    /**
     * Redacts secrets from a log line, exception message, or status string.
     *
     * @param text input, may be null
     * @return redacted text, or null when {@code text} is null
     */
    public static String redact(String text) {
        return redact(text, List.of());
    }

    /**
     * Redacts known secret values and common credential patterns.
     *
     * @param text    input, may be null
     * @param secrets secret values to strip, may be null
     * @return redacted text, or null when {@code text} is null
     */
    public static String redact(String text, Collection<String> secrets) {
        if (text == null) {
            return null;
        }
        String redacted = text;
        for (String secret : sortedSecrets(secrets)) {
            redacted = redacted.replace(secret, REDACTED);
        }
        redacted = redactPrefixedValue(redacted, "authorization");
        redacted = redactBearer(redacted);
        redacted = redactPrefixedValue(redacted, "x-api-key");
        redacted = redactPrefixedValue(redacted, "api_key");
        redacted = redactPrefixedValue(redacted, "api-key");
        redacted = redactPrefixedValue(redacted, "apikey");
        redacted = redactPrefixedValue(redacted, "hosted_account_token");
        redacted = redactPrefixedValue(redacted, "stability_api_key");
        redacted = redactPrefixedValue(redacted, "llm_api_key");
        redacted = redactPrefixedValue(redacted, "llm-api-key");
        redacted = redactPrefixedValue(redacted, "access_token");
        redacted = redactPrefixedValue(redacted, "device_code");
        redacted = redactPrefixedValue(redacted, "device-code");
        return redacted;
    }

    /**
     * Redacts a throwable message without copying request headers.
     *
     * @param error failure, may be null
     * @return redacted message
     */
    public static String redact(Throwable error) {
        if (error == null) {
            return "";
        }
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            return error.getClass().getSimpleName();
        }
        return redact(message);
    }

    private static String redactBearer(String text) {
        String folded = AsciiText.lower(text);
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            int found = folded.indexOf("bearer ", index);
            if (found < 0) {
                out.append(text, index, text.length());
                break;
            }
            out.append(text, index, found);
            out.append(text, found, found + 7);
            int valueStart = found + 7;
            int valueEnd = valueStart;
            while (valueEnd < text.length() && !Character.isWhitespace(text.charAt(valueEnd))) {
                valueEnd++;
            }
            out.append(REDACTED);
            index = valueEnd;
        }
        return out.toString();
    }

    private static String redactPrefixedValue(String text, String label) {
        String folded = AsciiText.lower(text);
        StringBuilder out = new StringBuilder(text.length());
        int index = 0;
        while (index < text.length()) {
            int found = folded.indexOf(label, index);
            if (found < 0) {
                out.append(text, index, text.length());
                break;
            }
            int afterLabel = found + label.length();
            int cursor = afterLabel;
            if (cursor < text.length() && text.charAt(cursor) == '"') {
                cursor++;
            }
            while (cursor < text.length() && Character.isWhitespace(text.charAt(cursor))) {
                cursor++;
            }
            if (cursor >= text.length() || (text.charAt(cursor) != ':' && text.charAt(cursor) != '=')) {
                out.append(text, index, afterLabel);
                index = afterLabel;
                continue;
            }
            cursor++;
            while (cursor < text.length() && Character.isWhitespace(text.charAt(cursor))) {
                cursor++;
            }
            boolean quoted = cursor < text.length() && text.charAt(cursor) == '"';
            if (quoted) {
                cursor++;
            }
            int valueEnd = cursor;
            if (quoted) {
                while (valueEnd < text.length() && text.charAt(valueEnd) != '"') {
                    if (text.charAt(valueEnd) == '\\' && valueEnd + 1 < text.length()) {
                        valueEnd += 2;
                    } else {
                        valueEnd++;
                    }
                }
            } else {
                while (valueEnd < text.length()
                        && !Character.isWhitespace(text.charAt(valueEnd))
                        && text.charAt(valueEnd) != ','
                        && text.charAt(valueEnd) != ';') {
                    valueEnd++;
                }
            }
            if ("authorization".equals(label) && valueEnd < text.length()
                    && Character.isWhitespace(text.charAt(valueEnd))) {
                int next = valueEnd;
                while (next < text.length() && Character.isWhitespace(text.charAt(next))) {
                    next++;
                }
                int secondEnd = next;
                while (secondEnd < text.length()
                        && !Character.isWhitespace(text.charAt(secondEnd))
                        && text.charAt(secondEnd) != ','
                        && text.charAt(secondEnd) != ';') {
                    secondEnd++;
                }
                valueEnd = secondEnd;
            }
            out.append(text, index, cursor);
            out.append(REDACTED);
            index = valueEnd;
        }
        return out.toString();
    }

    private static List<String> sortedSecrets(Collection<String> secrets) {
        List<String> values = new ArrayList<>();
        if (secrets == null) {
            return values;
        }
        for (String secret : secrets) {
            if (secret != null && secret.length() >= 4) {
                values.add(secret);
            }
        }
        values.sort((left, right) -> Integer.compare(right.length(), left.length()));
        return values;
    }
}
