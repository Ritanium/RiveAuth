package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.model.AccountRecord;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JoinPresentationTest {
    @Test
    void premiumSuccessIsAnnouncedAfterThePlayerConnects() {
        AccountRecord premium = account(AccountType.PREMIUM);
        AuthOutcome outcome = AuthOutcome.authenticated(premium, null, "premium.success");
        assertTrue(JoinPresentation.premiumSuccess(outcome));
        assertEquals("premium.success", JoinPresentation.messageKey(outcome));
        assertFalse(JoinPresentation.announceUnauthenticatedOnPostLogin(true));
        assertTrue(JoinPresentation.announceOnConnect(true, false));
        assertFalse(JoinPresentation.announceOnConnect(true, true));
        assertFalse(JoinPresentation.announceOnConnect(false, false));
    }

    @Test
    void configuredJoinSoundsPlayOnce() throws Exception {
        Map<String, Object> defaults = YamlFiles.loadResource("/config.yml");
        RiveConfig config = new RiveConfig(defaults);
        assertTrue(JoinPresentation.soundsEnabled(config));
        assertEquals("minecraft:entity.player.levelup", JoinPresentation.sound(config, "success"));
        assertTrue(JoinPresentation.playJoinSound(config, true, false));
        assertFalse(JoinPresentation.playJoinSound(config, true, true));
        assertFalse(JoinPresentation.playJoinSound(config, false, false));

        defaults.put("sounds", Map.of("enabled", false, "success", "minecraft:entity.player.levelup"));
        RiveConfig muted = new RiveConfig(defaults);
        assertFalse(JoinPresentation.soundsEnabled(muted));
        assertFalse(JoinPresentation.playJoinSound(muted, true, false));

        defaults.put("sounds", Map.of("enabled", true));
        RiveConfig missing = new RiveConfig(defaults);
        assertTrue(JoinPresentation.soundsEnabled(missing));
        assertEquals("", JoinPresentation.sound(missing, "success"));
        assertFalse(JoinPresentation.playJoinSound(missing, true, false));
    }

    private static AccountRecord account(AccountType type) {
        return new AccountRecord(
                1L,
                "Ritanium",
                "ritanium",
                type,
                UUID.randomUUID(),
                type == AccountType.PREMIUM ? UUID.randomUUID() : null,
                type == AccountType.PREMIUM ? null : "hash",
                Instant.now(),
                Instant.now(),
                false,
                false,
                "127.0.0.1"
        );
    }
}
