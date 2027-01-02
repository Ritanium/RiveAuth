package me.ritanium.riveauth.database.model;

import java.time.Instant;

public record SessionRecord(long accountId, String ip, Instant createdAt, Instant expiresAt) {
    public boolean expired(Instant now) {
        return !expiresAt.isAfter(now);
    }
}
