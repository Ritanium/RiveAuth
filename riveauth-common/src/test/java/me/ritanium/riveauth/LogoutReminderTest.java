package me.ritanium.riveauth;

import me.ritanium.riveauth.auth.AuthChallenge;
import me.ritanium.riveauth.auth.LoginChallenge;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.network.MessageTypes;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogoutReminderTest {
    @Test
    void authConfirmDoesNotRequestAnotherAuthState() {
        assertTrue(AuthChallenge.replyWithAuthState(MessageTypes.AUTH_REQUEST));
        assertFalse(AuthChallenge.replyWithAuthState(MessageTypes.AUTH_CONFIRM));
        assertFalse(AuthChallenge.replyWithAuthState(MessageTypes.AUTH_STATE));
    }

    @Test
    void duplicateUnauthenticatedStateDoesNotPromptAgain() {
        assertTrue(AuthChallenge.shouldPrompt(false, false, false));
        assertFalse(AuthChallenge.shouldPrompt(false, true, false));
        assertTrue(AuthChallenge.shouldPrompt(false, true, true));
        assertFalse(AuthChallenge.shouldPrompt(true, true, false));
    }

    @Test
    void logoutDoesNotRestartAReminderSpamLoop() {
        LoginChallenge challenge = new LoginChallenge();
        challenge.onJoin(false);
        assertTrue(challenge.remindersRunning());
        assertEquals(1, challenge.reminderStarts());

        challenge.onLogout();
        challenge.onLogout();
        assertTrue(challenge.remindersRunning());
        assertEquals(1, challenge.reminderStarts());

        challenge.onAuthenticated();
        assertFalse(challenge.remindersRunning());

        challenge.onLogout();
        assertTrue(challenge.remindersRunning());
        assertEquals(2, challenge.reminderStarts());

        challenge.onLogout();
        assertEquals(2, challenge.reminderStarts());
    }

    @Test
    void titlesStayOffWhenConfigDisablesThem() throws Exception {
        Map<String, Object> defaults = YamlFiles.loadResource("/config.yml");
        RiveConfig enabled = new RiveConfig(defaults);
        assertTrue(enabled.titlesEnabled());
        assertTrue(AuthChallenge.showTitle(enabled));
        assertFalse(AuthChallenge.showActionBar(enabled));

        defaults.put("titles", Map.of("enabled", false, "fade-in", 10, "stay", 60, "fade-out", 10));
        RiveConfig disabled = new RiveConfig(defaults);
        assertFalse(disabled.titlesEnabled());
        assertFalse(AuthChallenge.showTitle(disabled));
        assertFalse(AuthChallenge.showActionBar(disabled));
    }
}
