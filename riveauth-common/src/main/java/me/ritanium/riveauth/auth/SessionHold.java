package me.ritanium.riveauth.auth;

import me.ritanium.riveauth.api.AccountType;

/**
 * Cracked players whose session is restored stay on the auth server briefly,
 * then move to the default server with no chat message.
 */
public final class SessionHold {
    private SessionHold() {
    }

    public static boolean restored(AuthOutcome outcome) {
        return outcome != null
                && outcome.authenticated()
                && outcome.accountType() == AccountType.CRACKED
                && "session.restored".equals(outcome.messageKey());
    }

    public static boolean holdOnAuth(AuthOutcome outcome) {
        return restored(outcome);
    }

    public static boolean silentTransfer(AuthOutcome outcome) {
        return restored(outcome);
    }

    public static int holdSeconds(int configured) {
        return Math.max(0, configured);
    }
}
