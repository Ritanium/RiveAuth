package me.ritanium.riveauth.database.model;

import me.ritanium.riveauth.api.AccountType;

import java.time.Instant;
import java.util.UUID;

public record AccountRecord(
        long id,
        String username,
        String usernameNormalized,
        AccountType type,
        UUID offlineUuid,
        UUID premiumUuid,
        String passwordHash,
        Instant registeredAt,
        Instant lastLoginAt,
        boolean locked,
        boolean mustChangePassword,
        String registrationIp
) {
    public boolean premium() {
        return type == AccountType.PREMIUM;
    }

    public boolean cracked() {
        return type == AccountType.CRACKED;
    }

    public boolean registered() {
        if (premium()) {
            return true;
        }
        return passwordHash != null && !passwordHash.isBlank();
    }
}
