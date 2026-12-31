package me.ritanium.riveauth.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Usernames {
    private static final Pattern VALID = Pattern.compile("^[A-Za-z0-9_]{3,16}$");

    private Usernames() {
    }

    public static boolean isValid(String username) {
        return username != null && VALID.matcher(username).matches();
    }

    public static String normalize(String username) {
        return username == null ? "" : username.toLowerCase(Locale.ROOT);
    }

    public static boolean equalsIgnoreCase(String left, String right) {
        return normalize(left).equals(normalize(right));
    }
}
