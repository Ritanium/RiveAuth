package me.ritanium.riveauth.paper.integration;

import dev.rive.api.RankService;
import dev.rive.api.RiveAPI;
import me.ritanium.riveauth.network.DisplayNameStatus;
import me.ritanium.riveauth.util.DisplayNames;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;

/**
 * Loaded only when RiveCore is enabled. Uses public presentation ranks and
 * {@link RiveAPI#serverContext()}. Hidden staff ranks and ChatService are not
 * used as a display-name source.
 */
public final class RiveCoreDisplayNames implements Listener, AutoCloseable {
    private final RiveAuthPaperPlugin plugin;
    private volatile Services services;

    public RiveCoreDisplayNames(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        discover();
    }

    public CompletionStage<Resolved> resolve(UUID playerId, String username, Player online) {
        String name = username == null ? "" : username;
        Services current = services;
        if (current == null || playerId == null) {
            return CompletableFuture.completedFuture(Resolved.unavailable(name));
        }
        Map<String, String> context = context(current, online);
        try {
            Optional<RankService.Definition> cached = current.ranks.cachedPresentation(playerId, context);
            if (cached.isPresent()) {
                return CompletableFuture.completedFuture(fromDefinition(cached.get(), name));
            }
            return current.ranks.presentation(playerId, context)
                    .handle((definition, error) -> {
                        if (services != current) {
                            return Resolved.failed(name);
                        }
                        if (error != null || definition == null) {
                            return Resolved.failed(name);
                        }
                        return fromDefinition(definition, name);
                    });
        } catch (RuntimeException ex) {
            return CompletableFuture.completedFuture(Resolved.failed(name));
        }
    }

    @EventHandler
    public void registered(ServiceRegisterEvent event) {
        discover();
        plugin.displayNames().refreshOnline();
    }

    @EventHandler
    public void unregistered(ServiceUnregisterEvent event) {
        discover();
    }

    @Override
    public void close() {
        services = null;
        HandlerList.unregisterAll(this);
    }

    private void discover() {
        Plugin owner = Bukkit.getPluginManager().getPlugin("RiveCore");
        RegisteredServiceProvider<RiveAPI> root = Bukkit.getServicesManager().getRegistration(RiveAPI.class);
        RegisteredServiceProvider<RankService> ranks = Bukkit.getServicesManager().getRegistration(RankService.class);
        if (owner == null || root == null || ranks == null
                || root.getPlugin() != owner || ranks.getPlugin() != owner
                || root.getProvider() == null || ranks.getProvider() == null) {
            services = null;
            return;
        }
        Map<String, String> context = root.getProvider().serverContext();
        services = new Services(ranks.getProvider(), context == null ? Map.of() : Map.copyOf(context));
    }

    private static Map<String, String> context(Services current, Player online) {
        Map<String, String> context = new HashMap<>(current.context);
        if (online != null && online.getWorld() != null) {
            context.put("world", online.getWorld().getName().toLowerCase(Locale.ROOT));
        }
        return Map.copyOf(context);
    }

    private static Resolved fromDefinition(RankService.Definition definition, String username) {
        String prefix = definition.prefix();
        return new Resolved(DisplayNames.format(prefix, username), DisplayNameStatus.RESOLVED);
    }

    private record Services(RankService ranks, Map<String, String> context) {
    }

    public record Resolved(String displayName, byte status) {
        public static Resolved unavailable(String username) {
            return new Resolved(DisplayNames.fallback(username), DisplayNameStatus.UNAVAILABLE);
        }

        public static Resolved failed(String username) {
            return new Resolved(DisplayNames.fallback(username), DisplayNameStatus.FAILED);
        }
    }
}
