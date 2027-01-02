package me.ritanium.riveauth.velocity.service;

import me.ritanium.riveauth.config.Messages;
import net.kyori.adventure.text.Component;

import java.util.HashMap;
import java.util.Map;
import me.ritanium.riveauth.RiveAuthVersion;
import me.ritanium.riveauth.velocity.RiveAuthVelocityPlugin;

public final class MessageSupport {
    private MessageSupport() {
    }

    public static Map<String, String> placeholders(RiveAuthVelocityPlugin plugin, String player, String extraKey, String extraValue) {
        Map<String, String> values = new HashMap<>();
        values.put("player", player == null ? "" : player);
        values.put("username", player == null ? "" : player);
        values.put("displayname", player == null ? "" : plugin.displayName(player));
        values.put("discord", plugin.runtime().configs().config().discord());
        values.put("version", me.ritanium.riveauth.RiveAuthVersion.VERSION);
        values.put("server", plugin.runtime().configs().config().authServer());
        if (extraKey != null) {
            values.put(extraKey, extraValue == null ? "" : extraValue);
        }
        return values;
    }

    public static Component text(Messages messages, String key, Map<String, String> placeholders) {
        return messages.component(key, placeholders);
    }
}
