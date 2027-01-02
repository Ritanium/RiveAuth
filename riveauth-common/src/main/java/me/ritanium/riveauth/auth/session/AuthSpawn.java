package me.ritanium.riveauth.auth.session;

import me.ritanium.riveauth.network.AuthServerRole;

/**
 * Decides where the auth server places a player. Paper picks the spawn position
 * before Velocity can report the authentication state, so the first decision
 * uses only what the backend already knows about itself.
 */
public final class AuthSpawn {
    private static final double HORIZONTAL_TOLERANCE_SQUARED = 4.0;
    private static final double VERTICAL_TOLERANCE = 4.0;

    private AuthSpawn() {
    }

    public enum Move {
        /** Leave the player where they are. */
        NONE,
        /** Move the player to the auth location. */
        AUTH,
        /** Undo the pre-spawn placement: this player did not come here to authenticate. */
        RETURN
    }

    /**
     * Unlike {@link AuthServerRole#isAuthServer}, an unknown backend name means
     * {@code false}. Locks may fail closed on a backend that does not know its
     * name yet, but moving a player there could displace someone on a lobby.
     */
    public static boolean placeBeforeSpawn(Boolean explicit, String knownName, String authServerName) {
        if (explicit == null && (knownName == null || knownName.isBlank())) {
            return false;
        }
        return AuthServerRole.isAuthServer(explicit, knownName, authServerName);
    }

    public static String key(boolean separateLoginRegister, boolean registered) {
        if (!separateLoginRegister) {
            return "auth";
        }
        return registered ? "login" : "register";
    }

    /** Tolerates the small drift of a player who is settling on the ground. */
    public static boolean inPlace(double dx, double dy, double dz) {
        return dx * dx + dz * dz <= HORIZONTAL_TOLERANCE_SQUARED && Math.abs(dy) <= VERTICAL_TOLERANCE;
    }

    /**
     * Decides what to do when a signed auth state arrives.
     *
     * @param firstState whether this is the first state since the player joined this backend
     * @param wasAuthenticated whether the previous state was authenticated, as on {@code /logout}
     * @param inPlace whether the player already stands at the auth location
     */
    public static Move onAuthState(
            boolean authServer,
            boolean authenticated,
            boolean held,
            boolean firstState,
            boolean wasAuthenticated,
            boolean inPlace
    ) {
        if (!authServer) {
            return firstState ? Move.RETURN : Move.NONE;
        }
        if (!authenticated) {
            return wasAuthenticated || !inPlace ? Move.AUTH : Move.NONE;
        }
        if (!firstState) {
            return Move.NONE;
        }
        if (held) {
            return inPlace ? Move.NONE : Move.AUTH;
        }
        return Move.RETURN;
    }
}
