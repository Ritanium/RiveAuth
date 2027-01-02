package me.ritanium.riveauth.auth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.config.RiveConfig;

/**
 * Join chat and sounds must wait until the player is on a backend. Post-login
 * messages sent before the first server connection can be dropped, which hid
 * {@code premium.success} and join sounds.
 */
public final class JoinPresentation {
    private JoinPresentation() {
    }

    public static boolean announceOnConnect(boolean authenticated, boolean alreadyAnnounced) {
        return authenticated && !alreadyAnnounced;
    }

    public static boolean announceUnauthenticatedOnPostLogin(boolean authenticated) {
        return !authenticated;
    }

    /**
     * Unauthenticated join chat must wait until the player is on the auth
     * backend. Post-login is too early, and Velocity leaves
     * {@code Player.getCurrentServer()} empty during {@code ServerConnectedEvent}.
     */
    public static boolean announceUnauthenticatedOnAuthJoin(boolean authenticated, boolean joiningAuthServer) {
        return !authenticated && joiningAuthServer;
    }

    public static boolean registeredForPrompt(AuthOutcome outcome) {
        if (outcome == null || outcome.status() == AuthOutcome.Status.NEED_REGISTER) {
            return false;
        }
        return outcome.account() != null && outcome.account().registered();
    }

    public static String joinRequiredKey(AuthOutcome outcome) {
        if (outcome != null && outcome.messageKey() != null && !outcome.messageKey().isBlank()
                && !outcome.authenticated()) {
            return outcome.messageKey();
        }
        return AuthChallenge.requiredKey(registeredForPrompt(outcome));
    }

    public static String messageKey(AuthOutcome outcome) {
        if (outcome == null || outcome.messageKey() == null || outcome.messageKey().isBlank()) {
            return "login.success";
        }
        return outcome.messageKey();
    }

    public static boolean premiumSuccess(AuthOutcome outcome) {
        return outcome != null
                && outcome.authenticated()
                && outcome.accountType() == AccountType.PREMIUM
                && "premium.success".equals(outcome.messageKey());
    }

    public static boolean playJoinSound(RiveConfig config, boolean authenticated, boolean alreadyPlayed) {
        return authenticated && !alreadyPlayed && soundsEnabled(config) && !sound(config, "success").isBlank();
    }

    public static boolean soundsEnabled(RiveConfig config) {
        return config != null && config.soundsEnabled();
    }

    public static String sound(RiveConfig config, String key) {
        if (config == null || key == null) {
            return "";
        }
        String value = config.sound(key);
        return value == null ? "" : value.trim();
    }
}
