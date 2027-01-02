package me.ritanium.riveauth.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class RiveConfig {
    private final Map<String, Object> root;
    private final List<String> warnings = new ArrayList<>();
    private final List<String> restartRequired = new ArrayList<>();

    public RiveConfig(Map<String, Object> root) {
        this.root = root;
        validate();
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }

    public List<String> restartRequired() {
        return List.copyOf(restartRequired);
    }

    public String serverName() {
        return string("general.server-name", "Minecraft Server");
    }

    public String discord() {
        return string("general.discord", "https://discord.gg/YOUR_INVITE");
    }

    public boolean debug() {
        return bool("general.debug", false);
    }

    public String databaseType() {
        return string("database.type", "SQLITE").toUpperCase(Locale.ROOT);
    }

    public String databaseHost() {
        return string("database.host", "localhost");
    }

    public int databasePort() {
        return integer("database.port", 3306);
    }

    public String databaseName() {
        return string("database.name", "riveauth");
    }

    public String databaseUsername() {
        return string("database.username", "");
    }

    public String databasePassword() {
        return string("database.password", "");
    }

    public int databasePoolSize() {
        return integer("database.pool-size", 10);
    }

    public String sqliteFile() {
        return string("database.sqlite-file", "riveauth.db");
    }

    public boolean premiumEnabled() {
        return bool("premium.enabled", true);
    }

    public boolean premiumAutoLogin() {
        return bool("premium.auto-login", true);
    }

    public boolean protectUsernames() {
        return bool("premium.protect-usernames", true);
    }

    public boolean allowOfflineFallback() {
        return bool("premium.allow-offline-fallback", false);
    }

    public int premiumTimeoutMs() {
        return integer("premium.timeout-ms", 8000);
    }

    public int profileCacheSeconds() {
        return integer("premium.profile-cache-seconds", 300);
    }

    public boolean crackedEnabled() {
        return bool("cracked.enabled", true);
    }

    public boolean allowUnclaimedPremiumUsernames() {
        return bool("cracked.allow-unclaimed-premium-usernames", true);
    }

    public int maxRegistrationsPerIp() {
        return integer("cracked.max-registrations-per-ip", 3);
    }

    public boolean kickPremiumOwner() {
        return bool("conflicts.kick-premium-owner", true);
    }

    public boolean notifyAdministrators() {
        return bool("conflicts.notify-administrators", true);
    }

    public boolean logConflicts() {
        return bool("conflicts.log-conflicts", true);
    }

    public String premiumHostname() {
        return string("routing.premium-hostname", "");
    }

    public String crackedHostname() {
        return string("routing.cracked-hostname", "cracked.localhost");
    }

    public boolean sessionsEnabled() {
        return bool("sessions.enabled", true);
    }

    public int sessionDurationSeconds() {
        return integer("sessions.duration", 28800);
    }

    public boolean sessionRequireSameIp() {
        return bool("sessions.require-same-ip", true);
    }

    public boolean sessionRefreshOnReconnect() {
        return bool("sessions.refresh-on-reconnect", false);
    }

    public boolean sessionPersistAcrossRestarts() {
        return bool("sessions.persist-across-restarts", true);
    }

    public int passwordMinLength() {
        return integer("passwords.minimum-length", 8);
    }

    public int passwordMaxLength() {
        return integer("passwords.maximum-length", 64);
    }

    public boolean preventCommonPasswords() {
        return bool("passwords.prevent-common-passwords", true);
    }

    public boolean requireComplexity() {
        return bool("passwords.require-complexity", false);
    }

    public int argonMemoryKb() {
        return integer("passwords.argon2-memory-kb", 19456);
    }

    public int argonIterations() {
        return integer("passwords.argon2-iterations", 3);
    }

    public int argonParallelism() {
        return integer("passwords.argon2-parallelism", 1);
    }

    public int authTimeoutSeconds() {
        return integer("authentication.timeout", 60);
    }

    public int reminderIntervalSeconds() {
        return integer("authentication.reminder-interval", 10);
    }

    public boolean titlesEnabled() {
        return bool("titles.enabled", true);
    }

    public int titleFadeIn() {
        return integer("titles.fade-in", 10);
    }

    public int titleStay() {
        return integer("titles.stay", 60);
    }

    public int titleFadeOut() {
        return integer("titles.fade-out", 10);
    }

    public boolean soundsEnabled() {
        return bool("sounds.enabled", true);
    }

    public String sound(String key) {
        return string("sounds." + key, "");
    }

    public int maximumAttempts() {
        return integer("authentication.maximum-attempts", 5);
    }

    public int loginCooldownSeconds() {
        return integer("authentication.cooldown", 300);
    }

    public boolean restrictMovement() {
        return bool("restrictions.movement", true);
    }

    public boolean restrictChat() {
        return bool("restrictions.chat", true);
    }

    public boolean restrictCommands() {
        return bool("restrictions.commands", true);
    }

    public boolean restrictInventory() {
        return bool("restrictions.inventory", true);
    }

    public boolean restrictInteractions() {
        return bool("restrictions.interactions", true);
    }

    public boolean restrictDamage() {
        return bool("restrictions.damage", true);
    }

    public boolean restrictItemDrop() {
        return bool("restrictions.item-drop", true);
    }

    public boolean restrictItemPickup() {
        return bool("restrictions.item-pickup", true);
    }

    public boolean restrictServerSwitching() {
        return bool("restrictions.server-switching", true);
    }

    public boolean blindness() {
        return bool("restrictions.blindness", false);
    }

    public boolean hidePlayers() {
        return bool("restrictions.hide-players", false);
    }

    public boolean hideInventory() {
        return bool("restrictions.hide-inventory", false);
    }

    public boolean restrictCamera() {
        return bool("restrictions.camera", true);
    }

    public List<String> allowedCommands() {
        return strings("restrictions.allowed-commands", List.of(
                "login", "l", "register", "reg"
        ));
    }

    public String authServer() {
        return string("network.auth-server", "auth");
    }

    /**
     * Paper-only override. {@code true} means this backend is the auth server,
     * {@code false} means it is not. {@code null} means the key is absent.
     */
    public Boolean thisAuthServer() {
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

    public String backendServerName() {
        return string("network.server-name", "");
    }

    public String defaultServer() {
        return string("network.default-server", "lobby");
    }

    public int premiumHoldSeconds() {
        return integer("premium.hold-seconds", 3);
    }

    public int sessionHoldSeconds() {
        return integer("sessions.hold-seconds", 3);
    }

    public boolean returnToPreviousServer() {
        return bool("network.return-to-previous-server", true);
    }

    public String sharedSecret() {
        return string("network.shared-secret", "");
    }

    public boolean failClosed() {
        return bool("network.fail-closed", true);
    }

    public boolean teleportAfterAuth() {
        return bool("spawn.teleport-after-auth", true);
    }

    public boolean separateLoginRegisterSpawns() {
        return bool("spawn.separate-login-register", false);
    }

    public boolean allowAdminSetPassword() {
        return bool("security.allow-admin-setpassword", false);
    }

    public int retentionDays() {
        return integer("database.retention-days", 90);
    }

    public boolean auditEnabled() {
        return bool("audit.enabled", true);
    }

    public Map<String, Object> spawnSection() {
        return YamlFiles.section(root, "spawn");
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
        if (passwordMinLength() < 4) {
            warnings.add("passwords.minimum-length is below 4; using configured value anyway is unsafe");
        }
        if (passwordMaxLength() < passwordMinLength()) {
            warnings.add("passwords.maximum-length is smaller than minimum-length");
        }
        if (sessionDurationSeconds() < 60) {
            warnings.add("sessions.duration is unusually short");
        }
        if (authTimeoutSeconds() < 10) {
            warnings.add("authentication.timeout is unusually short");
        }
        if (allowOfflineFallback()) {
            warnings.add("premium.allow-offline-fallback is enabled; failed premium verification will still not silently become cracked authentication");
        }
        String type = databaseType();
        if (!type.equals("SQLITE") && !type.equals("MYSQL") && !type.equals("MARIADB")) {
            warnings.add("database.type must be SQLITE, MYSQL or MARIADB");
        }
        if (sharedSecret().length() < 16) {
            warnings.add("network.shared-secret is missing or too short; Paper backends will fail closed");
        }
        Object thisAuthServer = value("network.this-auth-server");
        if (thisAuthServer != null && !(thisAuthServer instanceof Boolean)) {
            String text = String.valueOf(thisAuthServer).trim();
            if (!text.isEmpty() && !"~".equals(text) && !"null".equalsIgnoreCase(text)
                    && !"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                warnings.add("network.this-auth-server must be true or false");
            }
        }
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

    @SuppressWarnings("unchecked")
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
