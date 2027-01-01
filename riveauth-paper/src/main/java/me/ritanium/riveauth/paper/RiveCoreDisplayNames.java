package me.ritanium.riveauth.paper;

import dev.rive.api.ChatService;
import dev.rive.api.ProfileService;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * Loaded only when RiveCore is enabled, so missing API classes cannot break Paper startup.
 */
final class RiveCoreDisplayNames {
    private RiveCoreDisplayNames() {
    }

    static CompletionStage<String> resolve(Player player) {
        return resolve(player.getUniqueId(), player.getName(), player);
    }

    static CompletionStage<String> resolve(UUID playerId, String username, Player online) {
        String name = username == null || username.isBlank()
                ? (online == null ? "" : online.getName())
                : username;
        // ChatService confirms the local appearance snapshot when the player is visible.
        visibleName(playerId, name);
        RankService ranks = load(RankService.class);
        if (ranks == null) {
            return CompletableFuture.completedFuture(DisplayNames.format("", name));
        }
        Map<String, String> context = new HashMap<>();
        context.put("server", serverId());
        if (online != null && online.getWorld() != null) {
            context.put("world", online.getWorld().getName().toLowerCase(Locale.ROOT));
        }
        try {
            return ranks.primary(playerId, Map.copyOf(context))
                    .handle((definition, error) -> {
                        if (error != null || definition == null || definition.prefix() == null || definition.prefix().isBlank()) {
                            return DisplayNames.format("", name);
                        }
                        return DisplayNames.format(definition.prefix(), name);
                    })
                    .thenCompose(resolved -> {
                        if (DisplayNames.hasPrefix(resolved, name)) {
                            return CompletableFuture.completedFuture(resolved);
                        }
                        return lookupByUsername(ranks, name, context);
                    });
        } catch (RuntimeException ex) {
            return lookupByUsername(ranks, name, context);
        }
    }

    private static CompletionStage<String> lookupByUsername(
            RankService ranks,
            String username,
            Map<String, String> context
    ) {
        ProfileService profiles = load(ProfileService.class);
        if (profiles == null) {
            return CompletableFuture.completedFuture(DisplayNames.fallback(username));
        }
        try {
            return profiles.lookup(username).thenCompose(found -> {
                if (found == null || found.isEmpty()) {
                    return CompletableFuture.completedFuture(DisplayNames.fallback(username));
                }
                return ranks.primary(found.get().id(), Map.copyOf(context))
                        .handle((definition, error) -> {
                            if (error != null || definition == null) {
                                return DisplayNames.fallback(username);
                            }
                            return DisplayNames.format(definition.prefix(), username);
                        });
            }).exceptionally(error -> DisplayNames.fallback(username));
        } catch (RuntimeException ex) {
            return CompletableFuture.completedFuture(DisplayNames.fallback(username));
        }
    }

    private static String visibleName(UUID playerId, String fallback) {
        ChatService chat = load(ChatService.class);
        if (chat == null) {
            return fallback;
        }
        try {
            chat.appearance(playerId);
            return fallback;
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
