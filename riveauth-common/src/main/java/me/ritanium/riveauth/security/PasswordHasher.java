package me.ritanium.riveauth.security;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

public final class PasswordHasher {
    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 32;
    private static final Base64.Encoder B64 = Base64.getEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getDecoder();

    private final SecureRandom random = new SecureRandom();
    private final int memoryKb;
    private final int iterations;
    private final int parallelism;

    public PasswordHasher(int memoryKb, int iterations, int parallelism) {
        this.memoryKb = Math.max(8 * 1024, memoryKb);
        this.iterations = Math.max(2, iterations);
        this.parallelism = Math.max(1, parallelism);
    }

    public String hash(char[] password) {
        Objects.requireNonNull(password, "password");
        byte[] salt = new byte[SALT_LENGTH];
        random.nextBytes(salt);
        byte[] hash = derive(password, salt, memoryKb, iterations, parallelism);
        return encode(memoryKb, iterations, parallelism, salt, hash);
    }

    public boolean verify(char[] password, String encoded) {
        if (password == null || encoded == null || encoded.isBlank()) {
            return false;
        }
        Parsed parsed = parse(encoded);
        if (parsed == null) {
            return false;
        }
        byte[] actual = derive(password, parsed.salt, parsed.memoryKb, parsed.iterations, parsed.parallelism);
        return MessageDigest.isEqual(parsed.hash, actual);
    }

    public boolean needsRehash(String encoded) {
        Parsed parsed = parse(encoded);
        if (parsed == null) {
            return true;
        }
        return parsed.memoryKb != memoryKb || parsed.iterations != iterations || parsed.parallelism != parallelism;
    }

    private static byte[] derive(char[] password, byte[] salt, int memoryKb, int iterations, int parallelism) {
        Argon2Parameters parameters = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withSalt(salt)
                .withMemoryAsKB(memoryKb)
                .withIterations(iterations)
                .withParallelism(parallelism)
                .build();
        Argon2BytesGenerator generator = new Argon2BytesGenerator();
        generator.init(parameters);
        byte[] out = new byte[HASH_LENGTH];
        generator.generateBytes(password, out);
        return out;
    }

    private static String encode(int memoryKb, int iterations, int parallelism, byte[] salt, byte[] hash) {
        return "$argon2id$v=19$m=" + memoryKb + ",t=" + iterations + ",p=" + parallelism
                + "$" + B64.encodeToString(salt)
                + "$" + B64.encodeToString(hash);
    }

    private static Parsed parse(String encoded) {
        try {
            String[] parts = encoded.split("\\$");
            if (parts.length != 6 || !"argon2id".equals(parts[1]) || !"v=19".equals(parts[2])) {
                return null;
            }
            String[] params = parts[3].split(",");
            int memory = Integer.parseInt(params[0].substring(2));
            int iterations = Integer.parseInt(params[1].substring(2));
            int parallelism = Integer.parseInt(params[2].substring(2));
            byte[] salt = B64D.decode(parts[4]);
            byte[] hash = B64D.decode(parts[5]);
            return new Parsed(memory, iterations, parallelism, salt, hash);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static void wipe(char[] password) {
        if (password != null) {
            java.util.Arrays.fill(password, '\0');
        }
    }

    public static char[] chars(String password) {
        return password == null ? new char[0] : password.toCharArray();
    }

    public static byte[] utf8(char[] password) {
        return new String(password).getBytes(StandardCharsets.UTF_8);
    }

    private record Parsed(int memoryKb, int iterations, int parallelism, byte[] salt, byte[] hash) {
    }
}
