package me.ritanium.riveauth.velocity;

import me.ritanium.riveauth.auth.AuthOutcome;

import java.time.Instant;
import java.util.UUID;

public final class PendingAuth {
    private final UUID playerId;
    private final String username;
    private final String ip;
    private volatile AuthOutcome outcome;
    private volatile boolean authenticated;
    private volatile Instant startedAt = Instant.now();
    private volatile String lastServer;
    private volatile boolean holdOnAuth;

    public PendingAuth(UUID playerId, String username, String ip, AuthOutcome outcome) {
        this.playerId = playerId;
        this.username = username;
        this.ip = ip;
        this.outcome = outcome;
        this.authenticated = outcome.authenticated();
    }

    public UUID playerId() {
        return playerId;
    }

    public String username() {
        return username;
    }

    public String ip() {
        return ip;
    }

    public AuthOutcome outcome() {
        return outcome;
    }

    public boolean authenticated() {
        return authenticated;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public String lastServer() {
        return lastServer;
    }

    public void setLastServer(String lastServer) {
        this.lastServer = lastServer;
    }

    public void authenticate(AuthOutcome outcome) {
        this.outcome = outcome;
        this.authenticated = true;
    }

    public void unauthenticate() {
        this.authenticated = false;
        this.holdOnAuth = false;
    }

    public boolean holdOnAuth() {
        return holdOnAuth;
    }

    public void setHoldOnAuth(boolean holdOnAuth) {
        this.holdOnAuth = holdOnAuth;
    }
}
