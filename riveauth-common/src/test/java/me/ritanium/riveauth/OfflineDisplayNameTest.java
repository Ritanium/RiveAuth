package me.ritanium.riveauth;

import me.ritanium.riveauth.util.DisplayNameStore;
import me.ritanium.riveauth.util.DisplayNames;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfflineDisplayNameTest {
    @Test
    void firstCheckAfterLogoffKeepsTheRankPrefix() {
        DisplayNameStore store = new DisplayNameStore();
        UUID id = UUID.randomUUID();
        String prefixed = DisplayNames.format("<gold>[VIP]", "Steve");
        store.remember(id, "Steve", prefixed);

        assertTrue(store.ready("Steve", id));
        assertEquals(prefixed, store.forReply("Steve", id));

        store.forgetConnection(id);

        assertTrue(store.ready("Steve", null));
        assertEquals(prefixed, store.forReply("Steve", null));
        assertEquals(prefixed, store.displayName("Steve", null));
        assertTrue(DisplayNames.hasPrefix(store.forReply("Steve", null), "Steve"));
    }
}
