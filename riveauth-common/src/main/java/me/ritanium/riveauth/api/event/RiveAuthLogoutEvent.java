package me.ritanium.riveauth.api.event;

import java.util.UUID;

public final class RiveAuthLogoutEvent extends RiveAuthEvent {
    public RiveAuthLogoutEvent(UUID playerId, String username) {
        super(playerId, username);
    }
}
