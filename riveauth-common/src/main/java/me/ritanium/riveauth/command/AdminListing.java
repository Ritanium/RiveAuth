package me.ritanium.riveauth.command;

import me.ritanium.riveauth.config.Messages;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Builds one admin listing message from a header, each line, and a footer.
 */
public final class AdminListing {
    private AdminListing() {
    }

    public static <T> List<String> lines(
            Messages messages,
            String headerKey,
            String lineKey,
            String footerKey,
            Map<String, String> headerValues,
            List<T> items,
            Function<T, Map<String, String>> lineValues
    ) {
        List<String> lines = new ArrayList<>();
        lines.addAll(resolvedOrEmpty(messages, headerKey, headerValues));
        if (items != null) {
            for (T item : items) {
                Map<String, String> values = lineValues == null ? headerValues : lineValues.apply(item);
                lines.addAll(resolvedOrEmpty(messages, lineKey, values));
            }
        }
        lines.addAll(resolvedOrEmpty(messages, footerKey, headerValues));
        return lines;
    }

    private static List<String> resolvedOrEmpty(Messages messages, String key, Map<String, String> values) {
        if (messages == null || key == null || key.isBlank()) {
            return List.of();
        }
        return messages.resolvedLines(key, values == null ? Map.of() : values);
    }
}
