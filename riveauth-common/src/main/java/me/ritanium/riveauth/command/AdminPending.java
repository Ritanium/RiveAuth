package me.ritanium.riveauth.command;

import java.time.Instant;

/**
 * A destructive admin action stays pending only until its confirmation window ends.
 */
public final class AdminPending {
    private AdminPending() {
    }

    public static boolean active(boolean present, Instant expires, Instant now) {
        return present && expires != null && now != null && !expires.isBefore(now);
    }
}
