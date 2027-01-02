package me.ritanium.riveauth.config;

import me.ritanium.riveauth.log.RiveLogger;
import me.ritanium.riveauth.security.NetworkCrypto;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ConfigService {
    private static final String[] PREVIOUS_MESSAGES = {
            "/messages-v1.yml",
            "/messages-v3.yml",
            "/messages-v4.yml",
            "/messages-v5.yml",
            "/messages-v6.yml",
            "/messages-v7.yml",
            "/messages-v8.yml",
            "/messages-v9.yml",
            "/messages-v10.yml"
    };
    private static final String BROKEN_SERVER_SET =
            "{prefix} <greenSet <gold>{reason}<green> to <gold>{server}<green>.";

    private final Path dataDirectory;
    private final RiveLogger logger;
    private volatile RiveConfig config;
    private volatile Messages messages;

    public ConfigService(Path dataDirectory, RiveLogger logger) {
        this.dataDirectory = dataDirectory;
        this.logger = logger;
    }

    public void load() throws IOException {
        Files.createDirectories(dataDirectory);
        Path configPath = dataDirectory.resolve("config.yml");
        Path messagesPath = dataDirectory.resolve("messages.yml");
        YamlFiles.copyResourceIfMissing("/config.yml", configPath);
        YamlFiles.copyResourceIfMissing("/messages.yml", messagesPath);
        Map<String, Object> configMap = YamlFiles.load(configPath);
        ensureSecret(configPath, configMap);
        mergeMissingMessages(messagesPath);
        this.config = new RiveConfig(configMap);
        this.messages = new Messages(YamlFiles.load(messagesPath));
        for (String warning : config.warnings()) {
            logger.warn(warning);
        }
        logger.setDebug(config.debug());
    }

    public void reloadMessagesAndSafeConfig() throws IOException {
        Path configPath = dataDirectory.resolve("config.yml");
        Path messagesPath = dataDirectory.resolve("messages.yml");
        Map<String, Object> configMap = YamlFiles.load(configPath);
        RiveConfig next = new RiveConfig(configMap);
        if (!next.databaseType().equals(config.databaseType())
                || !next.databaseHost().equals(config.databaseHost())
                || next.databasePort() != config.databasePort()
                || !next.databaseName().equals(config.databaseName())
                || next.databasePoolSize() != config.databasePoolSize()
                || !next.sharedSecret().equals(config.sharedSecret())
                || next.argonMemoryKb() != config.argonMemoryKb()) {
            logger.warn("Restart-required settings changed; keeping previous database, hashing and secret values until restart.");
        }
        this.config = next;
        mergeMissingMessages(messagesPath);
        this.messages = new Messages(YamlFiles.load(messagesPath));
        logger.setDebug(config.debug());
    }

    public RiveConfig config() {
        return config;
    }

    public Messages messages() {
        return messages;
    }

    public Path dataDirectory() {
        return dataDirectory;
    }

    public void setNetworkServer(String key, String server) throws IOException {
        Path configPath = dataDirectory.resolve("config.yml");
        Map<String, Object> configMap = YamlFiles.load(configPath);
        Map<String, Object> network = YamlFiles.asMap(configMap.get("network"));
        network.put(key, server);
        configMap.put("network", network);
        YamlFiles.save(configPath, configMap);
        this.config = new RiveConfig(configMap);
    }

    private void mergeMissingMessages(Path messagesPath) throws IOException {
        Map<String, Object> defaults = YamlFiles.loadResource("/messages.yml");
        Map<String, Object> current = YamlFiles.load(messagesPath);
        boolean changed = false;
        int revision = detectRevision(current);
        for (String previousResource : PREVIOUS_MESSAGES) {
            Map<String, Object> previous = loadPreviousMessages(previousResource);
            if (resourceRevision(previousResource, previous) < revision) {
                continue;
            }
            changed |= migrate(previous, defaults, current);
            changed |= removeObsoleteDefaults(previous, defaults, current);
        }
        changed |= merge(defaults, current);
        changed |= repairBrokenServerSet(defaults, current);
        changed |= removeResetPasswordHelp(current);
        if (changed) {
            YamlFiles.save(messagesPath, current);
            logger.info("Updated messages.yml with new defaults while keeping custom edits.");
        }
    }

    static int detectRevision(Map<String, Object> current) {
        int revision = readRevision(current);
        Map<String, Object> admin = YamlFiles.asMap(current.get("admin"));
        if (admin.containsKey("delete-console") || admin.containsKey("unregister-success")) {
            revision = Math.max(revision, 7);
        }
        if (admin.containsKey("lock-success") && !admin.containsKey("lock-already")) {
            revision = Math.max(revision, 8);
        }
        if (admin.containsKey("lock-already") || admin.containsKey("accounts-footer")) {
            revision = Math.max(revision, 9);
        }
        if (admin.containsKey("search-header") || admin.containsKey("search-footer")
                || admin.containsKey("premium-list-footer") || admin.containsKey("session-footer")) {
            revision = Math.max(revision, 10);
        }
        Map<String, Object> error = YamlFiles.asMap(current.get("error"));
        if (error.containsKey("nothing-to-cancel") || admin.containsKey("setpassword-same")
                || admin.containsKey("clearattempts-missing")) {
            revision = Math.max(revision, 11);
        }
        return revision;
    }

    static int resourceRevision(String resource, Map<String, Object> previous) {
        int stored = readRevision(previous);
        if (stored > 0) {
            return stored;
        }
        if (resource != null && resource.contains("messages-v1")) {
            return 1;
        }
        return 0;
    }

    private static int readRevision(Map<String, Object> current) {
        if (current == null) {
            return 0;
        }
        Object raw = current.get("messages-revision");
        if (raw instanceof Number number) {
            return number.intValue();
        }
        if (raw == null) {
            return 0;
        }
        try {
            return Integer.parseInt(String.valueOf(raw).trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static Map<String, Object> loadPreviousMessages(String resource) {
        try {
            return YamlFiles.loadResource(resource);
        } catch (IOException ex) {
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    static boolean migrate(Map<String, Object> previous, Map<String, Object> defaults, Map<String, Object> current) {
        boolean changed = false;
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            Object next = entry.getValue();
            Object existing = current.get(entry.getKey());
            Object old = previous.get(entry.getKey());
            if (next instanceof Map<?, ?> defaultSection) {
                Map<String, Object> currentSection = existing instanceof Map<?, ?>
                        ? YamlFiles.asMap(existing)
                        : new java.util.LinkedHashMap<>();
                Map<String, Object> previousSection = old instanceof Map<?, ?> ? YamlFiles.asMap(old) : Map.of();
                if (migrate(previousSection, YamlFiles.asMap(defaultSection), currentSection)) {
                    current.put(entry.getKey(), currentSection);
                    changed = true;
                } else if (!(existing instanceof Map<?, ?>)) {
                    current.put(entry.getKey(), currentSection);
                    changed = true;
                }
            } else if (existing != null && same(existing, old) && !same(existing, next)) {
                current.put(entry.getKey(), copy(next));
                changed = true;
            }
        }
        return changed;
    }

    @SuppressWarnings("unchecked")
    static boolean merge(Map<String, Object> defaults, Map<String, Object> current) {
        boolean changed = false;
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            Object existing = current.get(entry.getKey());
            if (existing == null) {
                current.put(entry.getKey(), copy(entry.getValue()));
                changed = true;
            } else if (entry.getValue() instanceof Map<?, ?> defaultSection && existing instanceof Map<?, ?>) {
                Map<String, Object> currentSection = YamlFiles.asMap(existing);
                if (merge(YamlFiles.asMap(defaultSection), currentSection)) {
                    current.put(entry.getKey(), currentSection);
                    changed = true;
                }
            }
        }
        return changed;
    }

    static boolean removeObsoleteDefaults(Map<String, Object> previous, Map<String, Object> defaults, Map<String, Object> current) {
        boolean changed = false;
        Iterator<Map.Entry<String, Object>> iterator = current.entrySet().iterator();
        List<String> remove = new ArrayList<>();
        while (iterator.hasNext()) {
            Map.Entry<String, Object> entry = iterator.next();
            if (defaults.containsKey(entry.getKey())) {
                Object currentValue = entry.getValue();
                Object defaultValue = defaults.get(entry.getKey());
                Object previousValue = previous.get(entry.getKey());
                if (currentValue instanceof Map<?, ?> && defaultValue instanceof Map<?, ?>) {
                    Map<String, Object> currentSection = YamlFiles.asMap(currentValue);
                    Map<String, Object> previousSection = previousValue instanceof Map<?, ?>
                            ? YamlFiles.asMap(previousValue)
                            : Map.of();
                    if (removeObsoleteDefaults(previousSection, YamlFiles.asMap(defaultValue), currentSection)) {
                        current.put(entry.getKey(), currentSection);
                        changed = true;
                    }
                }
                continue;
            }
            if (previous.containsKey(entry.getKey()) && same(entry.getValue(), previous.get(entry.getKey()))) {
                remove.add(entry.getKey());
            }
        }
        for (String key : remove) {
            current.remove(key);
            changed = true;
        }
        return changed;
    }

    static boolean removeResetPasswordHelp(Map<String, Object> current) {
        Map<String, Object> help = YamlFiles.asMap(current.get("help"));
        Object admin = help.get("admin");
        if (!(admin instanceof List<?> lines)) {
            return false;
        }
        List<Object> kept = new ArrayList<>();
        boolean changed = false;
        for (Object line : lines) {
            if (String.valueOf(line).contains("resetpassword")) {
                changed = true;
                continue;
            }
            kept.add(line);
        }
        if (!changed) {
            return false;
        }
        help.put("admin", kept);
        current.put("help", help);
        return true;
    }

    static boolean repairBrokenServerSet(Map<String, Object> defaults, Map<String, Object> current) {
        Map<String, Object> admin = YamlFiles.asMap(current.get("admin"));
        Object existing = admin.get("server-set");
        if (existing == null || !BROKEN_SERVER_SET.equals(String.valueOf(existing))) {
            return false;
        }
        Object next = YamlFiles.asMap(defaults.get("admin")).get("server-set");
        if (next == null) {
            return false;
        }
        admin.put("server-set", copy(next));
        current.put("admin", admin);
        return true;
    }

    static boolean same(Object left, Object right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        if (left instanceof Map<?, ?> leftMap && right instanceof Map<?, ?> rightMap) {
            Map<String, Object> a = YamlFiles.asMap(leftMap);
            Map<String, Object> b = YamlFiles.asMap(rightMap);
            if (a.size() != b.size()) {
                return false;
            }
            for (Map.Entry<String, Object> entry : a.entrySet()) {
                if (!same(entry.getValue(), b.get(entry.getKey()))) {
                    return false;
                }
            }
            return true;
        }
        if (left instanceof List<?> leftList && right instanceof List<?> rightList) {
            if (leftList.size() != rightList.size()) {
                return false;
            }
            for (int i = 0; i < leftList.size(); i++) {
                if (!same(leftList.get(i), rightList.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return Objects.equals(String.valueOf(left), String.valueOf(right));
    }

    @SuppressWarnings("unchecked")
    private static Object copy(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new java.util.LinkedHashMap<>();
            map.forEach((k, v) -> copy.put(String.valueOf(k), copy(v)));
            return copy;
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>();
            for (Object item : list) {
                copy.add(copy(item));
            }
            return copy;
        }
        return value;
    }

    private void ensureSecret(Path configPath, Map<String, Object> configMap) throws IOException {
        Map<String, Object> network = YamlFiles.asMap(configMap.get("network"));
        Object secret = network.get("shared-secret");
        if (secret == null || String.valueOf(secret).isBlank() || "CHANGE_ME".equals(String.valueOf(secret))) {
            String generated = NetworkCrypto.randomSecret();
            network.put("shared-secret", generated);
            configMap.put("network", network);
            YamlFiles.save(configPath, configMap);
            logger.warn("Generated a new network.shared-secret. Copy the same value into every Paper backend config.yml.");
        }
    }
}
