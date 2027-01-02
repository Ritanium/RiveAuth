package me.ritanium.riveauth;

import me.ritanium.riveauth.auth.session.AuthSpawn;
import me.ritanium.riveauth.auth.session.AuthSpawn.Move;
import me.ritanium.riveauth.network.AuthServerRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthSpawnTest {
    @Test
    void authServerPlacesPlayersBeforeTheySpawn() {
        assertTrue(AuthSpawn.placeBeforeSpawn(true, "", "auth"));
        assertTrue(AuthSpawn.placeBeforeSpawn(true, "lobby", "auth"));
        assertTrue(AuthSpawn.placeBeforeSpawn(null, "AUTH", "auth"));
    }

    @Test
    void otherPaperServersNeverPlacePlayers() {
        assertFalse(AuthSpawn.placeBeforeSpawn(false, "auth", "auth"));
        assertFalse(AuthSpawn.placeBeforeSpawn(false, "", "auth"));
        assertFalse(AuthSpawn.placeBeforeSpawn(null, "lobby", "auth"));
    }

    @Test
    void unknownBackendNameKeepsLocksButDoesNotMoveAnyone() {
        assertTrue(AuthServerRole.isAuthServer(null, "", "auth"));
        assertFalse(AuthSpawn.placeBeforeSpawn(null, "", "auth"));
        assertFalse(AuthSpawn.placeBeforeSpawn(null, null, "auth"));
        assertFalse(AuthSpawn.placeBeforeSpawn(null, " ", ""));
    }

    @Test
    void separateLocationsFollowRegistration() {
        assertEquals("auth", AuthSpawn.key(false, true));
        assertEquals("auth", AuthSpawn.key(false, false));
        assertEquals("login", AuthSpawn.key(true, true));
        assertEquals("register", AuthSpawn.key(true, false));
    }

    @Test
    void playerPlacedBeforeSpawnIsNotTeleportedAgain() {
        assertEquals(Move.NONE, AuthSpawn.onAuthState(true, false, false, true, false, true));
        assertEquals(Move.NONE, AuthSpawn.onAuthState(true, false, false, false, false, true));
    }

    @Test
    void safetyNetMovesAPlayerWhoIsSomewhereElse() {
        assertEquals(Move.AUTH, AuthSpawn.onAuthState(true, false, false, true, false, false));
        assertEquals(Move.AUTH, AuthSpawn.onAuthState(true, false, false, false, false, false));
    }

    @Test
    void logoutOnTheAuthServerAlwaysReturnsToTheAuthLocation() {
        assertEquals(Move.AUTH, AuthSpawn.onAuthState(true, false, false, false, true, true));
        assertEquals(Move.AUTH, AuthSpawn.onAuthState(true, false, false, false, true, false));
    }

    @Test
    void heldPlayersStayAtTheAuthLocation() {
        assertEquals(Move.NONE, AuthSpawn.onAuthState(true, true, true, true, false, true));
        assertEquals(Move.AUTH, AuthSpawn.onAuthState(true, true, true, true, false, false));
    }

    @Test
    void finishingLoginDoesNotMoveAHeldPlayer() {
        assertEquals(Move.NONE, AuthSpawn.onAuthState(true, true, true, false, false, false));
        assertEquals(Move.NONE, AuthSpawn.onAuthState(true, true, true, false, true, false));
    }

    @Test
    void authenticatedVisitorWithoutAHoldKeepsTheirOwnLocation() {
        assertEquals(Move.RETURN, AuthSpawn.onAuthState(true, true, false, true, false, true));
        assertEquals(Move.NONE, AuthSpawn.onAuthState(true, true, false, false, true, true));
    }

    @Test
    void backendThatIsNotTheAuthServerOnlyUndoesAWrongPlacement() {
        for (boolean authenticated : new boolean[]{true, false}) {
            assertEquals(Move.RETURN, AuthSpawn.onAuthState(false, authenticated, false, true, false, false));
            assertEquals(Move.NONE, AuthSpawn.onAuthState(false, authenticated, false, false, false, false));
        }
    }

    @Test
    void inPlaceToleratesSettlingButNotAnotherLocation() {
        assertTrue(AuthSpawn.inPlace(0, 0, 0));
        assertTrue(AuthSpawn.inPlace(0.3, -3.5, 0.3));
        assertFalse(AuthSpawn.inPlace(0, -5, 0));
        assertFalse(AuthSpawn.inPlace(3, 0, 0));
        assertFalse(AuthSpawn.inPlace(1.5, 0, 1.5));
    }
}
