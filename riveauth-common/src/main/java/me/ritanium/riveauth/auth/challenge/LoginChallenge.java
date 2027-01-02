package me.ritanium.riveauth.auth.challenge;

/**
 * Tracks one login-reminder loop per player. Reminders start only while the
 * player is on the auth server and still needs to log in. Logout stops the
 * loop until that player joins the auth server again.
 */
public final class LoginChallenge {
    private boolean remindersRunning;
    private int reminderStarts;
    private boolean promptSent;

    public boolean startReminders() {
        if (remindersRunning) {
            return false;
        }
        remindersRunning = true;
        reminderStarts++;
        return true;
    }

    public void stopReminders() {
        remindersRunning = false;
    }

    public boolean promptSent() {
        return promptSent;
    }

    public void markPromptSent() {
        promptSent = true;
    }

    public boolean remindersRunning() {
        return remindersRunning;
    }

    public int reminderStarts() {
        return reminderStarts;
    }

    public void onJoin(boolean authenticated) {
        onJoin(authenticated, true);
    }

    public void onJoin(boolean authenticated, boolean onAuthServer) {
        if (!authenticated && onAuthServer) {
            startReminders();
        } else {
            stopReminders();
        }
    }

    public void onAuthenticated() {
        stopReminders();
        promptSent = false;
    }

    public void onLogout() {
        stopReminders();
        promptSent = false;
    }

    public static boolean sendImmediateReminder(boolean authenticated, boolean onAuthServer, boolean promptSent) {
        return !authenticated && onAuthServer && !promptSent;
    }

    public void onAuthServer(boolean authenticated) {
        onJoin(authenticated, true);
    }

    public static boolean shouldSendReminders(boolean authenticated, boolean onAuthServer) {
        return !authenticated && onAuthServer;
    }

    public static boolean joiningAuthServer(String connectedServer, String authServer) {
        return connectedServer != null && authServer != null
                && !connectedServer.isBlank()
                && connectedServer.equalsIgnoreCase(authServer);
    }
}
