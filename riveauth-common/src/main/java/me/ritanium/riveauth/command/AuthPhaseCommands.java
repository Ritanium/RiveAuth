package me.ritanium.riveauth.command;

import java.util.Locale;
import java.util.Set;

public final class AuthPhaseCommands {
    private static final Set<String> ALLOWED = Set.of("login", "l", "register", "reg");

    private AuthPhaseCommands() {
    }

    public static String label(String command) {
        if (command == null) {
            return "";
        }
        String trimmed = command.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.isEmpty()) {
            return "";
        }
        String label = trimmed.split("\\s+")[0].toLowerCase(Locale.ROOT);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        return label;
    }

    public static boolean allowedDuringAuth(String command) {
        return ALLOWED.contains(label(command));
    }
}
