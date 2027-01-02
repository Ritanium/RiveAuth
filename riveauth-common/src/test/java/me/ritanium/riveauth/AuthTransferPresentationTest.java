package me.ritanium.riveauth;

import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.auth.challenge.LoginChallenge;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.util.AdminTimes;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import me.ritanium.riveauth.auth.challenge.AuthChallenge;

class AuthTransferPresentationTest {
    @Test
    void successSoundPlaysOnceOnTheAuthServer() throws Exception {
        Map<String, Object> defaults = YamlFiles.loadResource("/config.yml");
        RiveConfig config = new RiveConfig(defaults);
        assertTrue(JoinPresentation.playJoinSound(config, true, false, true));
        assertFalse(JoinPresentation.playJoinSound(config, true, false, false));
        assertFalse(JoinPresentation.playJoinSound(config, true, true, true));
        assertTrue(JoinPresentation.paperAuthPresentation(true));
        assertFalse(JoinPresentation.paperAuthPresentation(false));
        assertTrue(JoinPresentation.paperAuthEnforcement(true));
        assertFalse(JoinPresentation.paperAuthEnforcement(false));
        assertFalse(JoinPresentation.paperSendsJoinPrompt());
    }

    @Test
    void nonAuthPaperServersDoNotSendAuthPrompts() {
        assertFalse(JoinPresentation.paperAuthPresentation(false));
        assertFalse(JoinPresentation.announceUnauthenticatedOnAuthJoin(false, false));
        assertTrue(JoinPresentation.announceUnauthenticatedOnAuthJoin(false, true));
        assertTrue(JoinPresentation.announceOnConnect(true, false));
        assertFalse(JoinPresentation.paperAuthPresentation(false) && JoinPresentation.announceOnConnect(true, false));
    }

    @Test
    void logoutTransferSendsOneLoginReminderImmediately() {
        LoginChallenge challenge = new LoginChallenge();
        challenge.onAuthServer(false);
        challenge.onAuthenticated();
        challenge.onLogout();
        assertFalse(challenge.promptSent());
        assertFalse(LoginChallenge.sendImmediateReminder(false, false, false));
        assertTrue(LoginChallenge.sendImmediateReminder(false, true, false));

        challenge.onAuthServer(false);
        challenge.markPromptSent();
        assertTrue(challenge.promptSent());
        assertFalse(LoginChallenge.sendImmediateReminder(false, true, challenge.promptSent()));
        assertEquals(10, JoinPresentation.reminderIntervalSeconds());
        assertEquals("login.reminder", me.ritanium.riveauth.auth.challenge.AuthChallenge.reminderKey(true));
        assertEquals("register.reminder", me.ritanium.riveauth.auth.challenge.AuthChallenge.reminderKey(false));
    }

    @Test
    void pluginTimesUseTwelveHourCapitalAmPm() {
        assertEquals("2027-01-02 12:05:13 AM", AdminTimes.format(Instant.parse("2027-01-02T00:05:13Z")));
        assertEquals("2027-01-02 1:15:00 PM", AdminTimes.format(Instant.parse("2027-01-02T13:15:00Z")));
        assertTrue(AdminTimes.format(Instant.parse("2027-01-02T13:15:00Z")).endsWith(" PM"));
        assertFalse(AdminTimes.format(Instant.parse("2027-01-02T13:15:00Z")).contains("13:"));
    }
}
