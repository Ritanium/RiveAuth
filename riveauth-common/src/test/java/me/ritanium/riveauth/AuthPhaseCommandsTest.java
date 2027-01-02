package me.ritanium.riveauth;

import me.ritanium.riveauth.command.AuthPhaseCommands;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthPhaseCommandsTest {
    @Test
    void unauthenticatedPlayerCanRunOnlyRegisterAndLogin() {
        assertTrue(AuthPhaseCommands.allowedDuringAuth("/register secret secret"));
        assertTrue(AuthPhaseCommands.allowedDuringAuth("/reg secret secret"));
        assertTrue(AuthPhaseCommands.allowedDuringAuth("/login secret"));
        assertTrue(AuthPhaseCommands.allowedDuringAuth("/l secret"));
        assertTrue(AuthPhaseCommands.allowedDuringAuth("REGISTER"));
        assertTrue(AuthPhaseCommands.allowedDuringAuth("minecraft:login password"));
        assertTrue(AuthPhaseCommands.allowedDuringAuth("/velocity:reg a b"));

        assertFalse(AuthPhaseCommands.allowedDuringAuth("/logout"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("logout"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/session"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/changepassword old new new"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/changepass old new new"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/ra info Steve"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/riveauth"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/spawn"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/help"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth("/minecraft:logout"));
        assertFalse(AuthPhaseCommands.allowedDuringAuth(""));
        assertFalse(AuthPhaseCommands.allowedDuringAuth(null));
    }
}
