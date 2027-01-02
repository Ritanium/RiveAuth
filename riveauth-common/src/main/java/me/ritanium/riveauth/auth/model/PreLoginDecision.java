package me.ritanium.riveauth.auth.model;

public record PreLoginDecision(Mode mode, String messageKey) {
    public enum Mode {
        FORCE_ONLINE,
        FORCE_OFFLINE,
        DENY
    }

    public static PreLoginDecision online() {
        return new PreLoginDecision(Mode.FORCE_ONLINE, null);
    }

    public static PreLoginDecision offline() {
        return new PreLoginDecision(Mode.FORCE_OFFLINE, null);
    }

    public static PreLoginDecision deny(String key) {
        return new PreLoginDecision(Mode.DENY, key);
    }
}
