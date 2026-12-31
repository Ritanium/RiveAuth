package me.ritanium.riveauth.api.event;

import java.util.UUID;

public final class RiveAuthRegisterEvent extends RiveAuthEvent {
    public RiveAuthRegisterEvent(UUID playerId, String username) {
        super(playerId, username);
    }
}
