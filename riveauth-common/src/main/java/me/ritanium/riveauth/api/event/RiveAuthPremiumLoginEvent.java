package me.ritanium.riveauth.api.event;

import java.util.UUID;

public final class RiveAuthPremiumLoginEvent extends RiveAuthEvent {
    private final UUID premiumUuid;
    private final boolean firstJoin;

    public RiveAuthPremiumLoginEvent(UUID playerId, String username, UUID premiumUuid, boolean firstJoin) {
        super(playerId, username);
        this.premiumUuid = premiumUuid;
        this.firstJoin = firstJoin;
    }

    public UUID premiumUuid() {
        return premiumUuid;
    }

    public boolean firstJoin() {
        return firstJoin;
    }
}
