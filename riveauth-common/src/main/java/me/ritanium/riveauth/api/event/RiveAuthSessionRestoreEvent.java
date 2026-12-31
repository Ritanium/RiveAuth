package me.ritanium.riveauth.api.event;

import java.time.Instant;
import java.util.UUID;

public final class RiveAuthSessionRestoreEvent extends RiveAuthEvent {
    private final Instant expiresAt;

    public RiveAuthSessionRestoreEvent(UUID playerId, String username, Instant expiresAt) {
        super(playerId, username);
        this.expiresAt = expiresAt;
    }

    public Instant expiresAt() {
        return expiresAt;
    }
}
