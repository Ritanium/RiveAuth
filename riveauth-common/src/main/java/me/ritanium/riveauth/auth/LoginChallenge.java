package me.ritanium.riveauth.auth;

/**
 * Tracks one login-reminder loop per player. Join starts the loop. Logout
 * starts it again after a successful login. A second logout while reminders
 * are already running does not start another loop.
 */
public final class LoginChallenge {
    private boolean remindersRunning;
    private int reminderStarts;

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

    public boolean remindersRunning() {
        return remindersRunning;
    }

    public int reminderStarts() {
        return reminderStarts;
    }

    public void onJoin(boolean authenticated) {
        if (!authenticated) {
            startReminders();
        }
    }

    public void onAuthenticated() {
        stopReminders();
    }

    public void onLogout() {
        startReminders();
    }
}
