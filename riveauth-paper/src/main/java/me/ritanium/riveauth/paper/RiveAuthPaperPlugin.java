package me.ritanium.riveauth.paper;

import me.ritanium.riveauth.RiveAuthVersion;
import me.ritanium.riveauth.api.AccountType;
import me.ritanium.riveauth.auth.challenge.AuthChallenge;
import me.ritanium.riveauth.auth.session.AuthSpawn;
import me.ritanium.riveauth.auth.session.JoinPresentation;
import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.network.AuthServerRole;
import me.ritanium.riveauth.network.AuthStatePayload;
import me.ritanium.riveauth.network.MessageTypes;
import me.ritanium.riveauth.security.NetworkCrypto;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import me.ritanium.riveauth.network.DisplayNamePayload;
import me.ritanium.riveauth.paper.auth.PaperAuthState;
import me.ritanium.riveauth.paper.command.PaperCommands;
import me.ritanium.riveauth.paper.listener.AuthSpawnListener;
import me.ritanium.riveauth.paper.listener.RestrictionListener;
import me.ritanium.riveauth.paper.service.BackendNameStore;
import me.ritanium.riveauth.paper.service.DisplayNameService;
import me.ritanium.riveauth.paper.service.SpawnManager;

public final class RiveAuthPaperPlugin extends JavaPlugin implements Listener, PluginMessageListener {
    private final Map<UUID, PaperAuthState> states = new ConcurrentHashMap<>();
    private final Map<UUID, ItemStack[]> hiddenInventories = new ConcurrentHashMap<>();
    private final Map<UUID, ItemStack[]> hiddenArmor = new ConcurrentHashMap<>();

    private ConfigService configs;
    private NetworkCrypto crypto;
    private SpawnManager spawns;
    private JulLogger logger;
    private DisplayNameService displayNames;
    private PaperCommands commands;
    private BackendNameStore backendNames;
    private volatile String reportedBackendName = "";
    private volatile Boolean lastLoggedAuthServer;

