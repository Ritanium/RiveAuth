package me.ritanium.riveauth.paper.service;

import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;
import org.bukkit.Bukkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Keeps the backend name that Velocity last reported, so that an auth server
 * without {@code network.this-auth-server} knows its role before the first
 * player spawns after a restart. The value only picks a spawn position. It must
 * not feed the restriction checks, because a stale name could then unlock a
 * player who has not authenticated.
 */
public final class BackendNameStore {
    private final RiveAuthPaperPlugin plugin;
    private final Path file;
    private volatile String remembered;

    public BackendNameStore(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
        this.file = plugin.getDataFolder().toPath().resolve("backend-name.txt");
        this.remembered = load();
    }

    public String remembered() {
        return remembered;
    }

    public void remember(String name) {
        if (name.equals(remembered)) {
            return;
        }
        remembered = name;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::save);
    }

    private synchronized void save() {
        try {
            Files.writeString(file, remembered, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            plugin.getLogger().warning("Unable to save the backend name: " + ex.getMessage());
        }
    }

    private String load() {
        try {
            return Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8).trim() : "";
        } catch (IOException ex) {
            plugin.getLogger().warning("Unable to read the backend name: " + ex.getMessage());
            return "";
        }
    }
}
