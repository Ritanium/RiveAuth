package me.ritanium.riveauth.command;

import me.ritanium.riveauth.database.model.AccountRecord;

/**
 * Destructive admin actions ask for confirmation only when the action can run.
 */
public final class AdminConfirmations {
    private AdminConfirmations() {
    }

    public static boolean deleteNeedsConfirm(AccountRecord account) {
        return account != null && account.cracked();
    }

    public static boolean unregisterNeedsConfirm(AccountRecord account) {
        return account != null && account.cracked();
    }
}
