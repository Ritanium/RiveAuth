package me.ritanium.riveauth.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class AuthPhaseCommands {
    private static final Set<String> ALLOWED = Set.of("login", "l", "register", "reg");
    private static final List<String> LOGIN_COMMANDS = List.of("login", "l");
    private static final List<String> REGISTER_COMMANDS = List.of("register", "reg");
    public static final String PLUGIN_NAMESPACE = "riveauth";

    private AuthPhaseCommands() {
    }

    public static String rawLabel(String command) {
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
        return trimmed.split("\\s+")[0].toLowerCase(Locale.ROOT);
    }

    public static String label(String command) {
        String label = rawLabel(command);
        int colon = label.indexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        return label;
    }

    public static boolean allowedDuringAuth(String command) {
        return ALLOWED.contains(label(command));
    }

    public static List<String> tabCompleteDuringAuth(boolean registered) {
        return registered ? LOGIN_COMMANDS : REGISTER_COMMANDS;
    }

    public static boolean namespacedRiveAuth(String command) {
        return rawLabel(command).startsWith(PLUGIN_NAMESPACE + ":");
    }

    /**
     * Commands a player may see in tab completion. During authentication only
     * the un-namespaced login or register commands are visible. After login,
     * every {@code riveauth:} command stays hidden so players use {@code /login}.
     */
    public static boolean visibleToPlayer(String command, boolean authenticated, boolean registered, boolean admin) {
        return visibleToPlayer(command, authenticated, registered, admin, true);
    }

    /**
     * Auth-phase tab completion applies only on the authentication server.
     * Lobby and other gameplay backends keep every non-RiveAuth command.
     * {@code riveauth:} names stay hidden from players on every backend.
     */
    public static boolean visibleToPlayer(
            String command,
            boolean authenticated,
            boolean registered,
            boolean admin,
            boolean authServer
    ) {
        if (command == null || command.isBlank()) {
            return false;
        }
        if (namespacedRiveAuth(command)) {
            return false;
        }
        String raw = rawLabel(command);
        if (authServer && !authenticated) {
            return tabCompleteDuringAuth(registered).contains(raw);
        }
        if (AdminAccess.isAdminCommand(label(command)) && !admin) {
            return false;
        }
        return true;
    }

    public static List<String> filterVisible(
            Iterable<String> commands,
            boolean authenticated,
            boolean registered,
            boolean admin
    ) {
        return filterVisible(commands, authenticated, registered, admin, true);
    }

    public static List<String> filterVisible(
            Iterable<String> commands,
            boolean authenticated,
            boolean registered,
            boolean admin,
            boolean authServer
    ) {
        List<String> visible = new ArrayList<>();
        if (commands == null) {
            return visible;
        }
        for (String command : commands) {
            if (visibleToPlayer(command, authenticated, registered, admin, authServer)) {
                visible.add(command);
            }
        }
        return visible;
    }
}
