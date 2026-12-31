package me.ritanium.riveauth.util;

import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.Map;

public final class Placeholders {
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private Placeholders() {
    }

    public static String apply(String template, Map<String, String> values) {
        if (template == null) {
            return "";
        }
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String safe = escape(entry.getValue());
            result = result.replace("{" + entry.getKey() + "}", safe);
        }
        return result;
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        return MINI.escapeTags(value);
    }
}
