package me.ritanium.riveauth.auth.model;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.database.model.AccountRecord;

import java.time.Instant;

public record AuthOutcome(
        Status status,
        String messageKey,
        AccountRecord account,
        Instant sessionExpiresAt
) {
    public enum Status {
        AUTHENTICATED,
        NEED_LOGIN,
        NEED_REGISTER,
        DENIED,
        CONFLICT,
        DATABASE_FAILURE
    }

    public static AuthOutcome authenticated(AccountRecord account, Instant expires, String key) {
        return new AuthOutcome(Status.AUTHENTICATED, key, account, expires);
    }

    public static AuthOutcome needLogin(AccountRecord account) {
        return new AuthOutcome(Status.NEED_LOGIN, "login.required", account, null);
    }

    public static AuthOutcome needRegister() {
        return new AuthOutcome(Status.NEED_REGISTER, "register.required", null, null);
    }

    public static AuthOutcome denied(String key) {
        return new AuthOutcome(Status.DENIED, key, null, null);
    }

    public static AuthOutcome conflict(AccountRecord cracked) {
        return new AuthOutcome(Status.CONFLICT, "conflict.kick", cracked, null);
    }

    public static AuthOutcome databaseFailure() {
        return new AuthOutcome(Status.DATABASE_FAILURE, "error.database", null, null);
    }

    public boolean authenticated() {
        return status == Status.AUTHENTICATED;
    }

    public AccountType accountType() {
        return account == null ? null : account.type();
    }
}
