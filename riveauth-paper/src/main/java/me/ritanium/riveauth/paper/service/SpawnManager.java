package me.ritanium.riveauth.paper.service;

import me.ritanium.riveauth.auth.session.AuthSpawn;
import me.ritanium.riveauth.config.YamlFiles;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.ritanium.riveauth.paper.RiveAuthPaperPlugin;

public final class SpawnManager {
    private static final String[] KEYS = {"auth", "login", "register", "after"};

    private final RiveAuthPaperPlugin plugin;
    private final Map<UUID, Location> displaced = new ConcurrentHashMap<>();
    /** Replaced on the main thread, read by Paper's configuration threads. Never hand out the stored locations. */
    private volatile Map<String, Location> locations = Map.of();

    public SpawnManager(RiveAuthPaperPlugin plugin) {
        this.plugin = plugin;
        refresh();
    }

    public void refresh() {
        refreshWithout(null);
    }

    /** Bukkit still lists a world while its unload event runs, so the caller names the one to leave out. */
    public void refreshWithout(World unloading) {
        Map<String, Object> section = plugin.configs().config().spawnSection();
        Map<String, Location> next = new HashMap<>();
        for (String key : KEYS) {
            Location location = resolve(section.get(key));
            if (location != null && !location.getWorld().equals(unloading)) {
                next.put(key, location);
            }
        }
        this.locations = Map.copyOf(next);
    }

    public Location auth(boolean registered) {
        return read(authKey(registered));
    }

    public boolean atAuth(Player player, boolean registered) {
        Location target = locations.get(authKey(registered));
        if (target == null || !player.getWorld().equals(target.getWorld())) {
            return false;
        }
        Location current = player.getLocation();
        return AuthSpawn.inPlace(
                current.getX() - target.getX(),
                current.getY() - target.getY(),
                current.getZ() - target.getZ());
    }

    public void teleportAuth(Player player, boolean registered) {
        teleport(player, authKey(registered));
    }

    public boolean teleportAfter(Player player) {
        return plugin.configs().config().teleportAfterAuth() && teleport(player, "after");
    }

    public boolean teleport(Player player, String key) {
        Location location = read(key);
        if (location == null) {
            plugin.getLogger().warning("Spawn '" + key + "' is missing or its world is unavailable");
            return false;
        }
        player.teleportAsync(location);
        return true;
    }

    public void rememberDisplaced(UUID playerId, Location original) {
        if (playerId != null) {
            displaced.put(playerId, original);
        }
    }

    public void forgetDisplaced(UUID playerId) {
        displaced.remove(playerId);
    }

    /** Puts a player back where they would have joined without the pre-spawn placement. */
    public void returnDisplaced(Player player) {
        Location original = displaced.remove(player.getUniqueId());
        if (original != null && original.isWorldLoaded()) {
            player.teleportAsync(original);
        }
    }

    public boolean set(Player player, String key) {
        Location location = player.getLocation();
        File file = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("spawn." + key + ".world", location.getWorld().getName());
        yaml.set("spawn." + key + ".x", location.getX());
        yaml.set("spawn." + key + ".y", location.getY());
        yaml.set("spawn." + key + ".z", location.getZ());
        yaml.set("spawn." + key + ".yaw", location.getYaw());
        yaml.set("spawn." + key + ".pitch", location.getPitch());
        try {
            yaml.save(file);
            plugin.configs().load();
            refresh();
            return true;
        } catch (IOException ex) {
            plugin.getLogger().severe("Unable to save spawn: " + ex.getMessage());
            return false;
        }
    }

    public void delete(String key) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("spawn." + key, null);
        try {
            yaml.save(file);
            plugin.configs().load();
            refresh();
        } catch (IOException ex) {
            plugin.getLogger().severe("Unable to delete spawn: " + ex.getMessage());
        }
    }

    public Location read(String key) {
        Location location = locations.get(key);
        return location == null ? null : location.clone();
    }

    private String authKey(boolean registered) {
        return AuthSpawn.key(plugin.configs().config().separateLoginRegisterSpawns(), registered);
    }

    private static Location resolve(Object section) {
        if (!(section instanceof Map<?, ?> map)) {
            return null;
        }
        Map<String, Object> values = YamlFiles.asMap(map);
        World world = Bukkit.getWorld(String.valueOf(values.getOrDefault("world", "world")));
        if (world == null) {
            return null;
        }
        return new Location(
                world,
                toDouble(values.get("x"), 0.5),
                toDouble(values.get("y"), 64.0),
                toDouble(values.get("z"), 0.5),
                (float) toDouble(values.get("yaw"), 0.0),
                (float) toDouble(values.get("pitch"), 0.0)
        );
    }

    private static double toDouble(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value != null) {
            try {
                return Double.parseDouble(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
