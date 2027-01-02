package me.ritanium.riveauth.command;

import me.ritanium.riveauth.database.model.AccountRecord;

/**
 * Shared already-in-state checks for admin commands that change account,
 * lock, block, or registration state.
 */
public final class AdminStates {
    private AdminStates() {
    }

    public static boolean registered(AccountRecord account) {
        if (account == null) {
            return false;
        }
        if (account.premium()) {
            return true;
        }
        String hash = account.passwordHash();
        return hash != null && !hash.isBlank();
    }

    public static boolean unregisteredCracked(AccountRecord account) {
        return account != null && account.cracked() && !registered(account);
    }

    public static boolean alreadyLocked(AccountRecord account) {
        return account != null && account.locked();
    }

    public static boolean alreadyUnlocked(AccountRecord account) {
        return account != null && !account.locked();
    }

    public static boolean alreadyMustChange(AccountRecord account) {
        return account != null && account.mustChangePassword();
    }

    /**
     * Login-attempt commands apply to a registered account or a premium reserved name.
     */
    public static boolean knownForAttempts(AccountRecord account, boolean reserved) {
        return reserved || registered(account);
    }
}
