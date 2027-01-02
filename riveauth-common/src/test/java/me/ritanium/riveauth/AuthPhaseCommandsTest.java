package me.ritanium.riveauth;

import me.ritanium.riveauth.command.AuthPhaseCommands;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void loginTabCompleteShowsOnlyLoginCommands() {
        assertEquals(List.of("login", "l"), AuthPhaseCommands.tabCompleteDuringAuth(true));
        assertTrue(AuthPhaseCommands.visibleToPlayer("login", false, true, false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("/l", false, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("register", false, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("reg", false, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("logout", false, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("help", false, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("riveauth:login", false, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("minecraft:login", false, true, false));
        assertEquals(
                List.of("login", "l"),
                AuthPhaseCommands.filterVisible(
                        List.of("login", "l", "register", "reg", "logout", "help", "riveauth:login", "spawn"),
                        false, true, false)
        );
    }

    @Test
    void registerTabCompleteShowsOnlyRegisterCommands() {
        assertEquals(List.of("register", "reg"), AuthPhaseCommands.tabCompleteDuringAuth(false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("register", false, false, false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("reg", false, false, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("login", false, false, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("l", false, false, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("riveauth:register", false, false, false));
        assertEquals(
                List.of("register", "reg"),
                AuthPhaseCommands.filterVisible(
                        List.of("login", "l", "register", "reg", "help", "riveauth:reg"),
                        false, false, true)
        );
    }

    @Test
    void namespacedRiveAuthCommandsStayHiddenFromPlayers() {
        assertTrue(AuthPhaseCommands.namespacedRiveAuth("riveauth:login"));
        assertTrue(AuthPhaseCommands.namespacedRiveAuth("/riveauth:changepassword"));
        assertTrue(AuthPhaseCommands.namespacedRiveAuth("riveauth:logout"));
        assertTrue(AuthPhaseCommands.namespacedRiveAuth("riveauth:session"));
        assertTrue(AuthPhaseCommands.namespacedRiveAuth("riveauth:riveauth"));
        assertFalse(AuthPhaseCommands.namespacedRiveAuth("login"));
        assertFalse(AuthPhaseCommands.namespacedRiveAuth("changepassword"));
        assertFalse(AuthPhaseCommands.visibleToPlayer("riveauth:changepassword", true, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("riveauth:login", true, true, true));
        assertTrue(AuthPhaseCommands.visibleToPlayer("changepassword", true, true, false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("login", true, true, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("ra", true, true, false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("ra", true, true, true));
    }

    @Test
    void forcedPasswordChangeHidesLoginAndShowsChangeCommands() {
        assertTrue(AuthPhaseCommands.visibleToPlayer(
                "changepassword", true, true, false, true, true, List.of("login", "l", "register", "reg")));
        assertTrue(AuthPhaseCommands.visibleToPlayer(
                "changepass", true, true, false, true, true, List.of("login", "l")));
        assertTrue(AuthPhaseCommands.visibleToPlayer(
                "logout", true, true, false, true, true, List.of()));
        assertTrue(AuthPhaseCommands.visibleToPlayer(
                "session", true, true, false, true, true, List.of()));
        assertFalse(AuthPhaseCommands.visibleToPlayer(
                "login", true, true, false, true, true, List.of("login", "l")));
        assertFalse(AuthPhaseCommands.visibleToPlayer(
                "l", true, true, false, true, true, List.of("login", "l")));
        assertFalse(AuthPhaseCommands.visibleToPlayer(
                "register", true, true, false, true, true, List.of("register", "reg")));
        assertFalse(AuthPhaseCommands.visibleToPlayer(
                "help", true, true, false, true, true, List.of()));
        assertFalse(AuthPhaseCommands.visibleToPlayer(
                "ra", true, true, false, true, true, List.of()));
        assertTrue(AuthPhaseCommands.visibleToPlayer(
                "ra", true, true, true, true, true, List.of()));
        assertTrue(AuthPhaseCommands.visibleToPlayer(
                "login", true, true, false, true, false, List.of()));
        assertEquals(
                List.of("changepassword", "changepass", "logout", "session"),
                AuthPhaseCommands.filterVisible(
                        List.of("login", "l", "register", "changepassword", "changepass", "logout", "session", "help"),
                        true, true, false, true, true, List.of("login", "l", "register", "reg"))
        );
        assertEquals(
                List.of("login", "l", "help"),
                AuthPhaseCommands.filterVisible(
                        List.of("login", "l", "help"),
                        true, true, false, true, false, List.of())
        );
    }

    @Test
    void lobbyKeepsNonRiveAuthTabCompletion() {
        assertTrue(AuthPhaseCommands.visibleToPlayer("spawn", false, true, false, false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("help", false, false, false, false));
        assertTrue(AuthPhaseCommands.visibleToPlayer("home", true, true, false, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("riveauth:login", false, true, false, false));
        assertFalse(AuthPhaseCommands.visibleToPlayer("ra", true, true, false, false));
        assertEquals(
                List.of("login", "spawn", "help", "home"),
                AuthPhaseCommands.filterVisible(
                        List.of("login", "spawn", "help", "home", "riveauth:login", "ra"),
                        false, true, false, false)
        );
        assertEquals(
                List.of("login", "l"),
                AuthPhaseCommands.filterVisible(
                        List.of("login", "l", "spawn", "help", "riveauth:login"),
                        false, true, false, true)
        );
    }
}
