package me.ritanium.riveauth.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class RiveConfig {
    private final Map<String, Object> root;
    private final List<String> warnings = new ArrayList<>();
    private final List<String> restartRequired = new ArrayList<>();

    private final String serverName;
    private final String discord;
    private final boolean debug;
    private final String databaseType;
    private final String databaseHost;
    private final int databasePort;
    private final String databaseName;
    private final String databaseUsername;
    private final String databasePassword;
    private final int databasePoolSize;
    private final String sqliteFile;
    private final boolean premiumEnabled;
    private final boolean premiumAutoLogin;
    private final boolean protectUsernames;
    private final boolean allowOfflineFallback;
    private final int premiumTimeoutMs;
    private final int profileCacheSeconds;
    private final boolean crackedEnabled;
    private final boolean allowUnclaimedPremiumUsernames;
    private final int maxRegistrationsPerIp;
    private final boolean kickPremiumOwner;
    private final boolean notifyAdministrators;
    private final boolean logConflicts;
    private final String premiumHostname;
    private final String crackedHostname;
    private final boolean sessionsEnabled;
    private final int sessionDurationSeconds;
    private final boolean sessionRequireSameIp;
    private final boolean sessionRefreshOnReconnect;
    private final boolean sessionPersistAcrossRestarts;
    private final int passwordMinLength;
    private final int passwordMaxLength;
    private final boolean preventCommonPasswords;
    private final boolean requireComplexity;
    private final int argonMemoryKb;
    private final int argonIterations;
    private final int argonParallelism;
    private final int authTimeoutSeconds;
    private final int reminderIntervalSeconds;
    private final boolean titlesEnabled;
    private final int titleFadeIn;
    private final int titleStay;
    private final int titleFadeOut;
    private final boolean soundsEnabled;
    private final Map<String, String> sounds;
    private final int maximumAttempts;
    private final int loginCooldownSeconds;
    private final boolean restrictMovement;
    private final boolean restrictChat;
    private final boolean restrictCommands;
    private final boolean restrictInventory;
    private final boolean restrictInteractions;
    private final boolean restrictDamage;
    private final boolean restrictItemDrop;
    private final boolean restrictItemPickup;
    private final boolean restrictServerSwitching;
    private final boolean blindness;
    private final boolean hidePlayers;
    private final boolean hideInventory;
    private final boolean restrictCamera;
    private final List<String> allowedCommands;
    private final Set<String> allowedCommandSet;
    private final String authServer;
    private final Boolean thisAuthServer;
    private final String backendServerName;
    private final String defaultServer;
    private final int premiumHoldSeconds;
    private final int sessionHoldSeconds;
    private final boolean returnToPreviousServer;
    private final String sharedSecret;
    private final boolean failClosed;
    private final boolean teleportAfterAuth;
    private final boolean separateLoginRegisterSpawns;
    private final boolean allowAdminSetPassword;
    private final int retentionDays;
    private final boolean auditEnabled;
    private final Map<String, Object> spawnSection;

    public RiveConfig(Map<String, Object> root) {
        this.root = root;
        this.serverName = string("general.server-name", "Minecraft Server");
        this.discord = string("general.discord", "https://discord.gg/YOUR_INVITE");
        this.debug = bool("general.debug", false);
        this.databaseType = string("database.type", "SQLITE").toUpperCase(Locale.ROOT);
        this.databaseHost = string("database.host", "localhost");
        this.databasePort = integer("database.port", 3306);
        this.databaseName = string("database.name", "riveauth");
        this.databaseUsername = string("database.username", "");
        this.databasePassword = string("database.password", "");
        this.databasePoolSize = integer("database.pool-size", 10);
        this.sqliteFile = string("database.sqlite-file", "riveauth.db");
        this.premiumEnabled = bool("premium.enabled", true);
        this.premiumAutoLogin = bool("premium.auto-login", true);
        this.protectUsernames = bool("premium.protect-usernames", true);
        this.allowOfflineFallback = bool("premium.allow-offline-fallback", false);
        this.premiumTimeoutMs = integer("premium.timeout-ms", 8000);
        this.profileCacheSeconds = integer("premium.profile-cache-seconds", 300);
        this.crackedEnabled = bool("cracked.enabled", true);
        this.allowUnclaimedPremiumUsernames = bool("cracked.allow-unclaimed-premium-usernames", true);
        this.maxRegistrationsPerIp = integer("cracked.max-registrations-per-ip", 3);
        this.kickPremiumOwner = bool("conflicts.kick-premium-owner", true);
        this.notifyAdministrators = bool("conflicts.notify-administrators", true);
        this.logConflicts = bool("conflicts.log-conflicts", true);
        this.premiumHostname = string("routing.premium-hostname", "");
        this.crackedHostname = string("routing.cracked-hostname", "cracked.localhost");
        this.sessionsEnabled = bool("sessions.enabled", true);
        this.sessionDurationSeconds = integer("sessions.duration", 28800);
        this.sessionRequireSameIp = bool("sessions.require-same-ip", true);
        this.sessionRefreshOnReconnect = bool("sessions.refresh-on-reconnect", false);
        this.sessionPersistAcrossRestarts = bool("sessions.persist-across-restarts", true);
        this.passwordMinLength = integer("passwords.minimum-length", 8);
        this.passwordMaxLength = integer("passwords.maximum-length", 64);
        this.preventCommonPasswords = bool("passwords.prevent-common-passwords", true);
        this.requireComplexity = bool("passwords.require-complexity", false);
        this.argonMemoryKb = integer("passwords.argon2-memory-kb", 19456);
        this.argonIterations = integer("passwords.argon2-iterations", 3);
        this.argonParallelism = integer("passwords.argon2-parallelism", 1);
        this.authTimeoutSeconds = integer("authentication.timeout", 60);
        this.reminderIntervalSeconds = integer("authentication.reminder-interval", 10);
        this.titlesEnabled = bool("titles.enabled", true);
        this.titleFadeIn = integer("titles.fade-in", 10);
        this.titleStay = integer("titles.stay", 60);
        this.titleFadeOut = integer("titles.fade-out", 10);
        this.soundsEnabled = bool("sounds.enabled", true);
        this.sounds = loadSounds();
        this.maximumAttempts = integer("authentication.maximum-attempts", 5);
        this.loginCooldownSeconds = integer("authentication.cooldown", 300);
        this.restrictMovement = bool("restrictions.movement", true);
        this.restrictChat = bool("restrictions.chat", true);
        this.restrictCommands = bool("restrictions.commands", true);
        this.restrictInventory = bool("restrictions.inventory", true);
        this.restrictInteractions = bool("restrictions.interactions", true);
        this.restrictDamage = bool("restrictions.damage", true);
        this.restrictItemDrop = bool("restrictions.item-drop", true);
        this.restrictItemPickup = bool("restrictions.item-pickup", true);
        this.restrictServerSwitching = bool("restrictions.server-switching", true);
        this.blindness = bool("restrictions.blindness", false);
        this.hidePlayers = bool("restrictions.hide-players", false);
        this.hideInventory = bool("restrictions.hide-inventory", false);
        this.restrictCamera = bool("restrictions.camera", true);
        this.allowedCommands = List.copyOf(strings("restrictions.allowed-commands", List.of(
                "login", "l", "register", "reg"
        )));
        this.allowedCommandSet = Set.copyOf(this.allowedCommands);
        this.authServer = string("network.auth-server", "auth");
        this.thisAuthServer = parseThisAuthServer();
        this.backendServerName = string("network.server-name", "");
        this.defaultServer = string("network.default-server", "lobby");
        this.premiumHoldSeconds = integer("premium.hold-seconds", 3);
        this.sessionHoldSeconds = integer("sessions.hold-seconds", 3);
        this.returnToPreviousServer = bool("network.return-to-previous-server", true);
        this.sharedSecret = string("network.shared-secret", "");
        this.failClosed = bool("network.fail-closed", true);
        this.teleportAfterAuth = bool("spawn.teleport-after-auth", true);
        this.separateLoginRegisterSpawns = bool("spawn.separate-login-register", false);
        this.allowAdminSetPassword = bool("security.allow-admin-setpassword", false);
        this.retentionDays = integer("database.retention-days", 90);
        this.auditEnabled = bool("audit.enabled", true);
        this.spawnSection = YamlFiles.section(root, "spawn");
        validate();
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }

    public List<String> restartRequired() {
        return List.copyOf(restartRequired);
    }

    public String serverName() {
        return serverName;
    }

    public String discord() {
        return discord;
    }

    public boolean debug() {
        return debug;
    }

    public String databaseType() {
        return databaseType;
    }

    public String databaseHost() {
        return databaseHost;
    }

    public int databasePort() {
        return databasePort;
    }

    public String databaseName() {
        return databaseName;
    }

    public String databaseUsername() {
        return databaseUsername;
    }

    public String databasePassword() {
        return databasePassword;
    }

    public int databasePoolSize() {
        return databasePoolSize;
    }

    public String sqliteFile() {
        return sqliteFile;
    }

    public boolean premiumEnabled() {
        return premiumEnabled;
    }

    public boolean premiumAutoLogin() {
        return premiumAutoLogin;
    }

    public boolean protectUsernames() {
        return protectUsernames;
    }

    public boolean allowOfflineFallback() {
        return allowOfflineFallback;
    }

    public int premiumTimeoutMs() {
        return premiumTimeoutMs;
    }

    public int profileCacheSeconds() {
        return profileCacheSeconds;
    }

    public boolean crackedEnabled() {
        return crackedEnabled;
    }

    public boolean allowUnclaimedPremiumUsernames() {
        return allowUnclaimedPremiumUsernames;
    }

    public int maxRegistrationsPerIp() {
        return maxRegistrationsPerIp;
    }

    public boolean kickPremiumOwner() {
        return kickPremiumOwner;
    }

    public boolean notifyAdministrators() {
        return notifyAdministrators;
    }

    public boolean logConflicts() {
        return logConflicts;
    }

    public String premiumHostname() {
        return premiumHostname;
    }

    public String crackedHostname() {
        return crackedHostname;
    }

    public boolean sessionsEnabled() {
        return sessionsEnabled;
    }

    public int sessionDurationSeconds() {
        return sessionDurationSeconds;
    }

    public boolean sessionRequireSameIp() {
        return sessionRequireSameIp;
    }

    public boolean sessionRefreshOnReconnect() {
        return sessionRefreshOnReconnect;
    }

    public boolean sessionPersistAcrossRestarts() {
        return sessionPersistAcrossRestarts;
    }

    public int passwordMinLength() {
        return passwordMinLength;
    }

    public int passwordMaxLength() {
        return passwordMaxLength;
    }

    public boolean preventCommonPasswords() {
        return preventCommonPasswords;
    }

    public boolean requireComplexity() {
        return requireComplexity;
    }

    public int argonMemoryKb() {
        return argonMemoryKb;
    }

    public int argonIterations() {
        return argonIterations;
    }

    public int argonParallelism() {
        return argonParallelism;
    }

    public int authTimeoutSeconds() {
        return authTimeoutSeconds;
    }

    public int reminderIntervalSeconds() {
        return reminderIntervalSeconds;
    }

    public boolean titlesEnabled() {
        return titlesEnabled;
    }

    public int titleFadeIn() {
        return titleFadeIn;
    }

    public int titleStay() {
        return titleStay;
    }

    public int titleFadeOut() {
        return titleFadeOut;
    }

    public boolean soundsEnabled() {
        return soundsEnabled;
    }

    public String sound(String key) {
        if (key == null) {
            return "";
        }
        return sounds.getOrDefault(key, "");
    }

    public int maximumAttempts() {
        return maximumAttempts;
    }

    public int loginCooldownSeconds() {
        return loginCooldownSeconds;
    }

    public boolean restrictMovement() {
        return restrictMovement;
    }

    public boolean restrictChat() {
        return restrictChat;
    }

    public boolean restrictCommands() {
        return restrictCommands;
    }

    public boolean restrictInventory() {
        return restrictInventory;
    }

    public boolean restrictInteractions() {
        return restrictInteractions;
    }

    public boolean restrictDamage() {
        return restrictDamage;
    }

    public boolean restrictItemDrop() {
        return restrictItemDrop;
    }

    public boolean restrictItemPickup() {
        return restrictItemPickup;
    }

    public boolean restrictServerSwitching() {
        return restrictServerSwitching;
    }

    public boolean blindness() {
        return blindness;
    }

    public boolean hidePlayers() {
        return hidePlayers;
    }

    public boolean hideInventory() {
        return hideInventory;
    }

    public boolean restrictCamera() {
        return restrictCamera;
    }

    public List<String> allowedCommands() {
        return allowedCommands;
    }

    public boolean allowedCommand(String label) {
        return label != null && allowedCommandSet.contains(label);
    }

    public String authServer() {
        return authServer;
    }

    /**
     * Paper-only override. {@code true} means this backend is the auth server,
     * {@code false} means it is not. {@code null} means the key is absent.
     */
    public Boolean thisAuthServer() {
        return thisAuthServer;
    }

    public String backendServerName() {
        return backendServerName;
    }

    public String defaultServer() {
        return defaultServer;
    }

    public int premiumHoldSeconds() {
        return premiumHoldSeconds;
    }

    public int sessionHoldSeconds() {
        return sessionHoldSeconds;
    }

    public boolean returnToPreviousServer() {
        return returnToPreviousServer;
    }

    public String sharedSecret() {
        return sharedSecret;
    }

    public boolean failClosed() {
        return failClosed;
    }

    public boolean teleportAfterAuth() {
        return teleportAfterAuth;
    }

    public boolean separateLoginRegisterSpawns() {
        return separateLoginRegisterSpawns;
    }

    public boolean allowAdminSetPassword() {
        return allowAdminSetPassword;
    }

    public int retentionDays() {
        return retentionDays;
    }

    public boolean auditEnabled() {
        return auditEnabled;
    }

    public Map<String, Object> spawnSection() {
        return spawnSection;
    }

    public Map<String, Object> raw() {
        return root;
    }

    private void validate() {
        restartRequired.add("database.type");
        restartRequired.add("database.host");
        restartRequired.add("database.pool-size");
        restartRequired.add("network.shared-secret");
        restartRequired.add("passwords.argon2-memory-kb");
        if (passwordMinLength < 4) {
            warnings.add("passwords.minimum-length is below 4; using configured value anyway is unsafe");
        }
        if (passwordMaxLength < passwordMinLength) {
            warnings.add("passwords.maximum-length is smaller than minimum-length");
        }
        if (sessionDurationSeconds < 60) {
            warnings.add("sessions.duration is unusually short");
        }
        if (authTimeoutSeconds < 10) {
            warnings.add("authentication.timeout is unusually short");
        }
        if (allowOfflineFallback) {
            warnings.add("premium.allow-offline-fallback is enabled; failed premium verification will still not silently become cracked authentication");
        }
        if (!databaseType.equals("SQLITE") && !databaseType.equals("MYSQL") && !databaseType.equals("MARIADB")) {
            warnings.add("database.type must be SQLITE, MYSQL or MARIADB");
        }
        if (sharedSecret.length() < 16) {
            warnings.add("network.shared-secret is missing or too short; Paper backends will fail closed");
        }
        Object rawThisAuthServer = value("network.this-auth-server");
        if (rawThisAuthServer != null && !(rawThisAuthServer instanceof Boolean)) {
            String text = String.valueOf(rawThisAuthServer).trim();
            if (!text.isEmpty() && !"~".equals(text) && !"null".equalsIgnoreCase(text)
                    && !"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                warnings.add("network.this-auth-server must be true or false");
            }
        }
    }

    private Map<String, String> loadSounds() {
        Map<String, String> values = new HashMap<>();
        Object section = value("sounds");
        if (section instanceof Map<?, ?> map) {
            map.forEach((key, raw) -> {
                if (key != null) {
                    values.put(String.valueOf(key), raw == null ? "" : String.valueOf(raw));
                }
            });
        }
        return Map.copyOf(values);
    }

    private Boolean parseThisAuthServer() {
        Object value = value("network.this-auth-server");
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty() || "~".equals(text) || "null".equalsIgnoreCase(text)) {
            return null;
        }
        if ("true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text)) {
            return Boolean.parseBoolean(text);
        }
        return null;
    }

    private String string(String path, String fallback) {
        Object value = value(path);
        return value == null ? fallback : String.valueOf(value);
    }

    private boolean bool(String path, boolean fallback) {
        Object value = value(path);
        if (value instanceof Boolean b) {
            return b;
        }
        if (value != null) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        return fallback;
    }

    private int integer(String path, int fallback) {
        Object value = value(path);
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(String.valueOf(value));
            } catch (NumberFormatException ignored) {
                warnings.add(path + " is not a valid integer");
            }
        }
        return fallback;
    }

    private List<String> strings(String path, List<String> fallback) {
        Object value = value(path);
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                result.add(String.valueOf(item).toLowerCase(Locale.ROOT));
            }
            return result;
        }
        return fallback;
    }

    private Object value(String path) {
        String[] parts = path.split("\\.");
        Object current = root;
        for (String part : parts) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(part);
        }
        return current;
    }
}
