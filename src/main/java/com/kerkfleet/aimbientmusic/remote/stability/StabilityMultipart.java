package com.kerkfleet.aimbientmusic.remote.stability;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Builds a {@code multipart/form-data} body for Stability text-to-audio.
 */
final class StabilityMultipart {

    private final String boundary;
    private final byte[] body;

    private StabilityMultipart(String boundary, byte[] body) {
        this.boundary = boundary;
        this.body = body;
    }

    static StabilityMultipart of(Map<String, String> fields) {
        String boundary = "aimbient" + UUID.randomUUID().toString().replace("-", "");
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            text.append("--").append(boundary).append("\r\n");
            text.append("Content-Disposition: form-data; name=\"")
                    .append(field.getKey())
                    .append("\"\r\n\r\n");
            text.append(field.getValue() == null ? "" : field.getValue());
            text.append("\r\n");
        }
        text.append("--").append(boundary).append("--\r\n");
        return new StabilityMultipart(boundary, text.toString().getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, String> textToAudioFields(String prompt, int durationSeconds, String model) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("prompt", prompt);
        fields.put("model", model == null || model.isBlank() ? StabilityUris.MODEL_STABLE_AUDIO_3 : model);
        fields.put("duration", Integer.toString(durationSeconds));
        fields.put("output_format", "wav");
        return fields;
    }

    String contentType() {
        return "multipart/form-data; boundary=" + boundary;
    }

    byte[] body() {
        return body.clone();
    }

    String boundary() {
        return boundary;
    }
}
