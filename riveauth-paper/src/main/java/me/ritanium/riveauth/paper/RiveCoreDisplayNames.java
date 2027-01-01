package me.ritanium.riveauth.paper;

import dev.rive.api.ChatService;
import dev.rive.api.RankService;
import me.ritanium.riveauth.util.DisplayNames;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * Loaded only when RiveCore is enabled, so missing API classes cannot break Paper startup.
 */
final class RiveCoreDisplayNames {
    private RiveCoreDisplayNames() {
    }

    static CompletionStage<String> resolve(Player player) {
        String username = player.getName();
        String visible = visibleName(player, username);
        RankService ranks = load(RankService.class);
        if (ranks == null) {
            return CompletableFuture.completedFuture(DisplayNames.format("", visible));
        }
        Map<String, String> context = new HashMap<>();
        context.put("server", serverId());
        if (player.getWorld() != null) {
            context.put("world", player.getWorld().getName().toLowerCase(Locale.ROOT));
        }
        try {
            return ranks.primary(player.getUniqueId(), Map.copyOf(context))
                    .handle((definition, error) -> {
                        if (error != null || definition == null) {
                            return DisplayNames.format("", visible);
                        }
                        return DisplayNames.format(definition.prefix(), visible);
                    });
        } catch (RuntimeException ex) {
            return CompletableFuture.completedFuture(DisplayNames.format("", visible));
        }
    }

    private static String visibleName(Player player, String fallback) {
        ChatService chat = load(ChatService.class);
        if (chat == null) {
            return fallback;
        }
        try {
            return chat.appearance(player.getUniqueId())
                    .map(ChatService.Appearance::displayName)
                    .filter(name -> name != null && !name.isBlank())
                    .orElse(fallback);
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static <T> T load(Class<T> type) {
        RegisteredServiceProvider<T> registration = Bukkit.getServicesManager().getRegistration(type);
        if (registration == null || registration.getProvider() == null) {
            return Bukkit.getServicesManager().load(type);
        }
        Plugin owner = registration.getPlugin();
        if (owner == null || !"RiveCore".equals(owner.getName())) {
            return null;
        }
        return registration.getProvider();
    }

    private static String serverId() {
        Plugin rive = Bukkit.getPluginManager().getPlugin("RiveCore");
        if (rive != null) {
            File file = new File(rive.getDataFolder(), "config.yml");
            if (file.isFile()) {
                String configured = YamlConfiguration.loadConfiguration(file).getString("server", "local");
                if (configured != null && !configured.isBlank()) {
                    return configured.toLowerCase(Locale.ROOT);
                }
            }
        }
        return "local";
    }
}
