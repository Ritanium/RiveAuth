package me.ritanium.riveauth.auth.challenge;

import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.network.MessageTypes;

/**
 * Shared rules for login prompts, titles, reminders, and the Velocity/Paper
 * auth handshake.
 */
public final class AuthChallenge {
    private AuthChallenge() {
    }

    /**
     * Paper asks for auth state with AUTH_REQUEST. AUTH_CONFIRM only acknowledges
     * receipt and must not produce another AUTH_STATE, or Paper will prompt again.
     */
    public static boolean replyWithAuthState(byte type) {
        return type == MessageTypes.AUTH_REQUEST;
    }

    public static boolean showTitle(RiveConfig config) {
        return config != null && config.titlesEnabled();
    }

    /**
     * The shipped config.yml has no action-bar enable flag, so login reminders
     * stay off the action bar.
     */
    public static boolean showActionBar(RiveConfig config) {
        return false;
    }

    /**
     * Prompt once when the backend first learns the player is unauthenticated,
     * and again only after a later logout. Duplicate AUTH_STATE packets must not
     * replay the prompt.
     */
    public static boolean shouldPrompt(boolean nowAuthenticated, boolean wasConfirmed, boolean wasAuthenticated) {
        if (nowAuthenticated) {
            return false;
        }
        return !(wasConfirmed && !wasAuthenticated);
    }

    public static String reminderKey(boolean registered) {
        return registered ? "login.reminder" : "register.reminder";
    }

    public static String requiredKey(boolean registered) {
        return registered ? "login.required" : "register.required";
    }

    public static String titleKey(boolean registered) {
        return registered ? "titles.login-title" : "titles.register-title";
    }

    public static String subtitleKey(boolean registered) {
        return registered ? "titles.login-subtitle" : "titles.register-subtitle";
    }

    public static boolean sendTitleWithReminder(RiveConfig config) {
        return showTitle(config);
    }
}
