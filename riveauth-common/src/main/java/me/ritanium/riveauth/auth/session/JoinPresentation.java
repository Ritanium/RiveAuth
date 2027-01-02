package me.ritanium.riveauth.auth.session;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.auth.challenge.AuthChallenge;
import me.ritanium.riveauth.auth.model.AuthOutcome;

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

    /**
     * The live register prompt is red on {@code register.reminder}.
     * {@code register.required} is green, so the single join prompt uses the
     * reminder key and Paper does not send a second copy.
     */
    public static String joinPromptKey(AuthOutcome outcome) {
        return AuthChallenge.reminderKey(registeredForPrompt(outcome));
    }

    public static boolean paperSendsJoinPrompt() {
        return false;
    }

    public static int reminderIntervalSeconds() {
        return 10;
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
        return playJoinSound(config, authenticated, alreadyPlayed, true);
    }

    public static boolean playJoinSound(RiveConfig config, boolean authenticated, boolean alreadyPlayed, boolean authServer) {
        return authServer && authenticated && !alreadyPlayed && soundsEnabled(config) && !sound(config, "success").isBlank();
    }

    public static boolean dedicatedAuthServer(String authServer, String defaultServer) {
        return authServer != null && defaultServer != null && !authServer.equalsIgnoreCase(defaultServer);
    }

    public static boolean paperAuthPresentation(boolean authServer) {
        return authServer;
    }

    public static boolean paperAuthEnforcement(boolean authServer) {
        return authServer;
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
