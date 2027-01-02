package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.auth.model.AuthOutcome;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.auth.challenge.LoginChallenge;
import me.ritanium.riveauth.auth.session.SessionHold;
import me.ritanium.riveauth.command.AdminListing;
import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.database.model.SessionRecord;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionHoldAndListingTest {
    @Test
    void crackedSessionRestoreHoldsOnAuthForThreeSeconds() throws Exception {
        AuthOutcome restored = AuthOutcome.authenticated(account(AccountType.CRACKED), Instant.parse("2027-01-02T08:00:00Z"), "session.restored");
        AuthOutcome password = AuthOutcome.authenticated(account(AccountType.CRACKED), Instant.parse("2027-01-02T08:00:00Z"), "login.success");
        AuthOutcome premium = AuthOutcome.authenticated(account(AccountType.PREMIUM), null, "premium.success");
        Map<String, Object> defaults = YamlFiles.loadResource("/config.yml");
        RiveConfig config = new RiveConfig(defaults);

        assertTrue(SessionHold.holdOnAuth(restored));
        assertFalse(SessionHold.holdOnAuth(password));
        assertFalse(SessionHold.holdOnAuth(premium));
        assertEquals(3, SessionHold.holdSeconds(config.sessionHoldSeconds()));
        assertEquals(3, config.sessionHoldSeconds());
        assertEquals("lobby", config.defaultServer());
    }

    @Test
    void crackedSessionTransferSendsNoMessage() {
        AuthOutcome restored = AuthOutcome.authenticated(account(AccountType.CRACKED), Instant.parse("2027-01-02T08:00:00Z"), "session.restored");
        AuthOutcome password = AuthOutcome.authenticated(account(AccountType.CRACKED), Instant.parse("2027-01-02T08:00:00Z"), "login.success");

        assertTrue(SessionHold.silentTransfer(restored));
        assertFalse(SessionHold.silentTransfer(password));
        assertTrue(JoinPresentation.paperAuthPresentation(true));
        assertFalse(JoinPresentation.paperAuthPresentation(false));
        assertTrue(JoinPresentation.playJoinSound(
                new RiveConfig(Map.of("sounds", Map.of("enabled", true, "success", "minecraft:entity.player.levelup"))),
                true, false, true));
        assertFalse(JoinPresentation.playJoinSound(
                new RiveConfig(Map.of("sounds", Map.of("enabled", true, "success", "minecraft:entity.player.levelup"))),
                true, false, false));
        assertTrue(LoginChallenge.sendImmediateReminder(false, true, false));
        assertEquals(10, JoinPresentation.reminderIntervalSeconds());
    }

    @Test
    void searchPremiumAndSessionListingsAreOneMessageEach() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        AccountRecord miner = account(AccountType.CRACKED, 3L, "Miner");
        AccountRecord builder = account(AccountType.PREMIUM, 4L, "Builder");

        List<String> search = AdminListing.lines(
                messages,
                "admin.search-header",
                "admin.search-line",
                "admin.search-footer",
                Map.of(),
                List.of(miner, builder),
                record -> Map.of(
                        "username", record.username(),
                        "displayname", record.username(),
                        "account_type", record.type().name()
                )
        );
        String searchPlain = PlainTextComponentSerializer.plainText().serialize(messages.join(search));
        assertTrue(searchPlain.contains("Account Search"));
        assertTrue(searchPlain.contains("Miner"));
        assertTrue(searchPlain.contains("Builder"));
        assertFalse(searchPlain.contains("Missing message"));
        assertEquals(1, searchPlain.split("Account Search", -1).length - 1);
        assertTrue(searchPlain.contains("\n"));

        List<String> premium = AdminListing.lines(
                messages,
                "admin.premium-list-header",
                "admin.premium-list-line",
                "admin.premium-list-footer",
                Map.of(),
                List.of("Notch", "Dinnerbone"),
                name -> Map.of("username", name, "displayname", name)
        );
        String premiumPlain = PlainTextComponentSerializer.plainText().serialize(messages.join(premium));
        assertTrue(premiumPlain.contains("Premium Accounts List"));
        assertTrue(premiumPlain.contains("Notch"));
        assertTrue(premiumPlain.contains("Dinnerbone"));
        assertFalse(premiumPlain.contains("Missing message"));
        assertEquals(1, premiumPlain.split("Premium Accounts List", -1).length - 1);

        SessionRecord first = new SessionRecord(3L, "127.0.0.1", Instant.parse("2027-01-02T00:00:00Z"), Instant.parse("2027-01-02T08:00:00Z"));
        SessionRecord second = new SessionRecord(4L, "127.0.0.2", Instant.parse("2027-01-02T00:00:00Z"), Instant.parse("2027-01-02T09:00:00Z"));
        List<String> sessions = AdminListing.lines(
                messages,
                "admin.session-header",
                "admin.session-line",
                "admin.session-footer",
                Map.of(),
                List.of(first, second),
                session -> Map.of(
                        "id", String.valueOf(session.accountId()),
                        "displayname", session.accountId() == 3L ? "Miner" : "Builder",
                        "ip", session.ip(),
                        "time", "2027-01-02 8:00:00 AM"
                )
        );
        String sessionPlain = PlainTextComponentSerializer.plainText().serialize(messages.join(sessions));
        assertTrue(sessionPlain.contains("Active Sessions"));
        assertTrue(sessionPlain.contains("Miner"));
        assertTrue(sessionPlain.contains("Builder"));
        assertTrue(sessionPlain.contains("127.0.0.1"));
        assertFalse(sessionPlain.contains("Missing message"));
        assertEquals(1, sessionPlain.split("Active Sessions", -1).length - 1);

        assertFalse(messages.resolvedLines("admin.search-header", Map.of()).isEmpty());
        assertFalse(messages.resolvedLines("admin.search-footer", Map.of()).isEmpty());
        assertFalse(messages.resolvedLines("admin.premium-list-footer", Map.of()).isEmpty());
        assertFalse(messages.resolvedLines("admin.session-footer", Map.of()).isEmpty());
    }

    private static AccountRecord account(AccountType type) {
        return account(type, 1L, "Ritanium");
    }

    private static AccountRecord account(AccountType type, long id, String username) {
        Instant now = Instant.parse("2027-01-02T00:00:00Z");
        return new AccountRecord(
                id,
                username,
                username.toLowerCase(),
                type,
                UUID.randomUUID(),
                type == AccountType.PREMIUM ? UUID.randomUUID() : null,
                type == AccountType.PREMIUM ? null : "hash",
                now,
                now,
                false,
                false,
                "127.0.0.1"
        );
    }
}
