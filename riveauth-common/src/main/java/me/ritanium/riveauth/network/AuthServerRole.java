package me.ritanium.riveauth.network;

public final class AuthServerRole {
    private AuthServerRole() {
    }

    /**
     * Decide whether this Paper backend should apply authentication locks.
     * An explicit {@code network.this-auth-server} value wins. When that setting
     * is absent, the backend is the auth server only if its name matches
     * {@code network.auth-server}. A blank local name keeps auth-server locks so
     * an existing auth install still fails closed until the name is known.
     */
    public static boolean isAuthServer(Boolean explicit, String localName, String authServerName) {
        if (explicit != null) {
            return explicit;
        }
        if (localName == null || localName.isBlank()) {
            return true;
        }
        String expected = authServerName == null ? "" : authServerName.trim();
        return localName.trim().equalsIgnoreCase(expected);
    }
}
