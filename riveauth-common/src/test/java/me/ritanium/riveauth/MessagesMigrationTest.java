package me.ritanium.riveauth;

import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.log.JulLogger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
        assertEquals("{prefix} <red>Please log in using /login <password>", String.valueOf(login.get("required")));
        assertEquals("<green>My custom login success", String.valueOf(login.get("success")));
        assertFalse(updated.containsKey("help") && YamlFiles.asMap(updated.get("help")).containsKey("player"));
        Object stats = YamlFiles.asMap(updated.get("admin")).get("stats");
        assertTrue(stats instanceof List<?>);
        assertTrue(((List<?>) stats).stream().anyMatch(line -> String.valueOf(line).contains("Authentication Statistics")));
        assertTrue(YamlFiles.asMap(updated.get("admin")).containsKey("audit-header"));
        assertTrue(YamlFiles.asMap(updated.get("admin")).containsKey("audit-footer"));
        Map<String, Object> premium = YamlFiles.asMap(updated.get("premium"));
        assertTrue(premium.get("cracked-rejected") instanceof List<?>);
        List<?> reject = (List<?>) premium.get("cracked-rejected");
        assertEquals("<gold><b>RiveMC</b></gold>", String.valueOf(reject.getFirst()));
        assertTrue(reject.stream().anyMatch(line -> String.valueOf(line).contains("{discord}")));
        assertTrue(premium.get("cracked-hostname") instanceof List<?>);
        List<?> hostname = (List<?>) premium.get("cracked-hostname");
        assertEquals("<red>Premium accounts cannot using this ip address.", String.valueOf(hostname.get(2)));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
        Map<String, Object> premiumAfter = YamlFiles.asMap(updated.get("premium"));
        List<?> hostnameAfter = (List<?>) premiumAfter.get("cracked-hostname");
        assertTrue(hostnameAfter.stream().anyMatch(line -> String.valueOf(line).contains("premium.localhost")));
        assertTrue(YamlFiles.asMap(updated.get("admin")).containsKey("unregister-success"));
        assertFalse(YamlFiles.asMap(updated.get("admin")).containsKey("done"));
    }

    @Test
    void previousShippedDefaultsAreReplacedAndCustomEditsAreKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v3.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("prefix: \"<gradient:#6366F1:#22D3EE><bold>RiveAuth</bold></gradient>\"",
                        "prefix: \"<gold>CustomPrefix</gold>\"")
                .replace("success: \"{prefix} <#34D399>You are now logged in.\"",
                        "success: \"<green>My custom login success\""));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);

        assertEquals("<gold>CustomPrefix</gold>", String.valueOf(updated.get("prefix")));
        Map<String, Object> login = YamlFiles.asMap(updated.get("login"));
        assertEquals("{prefix} <red>Please log in using /login <password>", String.valueOf(login.get("required")));
        assertEquals("<green>My custom login success", String.valueOf(login.get("success")));
        Map<String, Object> premium = YamlFiles.asMap(updated.get("premium"));
        List<?> hostname = (List<?>) premium.get("cracked-hostname");
        assertTrue(hostname.stream().anyMatch(line -> String.valueOf(line).contains("{discord}")));
        List<?> protectedKick = (List<?>) premium.get("protected");
        assertTrue(protectedKick.stream().anyMatch(line -> String.valueOf(line).contains("registered in our databases")));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
    }

    @Test
    void previousRevisionFourDefaultsAreReplacedAndBrokenServerSetIsRepaired() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v4.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("server-set: '{prefix} <#34D399>Set <#FFFFFF>{reason}<#34D399> to <#FFFFFF>{server}<#34D399>.'",
                        "server-set: '{prefix} <#34D399>Custom set {reason}'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        Map<String, Object> admin = YamlFiles.asMap(updated.get("admin"));
        assertEquals("{prefix} <#34D399>Custom set {reason}", String.valueOf(admin.get("server-set")));
        assertEquals("{prefix} <green>Successfully authenticated!",
                String.valueOf(YamlFiles.asMap(updated.get("login")).get("success")));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());

        Files.writeString(messages, """
                admin:
                  server-set: '{prefix} <greenSet <gold>{reason}<green> to <gold>{server}<green>.'
                """);
        configs.load();
        Map<String, Object> repaired = YamlFiles.load(messages);
        assertEquals("{prefix} <green>Set <gold>{reason}<green> to <gold>{server}<green>.",
                String.valueOf(YamlFiles.asMap(repaired.get("admin")).get("server-set")));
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

    @Test
    void previousRevisionFiveAuditDefaultsBecomeOneInfoStyleBlock() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v5.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("audit-empty: '{prefix} <red>No audit records for {username}.'",
                        "audit-empty: '{prefix} <red>Custom empty audit for {username}.'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        Map<String, Object> admin = YamlFiles.asMap(updated.get("admin"));
        assertEquals("{prefix} <red>Custom empty audit for {username}.", String.valueOf(admin.get("audit-empty")));
        assertTrue(admin.get("audit-header") instanceof List<?>);
        assertTrue(admin.get("audit-footer") instanceof List<?>);
        List<?> header = (List<?>) admin.get("audit-header");
        Object auditLine = admin.get("audit-line");
        List<?> footer = (List<?>) admin.get("audit-footer");
        assertTrue(header.stream().anyMatch(line -> String.valueOf(line).contains("Audit History")));
        if (auditLine instanceof List<?> lines) {
            assertEquals(" <dark_gray>◆ <green>{reason}", String.valueOf(lines.getFirst()));
        } else {
            assertEquals(" <dark_gray>◆ <green>{reason}", String.valueOf(auditLine));
        }
        assertEquals("", String.valueOf(footer.getFirst()));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
    }

    @Test
    void previousRevisionSixDefaultsAreReplacedAndCustomEditsAreKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v6.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("success: '{prefix} <green>Successfully authenticated!'",
                        "success: '{prefix} <green>My custom login success'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        assertEquals("{prefix} <green>My custom login success",
                String.valueOf(YamlFiles.asMap(updated.get("login")).get("success")));
        List<?> reject = (List<?>) YamlFiles.asMap(updated.get("premium")).get("cracked-rejected");
        assertTrue(reject.stream().anyMatch(line -> String.valueOf(line).contains("rivemc.net")));
        List<?> help = (List<?>) YamlFiles.asMap(updated.get("help")).get("admin");
        assertTrue(help.stream().noneMatch(line -> String.valueOf(line).contains("resetpassword")));
        assertTrue(YamlFiles.asMap(updated.get("admin")).containsKey("delete-console"));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
    }

    @Test
    void previousRevisionEightDefaultsAreReplacedAndCustomEditsAreKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v8.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("success: '{prefix} <green>Successfully authenticated!'",
                        "success: '{prefix} <green>My custom login success'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        assertEquals("{prefix} <green>My custom login success",
                String.valueOf(YamlFiles.asMap(updated.get("login")).get("success")));
        Map<String, Object> admin = YamlFiles.asMap(updated.get("admin"));
        assertTrue(admin.containsKey("lock-already"));
        assertTrue(admin.containsKey("accounts-footer"));
        assertTrue(admin.containsKey("unregister-not-registered"));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
    }

    @Test
    void previousRevisionNineDefaultsAreReplacedAndCustomEditsAreKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v9.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("success: '{prefix} <green>Successfully authenticated!'",
                        "success: '{prefix} <green>My custom login success'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        assertEquals("{prefix} <green>My custom login success",
                String.valueOf(YamlFiles.asMap(updated.get("login")).get("success")));
        Map<String, Object> admin = YamlFiles.asMap(updated.get("admin"));
        assertTrue(admin.containsKey("search-header"));
        assertTrue(admin.containsKey("search-footer"));
        assertTrue(admin.containsKey("premium-list-footer"));
        assertTrue(admin.containsKey("session-footer"));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
        assertTrue(YamlFiles.asMap(updated.get("error")).containsKey("nothing-to-cancel"));
        assertTrue(admin.containsKey("setpassword-same"));
        assertTrue(admin.containsKey("clearattempts-missing"));
    }

    @Test
    void previousRevisionTenDefaultsAreReplacedAndCustomEditsAreKept() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String previous;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages-v10.yml")) {
            previous = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, previous
                .replace("success: '{prefix} <green>Successfully authenticated!'",
                        "success: '{prefix} <green>My custom login success'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        Map<String, Object> updated = YamlFiles.load(messages);
        assertEquals("{prefix} <green>My custom login success",
                String.valueOf(YamlFiles.asMap(updated.get("login")).get("success")));
        Map<String, Object> admin = YamlFiles.asMap(updated.get("admin"));
        assertTrue(admin.containsKey("setpassword-same"));
        assertTrue(admin.containsKey("clearattempts-missing"));
        assertTrue(YamlFiles.asMap(updated.get("error")).containsKey("nothing-to-cancel"));
        assertEquals("{prefix} <green>{displayname} <green>has no stored session.",
                String.valueOf(admin.get("session-none")));
        assertEquals(11, ((Number) updated.get("messages-revision")).intValue());
    }

    @Test
    void colorOnlyEditsAreKeptOnReload() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        String shipped;
        try (InputStream in = MessagesMigrationTest.class.getResourceAsStream("/messages.yml")) {
            shipped = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        Files.writeString(messages, shipped.replace(
                "database-ok: '{prefix} <#34D399>Database connectivity is healthy.'",
                "database-ok: '{prefix} <green>Database connectivity is healthy.'"));

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        configs.reloadMessagesAndSafeConfig();
        Map<String, Object> updated = YamlFiles.load(messages);
        assertEquals("{prefix} <green>Database connectivity is healthy.",
                String.valueOf(YamlFiles.asMap(updated.get("admin")).get("database-ok")));
        assertTrue(YamlFiles.asMap(updated.get("admin")).containsKey("delete-console"));
    }

    @Test
    void liveHelpResetPasswordLineIsRemovedWithoutWipingCustomHelp() throws Exception {
        Path messages = dataDir.resolve("messages.yml");
        Files.writeString(messages, """
                help:
                  admin:
                    - "<gray>/ra <white>info <yellow><player> <dark_gray>- <gold>Custom info"
                    - "<gray>/ra <white>resetpassword <yellow><player> <dark_gray>- <gold>Start a secure password reset"
                    - "<gray>/ra <white>unregister <yellow><player> <dark_gray>- <gold>Custom unregister"
                """);

        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        List<?> help = (List<?>) YamlFiles.asMap(YamlFiles.load(messages).get("help")).get("admin");
        assertTrue(help.stream().anyMatch(line -> String.valueOf(line).contains("Custom info")));
        assertTrue(help.stream().anyMatch(line -> String.valueOf(line).contains("Custom unregister")));
        assertTrue(help.stream().noneMatch(line -> String.valueOf(line).contains("resetpassword")));
    }
}
