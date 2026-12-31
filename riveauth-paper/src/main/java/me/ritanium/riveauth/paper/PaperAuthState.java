package me.ritanium.riveauth.paper;

import me.ritanium.riveauth.api.AccountType;

import java.util.UUID;

public final class PaperAuthState {
    private final UUID playerId;
    private volatile boolean authenticated;
    private volatile boolean registered;
    private volatile boolean confirmed;
    private volatile AccountType accountType;
    private volatile long lastUpdate = System.currentTimeMillis();

    public PaperAuthState(UUID playerId) {
        this.playerId = playerId;
    }

    public UUID playerId() {
        return playerId;
    }

    public boolean confirmed() {
        return confirmed;
    }

    public boolean authenticated() {
        return authenticated && confirmed;
    }

    public boolean premium() {
        return accountType == AccountType.PREMIUM;
    }

    public boolean registered() {
        return registered;
    }

    public AccountType accountType() {
        return accountType;
    }

    public long lastUpdate() {
        return lastUpdate;
    }

    public void apply(boolean authenticated, boolean registered, AccountType accountType) {
        this.authenticated = authenticated;
        this.registered = registered;
        this.accountType = accountType;
        this.confirmed = true;
        this.lastUpdate = System.currentTimeMillis();
    }
}
