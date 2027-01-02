package me.ritanium.riveauth.database.model;

import java.time.Instant;
import java.util.UUID;

public record ConflictRecord(
        long id,
        String usernameNormalized,
        Long crackedAccountId,
        UUID premiumUuid,
        String premiumUsername,
        Instant createdAt,
        boolean resolved,
        String resolution,
        Instant resolvedAt,
        String resolvedBy
) {
}
