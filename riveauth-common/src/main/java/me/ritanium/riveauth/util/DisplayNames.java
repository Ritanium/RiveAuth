package me.ritanium.riveauth.util;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Builds the {@code {displayname}} value: rank prefix, then the visible name.
 * Prefix templates may contain MiniMessage or legacy {@code &} codes. The name is escaped.
 */
public final class DisplayNames {
    private static final Pattern LEGACY = Pattern.compile("(?i)&([0-9a-fk-or])");
    private static final List<String> FORMAT = List.of(
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red",
            "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red",
            "light_purple", "yellow", "white", "obfuscated", "bold", "strikethrough",
            "underlined", "italic", "reset"
    );

    private DisplayNames() {
    }

    public static String format(String prefix, String name) {
        String safeName = Placeholders.escape(name == null ? "" : name);
        if (prefix == null || prefix.isBlank()) {
            return safeName;
        }
        String markup = markup(prefix.stripTrailing());
        if (markup.isEmpty()) {
            return safeName;
        }
        if (!markup.endsWith(" ")) {
            markup = markup + " ";
        }
        return markup + safeName;
    }

    public static String fallback(String username) {
        return format("", username);
    }

    static String markup(String source) {
        if (source == null || source.isEmpty()) {
            return "";
        }
        return LEGACY.matcher(source).replaceAll(match -> {
            int index = "0123456789abcdefklmnor".indexOf(Character.toLowerCase(match.group(1).charAt(0)));
            return (index < 16 ? "<reset>" : "") + "<" + FORMAT.get(index) + ">";
        });
    }
}
