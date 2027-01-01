package me.ritanium.riveauth;

import me.ritanium.riveauth.config.RiveConfig;
import me.ritanium.riveauth.config.YamlFiles;
import me.ritanium.riveauth.network.AuthServerRole;
import me.ritanium.riveauth.network.AuthStatePayload;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServerRoleTest {
    @Test
    void explicitSettingWinsOverTheBackendName() {
        assertTrue(AuthServerRole.isAuthServer(true, "lobby", "auth"));
        assertFalse(AuthServerRole.isAuthServer(false, "auth", "auth"));
    }

    @Test
    void absentSettingMatchesAuthServerName() {
        assertTrue(AuthServerRole.isAuthServer(null, "auth", "auth"));
        assertTrue(AuthServerRole.isAuthServer(null, "AUTH", "auth"));
        assertFalse(AuthServerRole.isAuthServer(null, "lobby", "auth"));
    }

    @Test
    void unknownNameKeepsAuthLocksUntilIdentityIsKnown() {
        assertTrue(AuthServerRole.isAuthServer(null, "", "auth"));
        assertTrue(AuthServerRole.isAuthServer(null, null, "auth"));
    }

    @Test
    void configReadsOptionalPaperAuthServerFlag() throws Exception {
        Map<String, Object> defaults = YamlFiles.loadResource("/config.yml");
        RiveConfig generated = new RiveConfig(defaults);
        assertNull(generated.thisAuthServer());
        assertEquals("", generated.backendServerName());
        assertEquals("auth", generated.authServer());

        defaults.put("network", Map.of(
                "auth-server", "auth",
                "this-auth-server", false,
                "server-name", "lobby"
        ));
        RiveConfig lobby = new RiveConfig(defaults);
        assertEquals(Boolean.FALSE, lobby.thisAuthServer());
        assertEquals("lobby", lobby.backendServerName());
        assertFalse(AuthServerRole.isAuthServer(lobby.thisAuthServer(), lobby.backendServerName(), lobby.authServer()));
    }

    @Test
    void authStateCarriesTheBackendName() {
        AuthStatePayload payload = new AuthStatePayload(true, true, null, "Steve", 12L, "lobby");
        AuthStatePayload decoded = AuthStatePayload.decode(payload.encode());
        assertEquals("lobby", decoded.serverName());
        assertEquals("Steve", decoded.username());
        assertTrue(decoded.authenticated());

        byte[] withName = new AuthStatePayload(false, true, null, "Alex", 0L, "auth").encode();
        byte[] legacyBytes = java.util.Arrays.copyOf(withName, withName.length - 2 - "auth".getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
        AuthStatePayload legacy = AuthStatePayload.decode(legacyBytes);
        assertEquals("Alex", legacy.username());
        assertEquals("", legacy.serverName());
    }
}
