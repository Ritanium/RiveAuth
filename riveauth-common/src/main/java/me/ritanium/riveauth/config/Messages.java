package me.ritanium.riveauth.config;

import me.ritanium.riveauth.util.Placeholders;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class Messages {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern PINK_OPEN = Pattern.compile("(?i)<pink>");
    private static final Pattern PINK_CLOSE = Pattern.compile("(?i)</pink>");

    private final Map<String, Object> values;
    private final String prefix;

    public Messages(Map<String, Object> root) {
        this.values = flatten(root == null ? Map.of() : root);
        Object rawPrefix = root == null ? null : root.get("prefix");
        this.prefix = rawPrefix == null ? "<gold>RiveAuth</gold>" : String.valueOf(rawPrefix);
    }

    public String prefix() {
        return prefix;
    }

    public Component component(String path, Map<String, String> placeholders) {
        return deserialize(resolved(path, placeholders));
    }

    public static Component deserialize(String input) {
        return MINI.deserialize(miniMessageCompat(input));
    }

    /**
     * MiniMessage uses {@code light_purple} for Minecraft pink. Accept {@code pink}
     * so configured messages can use the colour name players expect.
     */
    static String miniMessageCompat(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        return PINK_CLOSE.matcher(PINK_OPEN.matcher(input).replaceAll("<light_purple>"))
                .replaceAll("</light_purple>");
    }

    public Component kick(String path, Map<String, String> placeholders) {
        List<String> lines = lines(path, placeholders);
        if (lines.isEmpty()) {
            return component(path, placeholders);
        }
        return join(lines);
    }

    public Component join(List<String> lines) {
        Component result = Component.empty();
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                result = result.append(Component.newline());
            }
            result = result.append(deserialize(lines.get(i)));
        }
        return result;
    }

    public boolean usesPlaceholder(String path, String placeholder) {
        if (placeholder == null || placeholder.isBlank()) {
            return false;
        }
        String token = "{" + placeholder + "}";
        Object value = lookup(path);
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (String.valueOf(item).contains(token)) {
                    return true;
                }
            }
            return false;
        }
        return value != null && String.valueOf(value).contains(token);
    }

    public List<String> resolvedLines(String path, Map<String, String> placeholders) {
        List<String> resolved = lines(path, placeholders);
        if (!resolved.isEmpty()) {
            return resolved;
        }
        Object value = lookup(path);
        if (value == null) {
            return List.of();
        }
        return List.of(resolved(path, placeholders));
    }

    public String plain(String path, Map<String, String> placeholders) {
        return PLAIN.serialize(component(path, placeholders));
    }

    public Map<String, String> base(Map<String, String> extra) {
        Map<String, String> values = new HashMap<>();
        values.put("prefix", prefix);
        if (extra != null) {
            extra.forEach((k, v) -> values.put(k, v == null ? "" : v));
        }
        return values;
    }

    private String resolved(String path, Map<String, String> placeholders) {
        Object value = lookup(path);
        String template = value == null ? "<red>Missing message: " + path : String.valueOf(value);
        return Placeholders.apply(template, base(placeholders));
    }

    private List<String> lines(String path, Map<String, String> placeholders) {
        Object value = lookup(path);
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                result.add(Placeholders.apply(String.valueOf(item), base(placeholders)));
            }
        }
        return result;
    }

    private Object lookup(String path) {
        return path == null ? null : values.get(path);
    }

    private static Map<String, Object> flatten(Map<String, Object> root) {
        Map<String, Object> flat = new HashMap<>();
        flatten("", root, flat);
        return flat;
    }

    @SuppressWarnings("unchecked")
    private static void flatten(String prefix, Object value, Map<String, Object> flat) {
        if (value instanceof Map<?, ?> map) {
            if (!prefix.isEmpty()) {
                flat.put(prefix, value);
            }
            map.forEach((key, child) -> {
                String next = prefix.isEmpty() ? String.valueOf(key) : prefix + "." + key;
                flatten(next, child, flat);
            });
            return;
        }
        if (!prefix.isEmpty()) {
            flat.put(prefix, value);
        }
    }
}
