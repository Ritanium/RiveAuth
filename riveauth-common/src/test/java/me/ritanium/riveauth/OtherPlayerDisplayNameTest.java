package me.ritanium.riveauth;

import me.ritanium.riveauth.util.DisplayNames;
import me.ritanium.riveauth.util.SubjectPlaceholders;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OtherPlayerDisplayNameTest {
    @Test
    void anotherPlayersDisplayNameIncludesThatPlayersPrefix() {
        String sender = DisplayNames.format("<red>OWNER ", "Ritanium");
        String other = DisplayNames.format("<gold>VIP", "Philo123");

        assertEquals("<red>OWNERRitanium", sender);
        assertEquals("<gold>VIPPhilo123", other);
        assertTrue(DisplayNames.hasPrefix(other, "Philo123"));
        assertFalse(DisplayNames.hasPrefix("Philo123", "Philo123"));
        assertEquals("Philo123", DisplayNames.resolved("Philo123", "Philo123"));
        assertEquals("<gold>VIPPhilo123", DisplayNames.resolved(other, "Philo123"));
        assertEquals("Philo123", DisplayNames.resolved(DisplayNames.format("", "Philo123"), "Philo123"));

        Map<String, String> values = new HashMap<>();
        values.put("username", "Ritanium");
        values.put("displayname", sender);
        SubjectPlaceholders.applyRequestedPlayer(values, "Philo123", other);

        assertEquals("Philo123", values.get("username"));
        assertEquals("<gold>VIPPhilo123", values.get("displayname"));
        assertTrue(values.get("displayname").contains("VIP"));
        assertFalse(values.get("displayname").contains("Ritanium"));
        assertFalse(values.get("displayname").contains("OWNER"));
    }
}
