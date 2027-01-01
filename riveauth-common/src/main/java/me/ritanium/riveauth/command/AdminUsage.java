package me.ritanium.riveauth.command;

public final class AdminUsage {
    private AdminUsage() {
    }

    public static String alias(String typed) {
        if (typed == null || typed.isBlank()) {
            return "ra";
        }
        String value = typed.startsWith("/") ? typed.substring(1) : typed;
        int colon = value.indexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        return value.isBlank() ? "ra" : value;
    }

    public static String of(String typed, String rest) {
        String suffix = rest == null ? "" : rest.trim();
        if (suffix.startsWith("/")) {
            suffix = suffix.substring(1).trim();
        }
        return suffix.isEmpty() ? "/" + alias(typed) : "/" + alias(typed) + " " + suffix;
    }
}
