package com.kerkfleet.aimbientmusic.remote.hosted;

import java.util.LinkedHashMap;
import java.util.Map;

import com.kerkfleet.aimbientmusic.contract.v1.ContractJson;
import com.kerkfleet.aimbientmusic.domain.AsciiText;

/**
 * Parses hosted device-flow start and poll JSON. Unknown fields are ignored.
 */
final class DeviceFlowJson {

    private DeviceFlowJson() {
    }

    static DeviceFlowStart parseStart(String json) {
        Map<String, Object> body = parseObject(json);
        String deviceCode = requiredString(body, "device_code");
        String userCode = requiredString(body, "user_code");
        String verificationUri = requiredString(body, "verification_uri");
        String verificationUriComplete = requiredString(body, "verification_uri_complete");
        int interval = requiredPositiveInt(body, "interval");
        int expiresIn = requiredPositiveInt(body, "expires_in");
        return new DeviceFlowStart(
                deviceCode, userCode, verificationUri, verificationUriComplete, interval, expiresIn);
    }

    static DeviceFlowPoll parsePoll(String json) {
        Map<String, Object> body = parseObject(json);
        String statusText = requiredString(body, "status");
        DeviceFlowPoll.Status status = parseStatus(statusText);
        String token = null;
        Integer interval = null;
        if (status == DeviceFlowPoll.Status.APPROVED) {
            token = requiredString(body, "token");
        }
        if (status == DeviceFlowPoll.Status.SLOW_DOWN && body.containsKey("interval")
                && body.get("interval") != null) {
            interval = Integer.valueOf(requiredPositiveInt(body, "interval"));
        }
        return new DeviceFlowPoll(status, token, interval);
    }

    static String pollRequestBody(String deviceCode) {
        return "{\"device_code\":" + quote(deviceCode) + "}";
    }

    private static DeviceFlowPoll.Status parseStatus(String statusText) {
        String folded = AsciiText.lower(statusText);
        return switch (folded) {
            case "authorization_pending" -> DeviceFlowPoll.Status.AUTHORIZATION_PENDING;
            case "slow_down" -> DeviceFlowPoll.Status.SLOW_DOWN;
            case "expired" -> DeviceFlowPoll.Status.EXPIRED;
            case "denied" -> DeviceFlowPoll.Status.DENIED;
            case "approved" -> DeviceFlowPoll.Status.APPROVED;
            default -> throw new IllegalArgumentException("Unknown poll status");
        };
    }

    private static Map<String, Object> parseObject(String json) {
        Object parsed;
        try {
            parsed = ContractJson.parse(json);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Device-flow body was not JSON", ex);
        }
        if (!(parsed instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("Device-flow body was not a JSON object");
        }
        LinkedHashMap<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return copy;
    }

    private static String requiredString(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new IllegalArgumentException("Device-flow field was missing or invalid");
        }
        return text;
    }

    private static int requiredPositiveInt(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException("Device-flow field was missing or invalid");
        }
        if (number instanceof Double || number instanceof Float) {
            double fractional = number.doubleValue();
            if (fractional != Math.rint(fractional)) {
                throw new IllegalArgumentException("Device-flow field was missing or invalid");
            }
        }
        long parsed = number.longValue();
        if (parsed < 1L || parsed > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Device-flow field was below 1");
        }
        return (int) parsed;
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2);
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", Integer.valueOf(ch)));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        out.append('"');
        return out.toString();
    }
}
