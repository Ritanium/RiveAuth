package me.ritanium.riveauth.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Public integration API. Password hashes, secrets, and authentication bypasses
 * are intentionally absent.
 */
public interface RiveAuthAPI {
    boolean isAuthenticated(UUID player);

    Optional<AccountType> getAccountType(UUID player);

    boolean hasValidSession(UUID player);

    boolean isPremiumProtected(String username);

    Optional<Instant> getSessionExpiration(UUID player);
}
