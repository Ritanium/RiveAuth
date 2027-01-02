package me.ritanium.riveauth.security;

import me.ritanium.riveauth.config.RiveConfig;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class PasswordPolicy {
    private static final Set<String> COMMON_PASSWORDS = loadCommon();

    private final RiveConfig config;
    private final Set<String> commonPasswords;

    public PasswordPolicy(RiveConfig config) {
        this.config = config;
        this.commonPasswords = COMMON_PASSWORDS;
    }

    public boolean isCommon(String password) {
        return password != null && commonPasswords.contains(password.toLowerCase(Locale.ROOT));
    }

    public int commonPasswordCount() {
        return commonPasswords.size();
    }

    public Result validate(String password, String confirm) {
        if (password == null || confirm == null) {
            return Result.MISSING;
        }
        if (!password.equals(confirm)) {
            return Result.MISMATCH;
        }
        if (password.length() < config.passwordMinLength()) {
            return Result.TOO_SHORT;
        }
        if (password.length() > config.passwordMaxLength()) {
            return Result.TOO_LONG;
        }
        if (config.preventCommonPasswords() && commonPasswords.contains(password.toLowerCase(Locale.ROOT))) {
            return Result.COMMON;
        }
        if (config.requireComplexity()) {
            boolean upper = false;
            boolean lower = false;
            boolean digit = false;
            for (int i = 0; i < password.length(); i++) {
                char c = password.charAt(i);
                upper |= Character.isUpperCase(c);
                lower |= Character.isLowerCase(c);
                digit |= Character.isDigit(c);
            }
            if (!(upper && lower && digit)) {
                return Result.COMPLEXITY;
            }
        }
        return Result.OK;
    }

    private static Set<String> loadCommon() {
        Set<String> values = new HashSet<>();
        try (InputStream in = PasswordPolicy.class.getResourceAsStream("/common-passwords.txt")) {
            if (in == null) {
                return values;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim().toLowerCase(Locale.ROOT);
                    if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                        values.add(trimmed);
                    }
                }
            }
        } catch (Exception ignored) {
            // Fail open on the list itself; length checks still apply.
        }
        return values;
    }

    public enum Result {
        OK,
        MISSING,
        MISMATCH,
        TOO_SHORT,
        TOO_LONG,
        COMMON,
        COMPLEXITY
    }
}
