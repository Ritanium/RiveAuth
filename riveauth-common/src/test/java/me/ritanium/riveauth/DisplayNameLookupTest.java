package me.ritanium.riveauth;

import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.database.model.AccountRecord;
import me.ritanium.riveauth.network.DisplayLookups;
import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.network.DisplayNameStatus;
import me.ritanium.riveauth.util.DisplayNameIdentity;
import me.ritanium.riveauth.util.DisplayNames;
import me.ritanium.riveauth.util.OfflineUuids;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisplayNameLookupTest {
    @Test
    void premiumAndCrackedAccountsUseTheirOwnPersistentUuid() {
        UUID premium = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        UUID cracked = OfflineUuids.fromUsername("Steve");
        AccountRecord premiumAccount = account("Steve", AccountType.PREMIUM, cracked, premium);
        AccountRecord crackedAccount = account("Alex", AccountType.CRACKED, OfflineUuids.fromUsername("Alex"), null);

        assertEquals(premium, DisplayNameIdentity.persistentUuid(premiumAccount, null).orElseThrow());
        assertEquals(crackedAccount.offlineUuid(), DisplayNameIdentity.persistentUuid(crackedAccount, null).orElseThrow());
        assertEquals(premium, DisplayNameIdentity.persistentUuid(premiumAccount, premium).orElseThrow());
        assertTrue(DisplayNameIdentity.persistentUuid(premiumAccount, cracked).isEmpty());
        assertTrue(DisplayNameIdentity.persistentUuid(crackedAccount, premium).isEmpty());
        assertTrue(DisplayNameIdentity.persistentUuid(null, null).isEmpty());
    }

    @Test
    void emptyPrefixReplacesAnEarlierPrefixedName() {
        String previous = DisplayNames.format("<gold>[VIP]", "Steve");
        String demoted = DisplayNames.format("", "Steve");
        assertEquals("<gold>[VIP]Steve", previous);
        assertEquals("Steve", demoted);
        assertEquals("Steve", DisplayNames.resolved(demoted, "Steve"));
        assertNotEquals(previous, DisplayNames.resolved(demoted, "Steve"));
    }

    @Test
    void payloadRoundTripKeepsRequestIdAndStatus() {
        UUID requestId = UUID.randomUUID();
        UUID playerId = UUID.randomUUID();
        DisplayNamePayload.Lookup lookup = DisplayNamePayload.decodeLookup(
                DisplayNamePayload.encodeLookup(requestId, playerId, "Steve"));
        DisplayNamePayload.Subject subject = DisplayNamePayload.decodeSubject(
                DisplayNamePayload.encodeSubject(requestId, "Steve", "<gold>[VIP]Steve", DisplayNameStatus.RESOLVED));
        DisplayNamePayload.Name name = DisplayNamePayload.decodeName(
                DisplayNamePayload.encodeName(requestId, "Steve", DisplayNameStatus.RESOLVED));

        assertEquals(requestId, DisplayNamePayload.decodeRequest(DisplayNamePayload.encodeRequest(requestId)));
        assertEquals(requestId, lookup.requestId());
        assertEquals(playerId, lookup.playerId());
        assertEquals("Steve", lookup.username());
        assertEquals(requestId, subject.requestId());
        assertEquals(DisplayNameStatus.RESOLVED, subject.status());
        assertEquals("<gold>[VIP]Steve", subject.displayName());
        assertEquals("Steve", name.displayName());
    }

    @Test
    void lookupsDoNotOverwriteFuturesAndRejectLateOrForeignReplies() {
        DisplayLookups lookups = new DisplayLookups();
        UUID firstConnection = UUID.randomUUID();
        UUID secondConnection = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        DisplayLookups.Pending first = lookups.begin("Steve", UUID.randomUUID(), firstConnection, 1);
        DisplayLookups.Pending second = lookups.begin("Steve", UUID.randomUUID(), secondConnection, 1);

        assertNotEquals(first.requestId(), second.requestId());
        assertFalse(lookups.complete(first.requestId(), stranger, "Steve", "<gold>VIPSteve", DisplayNameStatus.RESOLVED));
        assertTrue(lookups.complete(first.requestId(), firstConnection, "Steve", "<gold>VIPSteve", DisplayNameStatus.RESOLVED));
        assertEquals("<gold>VIPSteve", first.future().join());
        assertFalse(lookups.complete(first.requestId(), firstConnection, "Steve", "Steve", DisplayNameStatus.RESOLVED));
        assertFalse(second.future().isDone());
        assertTrue(lookups.timeout(second.requestId(), "Steve"));
        assertEquals("Steve", second.future().join());
        assertFalse(lookups.complete(second.requestId(), secondConnection, "Steve", "<red>AdminSteve", DisplayNameStatus.RESOLVED));
    }

    private static AccountRecord account(String username, AccountType type, UUID offline, UUID premium) {
        return new AccountRecord(
                1L,
                username,
                username.toLowerCase(),
                type,
                offline,
                premium,
                null,
                Instant.now(),
                Instant.now(),
                false,
                false,
                "127.0.0.1"
        );
    }
}
