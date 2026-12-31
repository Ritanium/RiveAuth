package me.ritanium.riveauth.config;

import me.ritanium.riveauth.log.RiveLogger;
import me.ritanium.riveauth.security.NetworkCrypto;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public final class ConfigService {
    private final Path dataDirectory;
    private final RiveLogger logger;
    private RiveConfig config;
    private Messages messages;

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

    @SuppressWarnings("unchecked")
    private void mergeMissingMessages(Path messagesPath) throws IOException {
        Map<String, Object> defaults = YamlFiles.loadResource("/messages.yml");
        Map<String, Object> current = YamlFiles.load(messagesPath);
        if (merge(defaults, current)) {
            YamlFiles.save(messagesPath, current);
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean merge(Map<String, Object> defaults, Map<String, Object> current) {
        boolean changed = false;
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            Object existing = current.get(entry.getKey());
            if (existing == null) {
                current.put(entry.getKey(), entry.getValue());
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
