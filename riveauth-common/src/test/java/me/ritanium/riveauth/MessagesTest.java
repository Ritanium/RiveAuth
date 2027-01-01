package me.ritanium.riveauth;

import me.ritanium.riveauth.config.Messages;
import me.ritanium.riveauth.config.YamlFiles;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
        assertTrue(chat.contains("RiveMC"));
        assertTrue(chat.contains("/register <password> <confirm>"));
    }

    @Test
    void hexAndGradientColorsAreParsedNotEscaped() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        Component shortHex = Messages.deserialize("<#6366F1>Hello");
        Component verboseHex = Messages.deserialize("<color:#6366F1>Hello</color>");
        Component title = messages.component("titles.register-title", Map.of());
        Component chat = messages.component("premium.success", Map.of());
        Component kick = messages.kick("premium.protected", Map.of());

        assertEquals(TextColor.fromHexString("#6366F1"), firstColor(shortHex));
        assertEquals(TextColor.fromHexString("#6366F1"), firstColor(verboseHex));
        assertEquals(TextColor.fromHexString("#6366F1"), firstColor(title));
        assertTrue(containsColor(title, "#6366F1") || containsColor(title, "#22D3EE"));
        assertFalse(PlainTextComponentSerializer.plainText().serialize(chat).contains("<#"));
        assertFalse(PlainTextComponentSerializer.plainText().serialize(chat).contains("<color:#"));
        assertFalse(PlainTextComponentSerializer.plainText().serialize(chat).contains("<gradient"));
        assertNotNull(kick);
    }

    @Test
    void crackedPremiumRejectKickUsesMiniMessageAndDiscordPlaceholder() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        Map<String, String> placeholders = Map.of("discord", "https://discord.gg/rivemc");
        Component kick = messages.kick("premium.cracked-rejected", placeholders);
        String plain = PlainTextComponentSerializer.plainText().serialize(kick);

        assertTrue(plain.contains("RiveMC"));
        assertTrue(plain.contains("You can't join this because it's only for original minecraft"));
        assertTrue(plain.contains("accounts holders, You may join using this IP:"));
        assertTrue(plain.contains("localhost"));
        assertTrue(plain.contains("Discord"));
        assertTrue(plain.contains("https://discord.gg/rivemc"));
        assertFalse(plain.contains("{discord}"));
        assertFalse(plain.contains("<gold>"));
        assertFalse(plain.contains("<red>"));
        assertFalse(plain.contains("<pink>"));
        assertFalse(plain.contains("Invalid session"));
        assertTrue(plain.contains("\n"));
        assertEquals(TextColor.fromHexString("#FFAA00"), firstColor(kick));
        assertTrue(containsColor(kick, "#FF5555"));
        assertTrue(containsColor(kick, "#55FF55"));
        assertTrue(containsColor(kick, "#5555FF"));
    }

    @Test
    void premiumCrackedHostnameKickUsesMiniMessageAndDiscordPlaceholder() throws Exception {
        Messages messages = new Messages(YamlFiles.loadResource("/messages.yml"));
        Map<String, String> placeholders = Map.of("discord", "https://discord.gg/rivemc");
        Component kick = messages.kick("premium.cracked-hostname", placeholders);
        String plain = PlainTextComponentSerializer.plainText().serialize(kick);

        assertTrue(plain.contains("RiveMC"));
        assertTrue(plain.contains("Premium accounts cannot join the cracked server."));
        assertTrue(plain.contains("Please reconnect using the premium address:"));
        assertTrue(plain.contains("premium.localhost"));
        assertTrue(plain.contains("Discord"));
        assertTrue(plain.contains("https://discord.gg/rivemc"));
        assertFalse(plain.contains("{discord}"));
        assertFalse(plain.contains("<gold>"));
        assertFalse(plain.contains("<red>"));
        assertFalse(plain.contains("<gray>"));
        assertTrue(plain.contains("\n"));
        assertEquals(TextColor.fromHexString("#FFAA00"), firstColor(kick));
        assertTrue(containsColor(kick, "#FF5555"));
        assertTrue(containsColor(kick, "#AAAAAA"));
        assertTrue(containsColor(kick, "#5555FF"));
        assertFalse(plain.contains("This username is registered in our databases as premium account."));
    }

    private static TextColor firstColor(Component component) {
        for (Component part : flatten(component)) {
            if (part.color() != null) {
                return part.color();
            }
        }
        return component.color();
    }

    private static boolean containsColor(Component component, String hex) {
        TextColor expected = TextColor.fromHexString(hex);
        for (Component part : flatten(component)) {
            if (expected.equals(part.color())) {
                return true;
            }
        }
        return expected.equals(component.color());
    }

    private static List<Component> flatten(Component component) {
        List<Component> parts = new ArrayList<>();
        parts.add(component);
        if (component instanceof TextComponent text) {
            parts.add(text);
        }
        for (Component child : component.children()) {
            parts.addAll(flatten(child));
        }
        return parts;
    }
}
