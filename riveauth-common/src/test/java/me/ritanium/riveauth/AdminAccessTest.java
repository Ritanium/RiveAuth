package me.ritanium.riveauth;

import me.ritanium.riveauth.command.AdminAccess;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminAccessTest {
    @Test
    void operatorsAndPermittedPlayersCanSeeAdminCommands() {
        assertTrue(AdminAccess.canUseAdmin(true, node -> false));
        assertTrue(AdminAccess.canUseAdmin(false, "riveauth.admin.spawn"::equals));
        assertTrue(AdminAccess.canUseAdmin(false, "*"::equals));
        assertFalse(AdminAccess.canUseAdmin(false, node -> false));
    }

    @Test
    void subcommandAccessRequiresOperatorOrMatchingNode() {
        assertTrue(AdminAccess.canUse(true, node -> false, "riveauth.admin.info"));
        assertTrue(AdminAccess.canUse(false, Set.of("riveauth.admin")::contains, "riveauth.admin.info"));
        assertTrue(AdminAccess.canUse(false, Set.of("riveauth.admin.spawn")::contains, "riveauth.admin.spawn"));
        assertFalse(AdminAccess.canUse(false, Set.of("riveauth.admin.spawn")::contains, "riveauth.admin.info"));
    }

    @Test
    void adminCommandLabelsIncludeAliasesAndNamespaces() {
        assertTrue(AdminAccess.isAdminCommand("riveauth"));
        assertTrue(AdminAccess.isAdminCommand("/ra"));
        assertTrue(AdminAccess.isAdminCommand("minecraft:rauth"));
        assertFalse(AdminAccess.isAdminCommand("login"));
        assertFalse(AdminAccess.isAdminCommand("authhelp"));
    }
}
