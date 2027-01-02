package me.ritanium.riveauth.paper;

import me.ritanium.riveauth.api.AccountType;

import java.util.UUID;

public final class PaperAuthState {
    private final UUID playerId;
    private volatile boolean authenticated;
    private volatile boolean registered;
    private volatile boolean confirmed;
    private volatile AccountType accountType;
    private volatile boolean holdRestrictions;
    private volatile boolean prompted;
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

    public boolean holdRestrictions() {
        return holdRestrictions;
    }

    public boolean prompted() {
        return prompted;
    }

    public void markPrompted() {
        this.prompted = true;
    }

    public void clearPrompted() {
        this.prompted = false;
    }

    public void apply(boolean authenticated, boolean registered, AccountType accountType) {
        apply(authenticated, registered, accountType, false);
    }

    public void apply(boolean authenticated, boolean registered, AccountType accountType, boolean holdRestrictions) {
        this.authenticated = authenticated;
        this.registered = registered;
        this.accountType = accountType;
        this.holdRestrictions = holdRestrictions;
        this.confirmed = true;
        this.lastUpdate = System.currentTimeMillis();
        if (authenticated) {
            this.prompted = false;
        }
    }
}
