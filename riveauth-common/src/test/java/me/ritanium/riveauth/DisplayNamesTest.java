package me.ritanium.riveauth;

import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.util.DisplayNames;
import me.ritanium.riveauth.util.Placeholders;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisplayNamesTest {
    @Test
    void prefixIsPlacedBeforeTheEscapedName() {
        assertEquals("Steve", DisplayNames.format("", "Steve"));
        assertEquals("<gold>[VIP] Steve", DisplayNames.format("<gold>[VIP]", "Steve"));
        assertEquals("<reset><red>[Admin] Alex", DisplayNames.format("&c[Admin]", "Alex"));
        assertEquals("<gold>[VIP] Steve", DisplayNames.format("<gold>[VIP] ", "Steve"));
    }

    @Test
    void displayNamePlaceholderKeepsMiniMessagePrefix() {
        String rendered = Placeholders.apply(
                "{prefix} Welcome, {displayname} / {username}",
                Map.of(
                        "prefix", "<gold>RiveMC",
                        "displayname", DisplayNames.format("<gold>[VIP]", "Steve"),
                        "username", "Steve"
                )
        );
        String plain = PlainTextComponentSerializer.plainText()
                .serialize(Messages.deserialize(rendered));
        assertTrue(rendered.contains("<gold>[VIP] Steve"));
        assertTrue(rendered.contains("/ Steve"));
        assertFalse(rendered.contains("\\<gold\\>"));
        assertTrue(plain.contains("[VIP] Steve"));
        assertFalse(plain.contains("<gold>"));
    }
}
