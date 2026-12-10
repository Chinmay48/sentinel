package com.sentinel.core.security;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class PiiRedactor {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "passwd", "secret", "token", "jwt",
            "authorization", "apikey", "api_key", "creditcard", "cvv", "pin"
    );

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");

    private static final Pattern JWT_PATTERN =
            Pattern.compile("eyJ[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+\\.[a-zA-Z0-9_-]+");

    private static final Pattern ACCOUNT_NUMBER_PATTERN =
            Pattern.compile("\\b\\d{10,16}\\b");

    public Map<String, Object> redactMap(Map<String, Object> rawPayload) {
        if (rawPayload == null || rawPayload.isEmpty()) {
            return new LinkedHashMap<>();
        }

        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rawPayload.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            if (key != null && SENSITIVE_KEYS.contains(key.toLowerCase())) {
                sanitized.put(key, "[REDACTED]");
            } else if (value instanceof String strVal) {
                sanitized.put(key, redactText(strVal));
            } else if (value instanceof Map<?, ?> nestedMap) {
                sanitized.put(key, redactNestedMap(nestedMap));
            } else {
                sanitized.put(key, value);
            }
        }
        return sanitized;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> redactNestedMap(Map<?, ?> nestedMap) {
        Map<String, Object> typedMap = new LinkedHashMap<>();
        nestedMap.forEach((k, v) -> typedMap.put(String.valueOf(k), v));
        return redactMap(typedMap);
    }

    public String redactText(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String result = JWT_PATTERN.matcher(text).replaceAll("[REDACTED_JWT]");
        result = EMAIL_PATTERN.matcher(result).replaceAll("[REDACTED_EMAIL]");
        result = ACCOUNT_NUMBER_PATTERN.matcher(result).replaceAll("[REDACTED_ACCOUNT]");
        return result;
    }
}