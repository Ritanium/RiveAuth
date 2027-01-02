package me.ritanium.riveauth;

import me.ritanium.riveauth.config.ConfigService;
import me.ritanium.riveauth.log.JulLogger;
import me.ritanium.riveauth.security.PasswordPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommonPasswordsTest {
    @TempDir
    Path dataDir;

    @Test
    void shippedListIncludesTheUpdatedCommonPasswords() throws Exception {
        ConfigService configs = new ConfigService(dataDir, new JulLogger(Logger.getLogger("test"), false));
        configs.load();
        PasswordPolicy policy = new PasswordPolicy(configs.config());

        assertEquals(2096, policy.commonPasswordCount());
        assertTrue(policy.isCommon("password"));
        assertTrue(policy.isCommon("password1"));
        assertTrue(policy.isCommon("password123"));
        assertTrue(policy.isCommon("admin123"));
        assertTrue(policy.isCommon("monkey123"));
        assertTrue(policy.isCommon("dragon123"));
        assertTrue(policy.isCommon("login123"));
        assertTrue(policy.isCommon("minecraft"));
        assertTrue(policy.isCommon("minecraft1"));
        assertTrue(policy.isCommon("server123"));
        assertTrue(policy.isCommon("00000000"));
        assertTrue(policy.isCommon("hugohugo"));
        assertTrue(policy.isCommon("PASSWORD123"));
        assertFalse(policy.isCommon("correct-horse-battery-staple"));

        assertEquals(PasswordPolicy.Result.COMMON, policy.validate("password123", "password123"));
        assertEquals(PasswordPolicy.Result.COMMON, policy.validate("minecraft1", "minecraft1"));
        assertEquals(PasswordPolicy.Result.COMMON, policy.validate("00000000", "00000000"));
        assertEquals(PasswordPolicy.Result.OK, policy.validate("RiveAuth-Safe-99", "RiveAuth-Safe-99"));
    }
}
