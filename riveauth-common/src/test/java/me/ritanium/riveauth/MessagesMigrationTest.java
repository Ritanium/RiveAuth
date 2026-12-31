package me.ritanium.riveauth;

import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.log.JulLogger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesMigrationTest {
    @TempDir
    Path dataDir;

    @Test
    void outdatedDefaultsAreUpdatedAndCustomEditsAreKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        Files.writeString(messages, """
                prefix: "<gold>CustomPrefix</gold>"
                login:
                  required: '{prefix} <yellow>Please log in using /login [password]'
                  success: "<green>My custom login success"
                help:
                  player:
                    - "{prefix} <gray>Authentication commands:"
                    - '<white>/register [password] [confirm] <gray>- create an account'
                    - '<white>/login [password] <gray>- authenticate'
                    - '<white>/changepassword [old] [new] [confirm] <gray>- change password'
                    - "<white>/logout <gray>- end your session"
                    - "<white>/session <gray>- show remaining session time"
                    - "<white>/authhelp <gray>- show this help"
                admin:
                  stats: "{prefix} <gray>accounts={attempts} premium={uuid} cracked={account_type} sessions={remaining} conflicts={time}"
                """);

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);

        assertEquals("<gold>CustomPrefix</gold>", String.valueOf(updated.get("prefix")));
        Map<String, Object> login = YamlFiles.asMap(updated.get("login"));
        assertEquals("{prefix} <#FBBF24>Please log in with <#FFFFFF>/login [password]", String.valueOf(login.get("required")));
        assertEquals("<green>My custom login success", String.valueOf(login.get("success")));
        assertFalse(updated.containsKey("help") && YamlFiles.asMap(updated.get("help")).containsKey("player"));
        Object stats = YamlFiles.asMap(updated.get("admin")).get("stats");
        assertTrue(stats instanceof List<?>);
        assertTrue(String.valueOf(((List<?>) stats).getFirst()).contains("Authentication statistics"));
        assertTrue(YamlFiles.asMap(updated.get("admin")).containsKey("audit-header"));
        Map<String, Object> premium = YamlFiles.asMap(updated.get("premium"));
        assertTrue(premium.get("cracked-rejected") instanceof List<?>);
        List<?> reject = (List<?>) premium.get("cracked-rejected");
        assertEquals("<gold><b>RiveMC</b></gold>", String.valueOf(reject.getFirst()));
        assertTrue(reject.stream().anyMatch(line -> String.valueOf(line).contains("{discord}")));
    }

    @Test
    void customPremiumRejectKickIsKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        Files.writeString(messages, """
                premium:
                  cracked-rejected:
                    - "<red>Custom cracked reject"
                    - "<gray>{discord}"
                """);

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        List<?> reject = (List<?>) YamlFiles.asMap(updated.get("premium")).get("cracked-rejected");
        assertEquals("<red>Custom cracked reject", String.valueOf(reject.getFirst()));
        assertEquals("<gray>{discord}", String.valueOf(reject.get(1)));
    }
}
