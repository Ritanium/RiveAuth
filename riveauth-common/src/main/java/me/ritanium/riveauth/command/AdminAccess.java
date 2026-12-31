package me.ritanium.riveauth.command;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public final class AdminAccess {
    public static final String ADMIN = "riveauth.admin";
    public static final String ADMIN_ALL = "riveauth.admin.*";
    public static final List<String> NODES = List.of(
            ADMIN,
            ADMIN_ALL,
            "riveauth.admin.info",
            "riveauth.admin.register",
            "riveauth.admin.unregister",
            "riveauth.admin.password.reset",
            "riveauth.admin.password.set",
            "riveauth.admin.session",
            "riveauth.admin.premium",
            "riveauth.admin.conflict",
            "riveauth.admin.spawn",
            "riveauth.admin.database",
            "riveauth.admin.reload",
            "riveauth.admin.audit",
            "riveauth.admin.debug"
    );
    public static final List<String> COMMANDS = List.of("riveauth", "ra", "rauth");

    private AdminAccess() {
    }

    public static boolean isAdminCommand(String label) {
        if (label == null || label.isBlank()) {
            return false;
        }
        String normalized = label.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        int colon = normalized.indexOf(':');
        if (colon >= 0) {
            normalized = normalized.substring(colon + 1);
        }
        return COMMANDS.contains(normalized);
    }

    public static boolean canUseAdmin(boolean operator, Predicate<String> hasPermission) {
        if (operator) {
            return true;
        }
        if (hasPermission.test("*")) {
            return true;
        }
        for (String node : NODES) {
            if (hasPermission.test(node)) {
                return true;
            }
        }
        return false;
    }

    public static boolean canUse(boolean operator, Predicate<String> hasPermission, String node) {
        return operator
                || hasPermission.test("*")
                || hasPermission.test(ADMIN)
                || hasPermission.test(ADMIN_ALL)
                || hasPermission.test(node);
    }
}