    @Override
    public void onEnable() {
        this.logger = new JulLogger(getLogger(), false);
        this.configs = new ConfigService(getDataFolder().toPath(), logger);
        try {
            configs.load();
        } catch (Exception ex) {
            getLogger().severe("Unable to load RiveAuth configuration: " + ex.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (configs.config().sharedSecret().length() < 16) {
            getLogger().severe("network.shared-secret is missing. Paper will fail closed.");
        } else {
            this.crypto = new NetworkCrypto(configs.config().sharedSecret());
        }
        this.backendNames = new BackendNameStore(this);
        this.spawns = new SpawnManager(this);
        this.displayNames = new DisplayNameService(this);
        this.displayNames.start();
        getServer().getMessenger().registerIncomingPluginChannel(this, MessageTypes.CHANNEL, this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, MessageTypes.CHANNEL);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new RestrictionListener(this), this);
        getServer().getPluginManager().registerEvents(new AuthSpawnListener(this, spawns), this);
        this.commands = new PaperCommands(this);
        getServer().getPluginManager().registerEvents(commands, this);
        for (String name : new String[]{"riveauth"}) {
            if (getCommand(name) != null) {
                getCommand(name).setExecutor(commands);
                getCommand(name).setTabCompleter(commands);
            }
        }
        Bukkit.getScheduler().runTaskTimer(this, this::enforceTimeouts, 20L, 20L);
        getLogger().info("RiveAuth " + RiveAuthVersion.VERSION + " enabled on Paper");
        logAuthServerRole();
    }

    @Override
    public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            restore(player);
        }
        states.clear();
        hiddenInventories.clear();
        hiddenArmor.clear();
        if (displayNames != null) {
            displayNames.stop();
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!MessageTypes.CHANNEL.equals(channel)) {
            return;
        }
        if (crypto == null) {
            if (authServer()) {
                player.kick(configs.messages().kick("error.database", placeholders(player)));
            }
            return;
        }
        NetworkCrypto.VerifiedMessage verified = crypto.verify(message, player.getUniqueId());
        if (!verified.valid()) {
            getLogger().warning("Rejected unauthenticated plugin message for " + player.getName() + ": " + verified.reason());
            return;
        }
        if (verified.type() == MessageTypes.AUTH_STATE) {
            AuthStatePayload payload = AuthStatePayload.decode(verified.payload());
            PaperAuthState state = states.computeIfAbsent(player.getUniqueId(), PaperAuthState::new);
            boolean wasAuthenticated = state.authenticated();
            boolean wasConfirmed = state.confirmed();
            state.apply(
                    payload.authenticated(),
                    payload.registered(),
                    payload.accountType(),
                    payload.holdRestrictions(),
                    payload.mustChangePassword()
            );
            Bukkit.getScheduler().runTask(this, () -> {
                rememberBackendName(payload.serverName());
                applyState(player, state, wasAuthenticated, wasConfirmed);
            });
        } else if (verified.type() == MessageTypes.SPAWN_COMMAND) {
            String command = new String(verified.payload(), StandardCharsets.UTF_8);
            Bukkit.getScheduler().runTask(this, () -> handleSpawnCommand(player, command));
        } else if (verified.type() == MessageTypes.DISPLAY_REQUEST) {
            try {
                java.util.UUID requestId = me.ritanium.riveauth.network.DisplayNamePayload.decodeRequest(verified.payload());
                if (requestId != null) {
                    Bukkit.getScheduler().runTask(this, () -> displayNames.reply(player, requestId));
                }
            } catch (RuntimeException ex) {
                getLogger().warning("Ignored display name request for " + player.getName());
            }
        } else if (verified.type() == MessageTypes.DISPLAY_LOOKUP) {
            try {
                me.ritanium.riveauth.network.DisplayNamePayload.Lookup lookup =
                        me.ritanium.riveauth.network.DisplayNamePayload.decodeLookup(verified.payload());
                if (lookup != null) {
                    Bukkit.getScheduler().runTask(this, () -> displayNames.replyLookup(
                            player, lookup.requestId(), lookup.playerId(), lookup.username()));
                }
            } catch (RuntimeException ex) {
                getLogger().warning("Ignored display name lookup for " + player.getName());
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        states.put(player.getUniqueId(), new PaperAuthState(player.getUniqueId()));
        if (authServer()) {
            applyRestrictions(player);
        }
        requestAuthState(player);
        displayNames.refresh(player);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            PaperAuthState state = states.get(player.getUniqueId());
            if (state != null && !state.authenticated() && configs.config().failClosed() && authServer()) {
                applyRestrictions(player);
                // A confirmed state was already placed by applyState.
                boolean loginSpawn = usesLoginSpawn(player);
                if (!state.confirmed() && !spawns.atAuth(player, loginSpawn)) {
                    spawns.teleportAuth(player, loginSpawn);
                }
                if (JoinPresentation.paperSendsJoinPrompt()
                        && state.confirmed() && !state.premium() && !state.prompted()) {
                    showPrompt(player, state.registered());
                    state.markPrompted();
                }
            }
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        savePreviousLocation(player);
        restore(player);
        states.remove(player.getUniqueId());
        hiddenInventories.remove(player.getUniqueId());
        hiddenArmor.remove(player.getUniqueId());
        displayNames.forget(player.getUniqueId());
    }

    public boolean restricted(Player player) {
        if (!authServer()) {
            return false;
        }
        PaperAuthState state = states.get(player.getUniqueId());
        return state == null || !state.authenticated() || state.holdRestrictions();
    }

    public boolean authenticated(Player player) {
        PaperAuthState state = states.get(player.getUniqueId());
        return state != null && state.authenticated();
    }

    public boolean registered(Player player) {
        PaperAuthState state = states.get(player.getUniqueId());
        return state != null && state.registered();
    }

    public boolean mustChangePassword(Player player) {
        PaperAuthState state = states.get(player.getUniqueId());
        return state != null && state.mustChangePassword();
    }

    public boolean authServer() {
        return AuthServerRole.isAuthServer(
                configs.config().thisAuthServer(),
                localServerName(),
                configs.config().authServer()
        );
    }

    /** Safe to call from Paper's configuration threads. */
    public boolean placesPlayersBeforeSpawn() {
        String name = localServerName();
        return AuthSpawn.placeBeforeSpawn(
                configs.config().thisAuthServer(),
                name.isBlank() ? backendNames.remembered() : name,
                configs.config().authServer()
        );
    }

    /**
     * Whether the login location applies rather than the register one. Without
     * an unauthenticated state from Velocity, this must match the guess made
     * before spawn so that the player is not moved between the two.
     */
    public boolean usesLoginSpawn(Player player) {
        PaperAuthState state = states.get(player.getUniqueId());
        if (state != null && state.confirmed() && !state.authenticated()) {
            return state.registered();
        }
        return player.hasPlayedBefore();
    }

    public void onConfigReloaded() {
        spawns.refresh();
        logAuthServerRole();
        if (!authServer()) {
            releaseGameplayLocks();
        }
    }

    public ConfigService configs() {
        return configs;
    }

    public SpawnManager spawns() {
        return spawns;
    }

    public NetworkCrypto crypto() {
        return crypto;
    }

    public DisplayNameService displayNames() {
        return displayNames;
    }

    public Map<String, String> placeholders(Player player) {
        return placeholders(player, Map.of());
    }

    public Map<String, String> placeholders(Player player, Map<String, String> extra) {
        Map<String, String> values = new HashMap<>();
        values.put("player", player == null ? "" : player.getName());
        values.put("username", player == null ? "" : player.getName());
        values.put("displayname", player == null ? "" : displayNames.current(player));
        values.put("uuid", player == null ? "" : player.getUniqueId().toString());
        values.put("discord", configs.config().discord());
        values.put("version", RiveAuthVersion.VERSION);
        values.put("server", configs.config().authServer());
        values.putAll(extra);
        return values;
    }

    private void applyState(Player player, PaperAuthState state, boolean wasAuthenticated, boolean wasConfirmed) {
        if (!player.isOnline()) {
            return;
        }
        boolean loginSpawn = usesLoginSpawn(player);
        AuthSpawn.Move move = AuthSpawn.onAuthState(
                authServer(), state.authenticated(), state.holdRestrictions(),
                !wasConfirmed, wasAuthenticated, spawns.atAuth(player, loginSpawn));
        if (!JoinPresentation.paperAuthPresentation(authServer())) {
            restore(player);
            if (move == AuthSpawn.Move.RETURN) {
                spawns.returnDisplaced(player);
            }
            player.updateCommands();
            byte[] confirm = crypto.sign(MessageTypes.AUTH_CONFIRM, player.getUniqueId(), new byte[]{1});
            player.sendPluginMessage(this, MessageTypes.CHANNEL, confirm);
            return;
        }
        if (state.authenticated() && state.holdRestrictions() && authServer()) {
            applyRestrictions(player);
            if (move == AuthSpawn.Move.AUTH) {
                spawns.teleportAuth(player, loginSpawn);
            }
            if (!wasAuthenticated) {
                playJoinFeedback(player, state.premium());
            }
        } else if (state.authenticated()) {
            restore(player);
            if (!wasAuthenticated) {
                if (authServer()) {
                    boolean moved = !state.premium()
                            && (restorePreviousLocation(player) || spawns.teleportAfter(player));
                    if (!moved && move == AuthSpawn.Move.RETURN) {
                        spawns.returnDisplaced(player);
                    }
                    playJoinFeedback(player, state.premium());
                }
            }
        } else if (authServer()) {
            applyRestrictions(player);
            if (move == AuthSpawn.Move.AUTH) {
                spawns.teleportAuth(player, loginSpawn);
            }
            if (JoinPresentation.paperSendsJoinPrompt()
                    && !state.premium()
                    && AuthChallenge.shouldPrompt(state.authenticated(), wasConfirmed, wasAuthenticated)
                    && !state.prompted()) {
                showPrompt(player, state.registered());
                state.markPrompted();
            }
        } else {
            restore(player);
        }
        player.updateCommands();
        byte[] confirm = crypto.sign(MessageTypes.AUTH_CONFIRM, player.getUniqueId(), new byte[]{1});
        player.sendPluginMessage(this, MessageTypes.CHANNEL, confirm);
    }

    private void playJoinFeedback(Player player, boolean premium) {
        playConfiguredSound(player, "success");
        if (!AuthChallenge.showTitle(configs.config())) {
            return;
        }
        String title = premium ? "titles.premium-title" : "titles.success-title";
        String subtitle = premium ? "titles.premium-subtitle" : "titles.success-subtitle";
        player.showTitle(Title.title(
                configs.messages().component(title, placeholders(player)),
                configs.messages().component(subtitle, placeholders(player)),
                titleTimes(2)
        ));
    }

    private void applyRestrictions(Player player) {
        if (!authServer()) {
            return;
        }
        player.setInvulnerable(true);
        player.setCollidable(false);
        if (configs.config().blindness()) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 60 * 10, 1, false, false, false));
        }
        if (configs.config().hidePlayers()) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.equals(player)) {
                    player.hidePlayer(this, other);
                    other.hidePlayer(this, player);
                }
            }
        }
        if (configs.config().hideInventory() && !hiddenInventories.containsKey(player.getUniqueId())) {
            hiddenInventories.put(player.getUniqueId(), player.getInventory().getContents());
            hiddenArmor.put(player.getUniqueId(), player.getInventory().getArmorContents());
            player.getInventory().clear();
        }
    }

    private void restore(Player player) {
        player.setInvulnerable(false);
        player.setCollidable(true);
        player.removePotionEffect(PotionEffectType.BLINDNESS);
        for (Player other : Bukkit.getOnlinePlayers()) {
            player.showPlayer(this, other);
            other.showPlayer(this, player);
        }
        ItemStack[] contents = hiddenInventories.remove(player.getUniqueId());
        ItemStack[] armor = hiddenArmor.remove(player.getUniqueId());
        if (contents != null) {
            player.getInventory().setContents(contents);
        }
        if (armor != null) {
            player.getInventory().setArmorContents(armor);
        }
    }

    private void showPrompt(Player player, boolean registered) {
        if (AuthChallenge.showTitle(configs.config())) {
            player.showTitle(Title.title(
                    configs.messages().component(AuthChallenge.titleKey(registered), placeholders(player)),
                    configs.messages().component(AuthChallenge.subtitleKey(registered), placeholders(player)),
                    titleTimes(3)
            ));
        }
        Component message = configs.messages().component(AuthChallenge.requiredKey(registered), placeholders(player));
        player.sendMessage(message);
        if (AuthChallenge.showActionBar(configs.config())) {
            player.sendActionBar(message);
        }
        playConfiguredSound(player, "reminder");
    }

    private Title.Times titleTimes(int staySeconds) {
        var config = configs.config();
        return Title.Times.times(
                Duration.ofMillis(Math.max(0, config.titleFadeIn()) * 50L),
                Duration.ofSeconds(staySeconds),
                Duration.ofMillis(Math.max(0, config.titleFadeOut()) * 50L)
        );
    }

    private void playConfiguredSound(Player player, String key) {
        if (!authServer() || !JoinPresentation.soundsEnabled(configs.config())) {
            return;
        }
        String sound = JoinPresentation.sound(configs.config(), key);
        if (!sound.isBlank()) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (player.isOnline()) {
                    player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
                }
            });
        }
    }

    private boolean restorePreviousLocation(Player player) {
        if (!configs.config().returnToPreviousServer()) {
            return false;
        }
        java.io.File file = new java.io.File(getDataFolder(), "locations.yml");
        org.bukkit.configuration.file.YamlConfiguration yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        String path = player.getUniqueId().toString();
        if (!yaml.contains(path + ".world")) {
            return false;
        }
        org.bukkit.World world = Bukkit.getWorld(yaml.getString(path + ".world", "world"));
        if (world == null) {
            return false;
        }
        player.teleportAsync(new org.bukkit.Location(
                world,
                yaml.getDouble(path + ".x"),
                yaml.getDouble(path + ".y"),
                yaml.getDouble(path + ".z"),
                (float) yaml.getDouble(path + ".yaw"),
                (float) yaml.getDouble(path + ".pitch")
        ));
        return true;
    }

    private void savePreviousLocation(Player player) {
        if (!authServer() || restricted(player)) {
            return;
        }
        java.io.File file = new java.io.File(getDataFolder(), "locations.yml");
        org.bukkit.configuration.file.YamlConfiguration yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        String path = player.getUniqueId().toString();
        yaml.set(path + ".world", player.getWorld().getName());
        yaml.set(path + ".x", player.getLocation().getX());
        yaml.set(path + ".y", player.getLocation().getY());
        yaml.set(path + ".z", player.getLocation().getZ());
        yaml.set(path + ".yaw", player.getLocation().getYaw());
        yaml.set(path + ".pitch", player.getLocation().getPitch());
        try {
            yaml.save(file);
        } catch (java.io.IOException ex) {
            getLogger().warning("Unable to save previous location: " + ex.getMessage());
        }
    }

    private void requestAuthState(Player player) {
        if (crypto == null) {
            return;
        }
        byte[] request = crypto.sign(MessageTypes.AUTH_REQUEST, player.getUniqueId(), new byte[]{1});
        player.sendPluginMessage(this, MessageTypes.CHANNEL, request);
    }

    private void handleSpawnCommand(Player player, String command) {
        String[] args = command.split(" ");
        if (args.length == 0) {
            return;
        }
        if (args[0].equalsIgnoreCase("afterauth")) {
            if (authServer()) {
                spawns.teleportAfter(player);
            }
            return;
        }
        commands.onCommand(player, getCommand("riveauth"), "riveauth", args);
    }

    private void enforceTimeouts() {
        long timeoutMs = configs.config().authTimeoutSeconds() * 1000L;
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            PaperAuthState state = states.get(player.getUniqueId());
            if (state == null) {
                continue;
            }
            if (authServer() && restricted(player) && configs.config().failClosed()
                    && (state.authenticated() || now - state.lastUpdate() > timeoutMs + 5_000L)) {
                // Keep restrictions in place; Velocity owns the kick timeout.
                applyRestrictions(player);
            }
        }
    }

    private void rememberBackendName(String serverName) {
        if (serverName == null || serverName.isBlank()) {
            return;
        }
        String next = serverName.trim();
        if (next.equalsIgnoreCase(reportedBackendName)) {
            return;
        }
        reportedBackendName = next;
        backendNames.remember(next);
        logAuthServerRole();
        if (!authServer()) {
            releaseGameplayLocks();
        }
    }

    private String localServerName() {
        String configured = configs.config().backendServerName();
        if (configured != null && !configured.isBlank()) {
            return configured.trim();
        }
        return reportedBackendName == null ? "" : reportedBackendName;
    }

    private void releaseGameplayLocks() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            restore(player);
        }
    }

    private void logAuthServerRole() {
        boolean auth = authServer();
        if (lastLoggedAuthServer != null && lastLoggedAuthServer == auth) {
            return;
        }
        lastLoggedAuthServer = auth;
        if (auth) {
            getLogger().info("This backend is the authentication server. Unauthenticated players stay restricted here.");
        } else {
            getLogger().info("This backend is not the authentication server. Display-name lookups stay enabled; movement is not restricted.");
        }
    }
}
