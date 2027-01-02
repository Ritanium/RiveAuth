package me.ritanium.riveauth.util;

import me.ritanium.riveauth.database.model.AccountRecord;

import java.util.Optional;
import java.util.UUID;

/**
 * Chooses the persistent UUID that owns a username. Premium accounts use the
 * verified Mojang UUID. Cracked accounts use the stored offline UUID. A live
 * connection UUID is accepted only when it matches that identity.
 */
public final class DisplayNameIdentity {
    private DisplayNameIdentity() {
    }

    public static Optional<UUID> persistentUuid(AccountRecord account, UUID onlineUuid) {
        if (onlineUuid != null) {
            if (account == null || matches(account, onlineUuid)) {
                return Optional.of(onlineUuid);
            }
            return Optional.empty();
        }
        if (account == null) {
            return Optional.empty();
        }
        if (account.premium()) {
            return Optional.ofNullable(account.premiumUuid());
        }
        if (account.cracked()) {
            return Optional.ofNullable(account.offlineUuid());
        }
        return Optional.empty();
    }

    public static boolean matches(AccountRecord account, UUID uuid) {
        if (account == null || uuid == null) {
            return false;
        }
        if (account.premium()) {
            return uuid.equals(account.premiumUuid());
        }
        if (account.cracked()) {
            return uuid.equals(account.offlineUuid());
        }
        return false;
    }
}
