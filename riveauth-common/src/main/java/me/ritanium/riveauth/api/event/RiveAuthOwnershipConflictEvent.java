package me.ritanium.riveauth.api.event;

import java.util.UUID;

public final class RiveAuthOwnershipConflictEvent extends RiveAuthEvent {
    private final UUID premiumUuid;
    private final long crackedAccountId;

    public RiveAuthOwnershipConflictEvent(UUID playerId, String username, UUID premiumUuid, long crackedAccountId) {
        super(playerId, username);
        this.premiumUuid = premiumUuid;
        this.crackedAccountId = crackedAccountId;
    }

    public UUID premiumUuid() {
        return premiumUuid;
    }

    public long crackedAccountId() {
        return crackedAccountId;
    }
}
