package me.ritanium.riveauth;

import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesTest {
    @Test
    void titleKeysExistAndPrefixIsParsed() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        Map<String, String> placeholders = Map.of("player", "Ritanium");

        String registerTitle = PlainTextComponentSerializer.plainText()
                .serialize(messages.component("titles.register-title", placeholders));
        String registerSubtitle = PlainTextComponentSerializer.plainText()
                .serialize(messages.component("titles.register-subtitle", placeholders));
        String loginTitle = PlainTextComponentSerializer.plainText()
                .serialize(messages.component("titles.login-title", placeholders));
        String chat = PlainTextComponentSerializer.plainText()
                .serialize(messages.component("register.required", placeholders));

        assertEquals("Register", registerTitle);
        assertEquals("/register [password] [confirm]", registerSubtitle);
        assertEquals("Login", loginTitle);
        assertFalse(chat.contains("Missing message"));
        assertFalse(chat.contains("<gradient"));
        assertFalse(chat.contains("<yellow>"));
        assertTrue(chat.contains("RiveAuth"));
        assertTrue(chat.contains("/register [password] [confirm]"));
    }
}
