package me.ritanium.riveauth.velocity.auth;

import me.ritanium.riveauth.auth.model.AuthOutcome;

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
    private volatile boolean mustChangePassword;
    private volatile boolean restrictUntilLeave;
    private volatile boolean joinAnnounced;
    private volatile boolean joinSoundPlayed;

    public PendingAuth(UUID playerId, String username, String ip, AuthOutcome outcome) {
        this.playerId = playerId;
        this.username = username;
        this.ip = ip;
        this.outcome = outcome;
        this.authenticated = outcome.authenticated();
        this.mustChangePassword = outcome.account() != null && outcome.account().mustChangePassword();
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
        this.mustChangePassword = outcome.account() != null && outcome.account().mustChangePassword();
        this.joinAnnounced = false;
        this.joinSoundPlayed = false;
    }

    public void unauthenticate() {
        this.authenticated = false;
        this.holdOnAuth = false;
        this.joinAnnounced = false;
        this.joinSoundPlayed = false;
        if (this.outcome != null && this.outcome.account() != null) {
            this.outcome = AuthOutcome.needLogin(this.outcome.account());
        }
    }

    public void requireRegister() {
        this.authenticated = false;
        this.holdOnAuth = false;
        this.mustChangePassword = false;
        this.joinAnnounced = false;
        this.joinSoundPlayed = false;
        this.outcome = AuthOutcome.needRegister();
    }

    public boolean joinAnnounced() {
        return joinAnnounced;
    }

    public void markJoinAnnounced() {
        this.joinAnnounced = true;
    }

    public boolean joinSoundPlayed() {
        return joinSoundPlayed;
    }

    public void markJoinSoundPlayed() {
        this.joinSoundPlayed = true;
    }

    public boolean mustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public boolean restrictUntilLeave() {
        return restrictUntilLeave;
    }

    public void setRestrictUntilLeave(boolean restrictUntilLeave) {
        this.restrictUntilLeave = restrictUntilLeave;
    }

    public boolean holdRestrictions() {
        return holdOnAuth || mustChangePassword || restrictUntilLeave;
    }

    public boolean holdOnAuth() {
        return holdOnAuth;
    }

    public void setHoldOnAuth(boolean holdOnAuth) {
        this.holdOnAuth = holdOnAuth;
    }
}
