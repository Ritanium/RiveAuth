package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.command.AccountsListing;
import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.database.model.AccountRecord;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountsListingTest {
    @Test
    void headerLinesAndFooterAreOneMessage() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        AccountRecord miner = account(3L, "Miner");
        AccountRecord builder = account(4L, "Builder");
        Map<String, String> page = AccountsListing.pageValues(1, 2, 12);
        List<String> lines = AccountsListing.lines(messages, page, List.of(miner, builder), record -> Map.of(
                "username", record.username(),
                "displayname", record.username(),
                "account_type", record.type().name(),
                "id", String.valueOf(record.id()),
                "reason", String.valueOf(record.id()),
                "page", "1",
                "pages", "2",
                "total", "12"
        ));
        String plain = PlainTextComponentSerializer.plainText().serialize(messages.join(lines));
        assertTrue(plain.contains("Accounts List"));
        assertTrue(plain.contains("12 Total Accounts"));
        assertTrue(plain.contains("Miner"));
        assertTrue(plain.contains("Builder"));
        assertTrue(plain.contains("Page 1 of 2"));
        assertFalse(plain.contains("Missing message"));
        assertEquals(1, plain.split("Accounts List", -1).length - 1);
        assertTrue(plain.contains("\n"));
        assertTrue(messages.resolvedLines("admin.accounts-footer", page).stream()
                .anyMatch(line -> line.contains("Page")));
    }

    private static AccountRecord account(long id, String username) {
        Instant now = Instant.parse("2027-01-02T00:00:00Z");
        return new AccountRecord(
                id,
                username,
                username.toLowerCase(),
                AccountType.CRACKED,
                UUID.randomUUID(),
                null,
                "hash",
                now,
                now,
                false,
                false,
                "127.0.0.1"
        );
    }
}
