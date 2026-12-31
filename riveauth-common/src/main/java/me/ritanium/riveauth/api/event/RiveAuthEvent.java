package me.ritanium.riveauth.api.event;

import java.util.UUID;

public abstract class RiveAuthEvent {
    private final UUID playerId;
    private final String username;

    protected RiveAuthEvent(UUID playerId, String username) {
        this.playerId = playerId;
        this.username = username;
    }

    public UUID playerId() {
        return playerId;
    }

    public String username() {
        return username;
    }
}
