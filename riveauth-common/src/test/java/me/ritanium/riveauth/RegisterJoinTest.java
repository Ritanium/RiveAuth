package me.ritanium.riveauth;

import me.ritanium.riveauth.auth.challenge.AuthChallenge;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.auth.challenge.LoginChallenge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegisterJoinTest {
    @Test
    void registeringPlayerReceivesRegisterRequiredOnAuthJoinAndRemindersContinue() {
        AuthOutcome outcome = AuthOutcome.needRegister();
        assertEquals(AuthOutcome.Status.NEED_REGISTER, outcome.status());
        assertFalse(JoinPresentation.registeredForPrompt(outcome));
        assertEquals("register.required", JoinPresentation.joinRequiredKey(outcome));
        assertEquals("register.reminder", JoinPresentation.joinPromptKey(outcome));
        assertEquals("register.required", AuthChallenge.requiredKey(false));
        assertEquals("register.reminder", AuthChallenge.reminderKey(false));
        assertFalse(JoinPresentation.paperSendsJoinPrompt());
        assertEquals(10, JoinPresentation.reminderIntervalSeconds());

        assertFalse(JoinPresentation.announceUnauthenticatedOnAuthJoin(false, false));
        assertTrue(JoinPresentation.announceUnauthenticatedOnAuthJoin(false, true));
        assertTrue(LoginChallenge.joiningAuthServer("auth", "auth"));
        assertTrue(LoginChallenge.joiningAuthServer("Auth", "auth"));
        assertFalse(LoginChallenge.joiningAuthServer("", "auth"));
        assertFalse(LoginChallenge.joiningAuthServer(null, "auth"));

        LoginChallenge challenge = new LoginChallenge();
        challenge.onJoin(false, false);
        assertFalse(challenge.remindersRunning());
        assertEquals(0, challenge.reminderStarts());

        assertTrue(LoginChallenge.shouldSendReminders(false, true));
        challenge.onAuthServer(false);
        assertTrue(challenge.remindersRunning());
        assertEquals(1, challenge.reminderStarts());
        assertEquals("register.reminder", AuthChallenge.reminderKey(JoinPresentation.registeredForPrompt(outcome)));

        challenge.onAuthenticated();
        assertFalse(challenge.remindersRunning());
    }

    @Test
    void logoutStillHoldsRemindersUntilTheAuthServerJoin() {
        LoginChallenge challenge = new LoginChallenge();
        challenge.onAuthServer(false);
        challenge.onAuthenticated();
        challenge.onLogout();
        assertFalse(challenge.remindersRunning());
        assertFalse(LoginChallenge.shouldSendReminders(false, false));
        challenge.onJoin(false, false);
        assertFalse(challenge.remindersRunning());
        assertEquals(1, challenge.reminderStarts());

        challenge.onAuthServer(false);
        assertTrue(challenge.remindersRunning());
        assertEquals(2, challenge.reminderStarts());
    }
}
