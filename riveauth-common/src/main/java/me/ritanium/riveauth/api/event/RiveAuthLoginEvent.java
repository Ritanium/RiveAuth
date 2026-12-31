package me.ritanium.riveauth.api.event;

import me.ritanium.riveauth.api.AccountType;

import java.util.UUID;

public final class RiveAuthLoginEvent extends RiveAuthEvent {
    private final AccountType accountType;
    private final boolean sessionRestore;

    public RiveAuthLoginEvent(UUID playerId, String username, AccountType accountType, boolean sessionRestore) {
        super(playerId, username);
        this.accountType = accountType;
        this.sessionRestore = sessionRestore;
    }

    public AccountType accountType() {
        return accountType;
    }

    public boolean sessionRestore() {
        return sessionRestore;
    }
}
