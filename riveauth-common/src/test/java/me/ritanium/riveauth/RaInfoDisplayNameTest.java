package me.ritanium.riveauth;

import me.ritanium.riveauth.util.DisplayNames;
import me.ritanium.riveauth.util.SubjectPlaceholders;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class RaInfoDisplayNameTest {
    @Test
    void raInfoForAnotherPlayerDoesNotResolveTheSendersDisplayName() {
        Map<String, String> values = new HashMap<>();
        values.put("player", "R1tanium");
        values.put("username", "R1tanium");
        values.put("displayname", DisplayNames.format("<red>[Admin]", "R1tanium"));

        SubjectPlaceholders.applyRequestedPlayer(
                values,
                "Test123",
                DisplayNames.format("<gold>[VIP]", "Test123")
        );

        assertEquals("Test123", values.get("username"));
        assertEquals("<gold>[VIP]Test123", values.get("displayname"));
        assertFalse(values.get("displayname").contains("R1tanium"));
        assertEquals("R1tanium", values.get("player"));
    }
}
