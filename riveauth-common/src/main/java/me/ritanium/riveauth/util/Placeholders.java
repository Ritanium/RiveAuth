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
            String raw = entry.getValue() == null ? "" : entry.getValue();
            // Prefix and displayname are trusted MiniMessage templates and may contain HEX/gradient tags.
            // Never escape them, or <#RRGGBB> and <color:#RRGGBB> are shown raw.
            // DisplayNames.format already escapes the player name inside displayname.
            String safe = "prefix".equals(entry.getKey()) || "displayname".equals(entry.getKey()) ? raw : escape(raw);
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
