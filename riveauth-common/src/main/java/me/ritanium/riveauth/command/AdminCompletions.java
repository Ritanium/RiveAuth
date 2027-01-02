package me.ritanium.riveauth.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public final class AdminCompletions {
    public static final List<String> VELOCITY_SUBCOMMANDS = List.of(
            "help", "info", "accounts", "search", "register", "unregister",
            "setpassword", "forcechangepassword", "forcelogout", "lock", "unlock", "block", "unblock", "rename", "deleteaccount",
            "session", "premium", "conflicts", "conflict", "attempts", "clearattempts", "ipinfo", "ipblock",
            "ipunblock", "audit", "stats", "database", "reload", "version", "debug", "confirm", "cancel",
            "setup", "checksetup", "setspawn", "spawn", "delspawn", "setloginspawn", "setregisterspawn",
            "setafterspawn", "setauthserver", "setdefaultserver"
    );
    public static final List<String> PAPER_SUBCOMMANDS = List.of(
            "help", "setup", "setspawn", "spawn", "delspawn", "setloginspawn",
            "setregisterspawn", "setafterspawn", "checksetup", "reload"
    );
    private static final List<String> SESSION_ARGS = List.of("info", "remove", "clearall", "list", "cleanup");
    private static final List<String> PREMIUM_ARGS = List.of("info", "verify", "reserve", "unreserve", "list");
    private static final List<String> CONFLICT_ARGS = List.of("info", "resolve");
    private static final List<String> CONFLICT_ACTIONS = List.of("keep", "rename", "release", "reserve", "deny");
    private static final List<String> DATABASE_ARGS = List.of("status", "backup", "cleanup");
    private static final List<String> PLAYER_SUBCOMMANDS = List.of(
            "info", "search", "register", "unregister", "setpassword",
            "forcechangepassword", "forcelogout", "lock", "unlock", "block", "unblock", "rename", "deleteaccount",
            "attempts", "clearattempts", "audit"
    );

    private AdminCompletions() {
    }

    public static List<String> velocity(
            String[] args,
            Predicate<String> canSuggest,
            List<String> onlinePlayers,
            List<String> servers
    ) {
        String[] safe = args == null ? new String[0] : args;
        if (safe.length <= 1) {
            List<String> allowed = new ArrayList<>();
            for (String sub : VELOCITY_SUBCOMMANDS) {
                if (canSuggest.test(sub)) {
                    allowed.add(sub);
                }
            }
            return filter(allowed, safe.length == 0 ? "" : safe[0]);
        }
        String sub = safe[0].toLowerCase(Locale.ROOT);
        if (!canSuggest.test(sub) && !"setloginsppawn".equals(sub)) {
            return List.of();
        }
        String current = safe[safe.length - 1];
        if (safe.length == 2) {
            if (PLAYER_SUBCOMMANDS.contains(sub)) {
                return filter(onlinePlayers, current);
            }
            return switch (sub) {
                case "session" -> filter(SESSION_ARGS, current);
                case "premium" -> filter(PREMIUM_ARGS, current);
                case "conflict" -> filter(CONFLICT_ARGS, current);
                case "database" -> filter(DATABASE_ARGS, current);
                case "setauthserver", "setdefaultserver" -> filter(servers, current);
                default -> List.of();
            };
        }
        if (safe.length == 3) {
            String nested = safe[1].toLowerCase(Locale.ROOT);
            if (("session".equals(sub) && ("info".equals(nested) || "remove".equals(nested)))
                    || ("premium".equals(sub) && List.of("info", "verify", "reserve", "unreserve").contains(nested))
                    || ("conflict".equals(sub) && ("info".equals(nested) || "resolve".equals(nested)))) {
                return filter(onlinePlayers, current);
            }
            return List.of();
        }
        if (safe.length == 4 && "conflict".equals(sub) && "resolve".equalsIgnoreCase(safe[1])) {
            return filter(CONFLICT_ACTIONS, current);
        }
        return List.of();
    }

    public static List<String> paper(String[] args, Predicate<String> canSuggest) {
        String[] safe = args == null ? new String[0] : args;
        if (safe.length > 1) {
            return List.of();
        }
        List<String> allowed = new ArrayList<>();
        for (String sub : PAPER_SUBCOMMANDS) {
            if (canSuggest.test(sub)) {
                allowed.add(sub);
            }
        }
        return filter(allowed, safe.length == 0 ? "" : safe[0]);
    }

    static List<String> filter(List<String> values, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).startsWith(lower)) {
                result.add(value);
            }
        }
        return result;
    }
}
