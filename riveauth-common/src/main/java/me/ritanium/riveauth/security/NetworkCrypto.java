package me.ritanium.riveauth.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * HMAC-signed plugin messages. Clients cannot forge authentication state
 * without the shared secret, and reused nonces are rejected.
 */
public final class NetworkCrypto {
    public static final int MAGIC = 0x52495645;
    public static final byte VERSION = 1;
    public static final long MAX_SKEW_MS = 30_000L;

    private final byte[] secret;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> seenNonces = new ConcurrentHashMap<>();
    private final ThreadLocal<Mac> macs;
    private final AtomicLong lastCleanup = new AtomicLong();

    public NetworkCrypto(String secret) {
        if (secret == null || secret.length() < 16) {
            throw new IllegalArgumentException("Network shared secret must be at least 16 characters");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.macs = ThreadLocal.withInitial(this::newMac);
    }

    public byte[] sign(byte type, UUID playerId, byte[] payload) {
        byte[] nonce = new byte[16];
        random.nextBytes(nonce);
        long timestamp = Instant.now().toEpochMilli();
        byte[] body = body(type, playerId, timestamp, nonce, payload == null ? new byte[0] : payload);
        byte[] mac = hmac(body);
        ByteBuffer buffer = ByteBuffer.allocate(body.length + mac.length);
        buffer.put(body);
        buffer.put(mac);
        return buffer.array();
    }

    public VerifiedMessage verify(byte[] data, UUID expectedPlayer) {
        cleanup();
        if (data == null || data.length < 4 + 1 + 1 + 16 + 8 + 16 + 32) {
            return VerifiedMessage.invalid("truncated");
        }
        ByteBuffer buffer = ByteBuffer.wrap(data);
        int magic = buffer.getInt();
        byte version = buffer.get();
        byte type = buffer.get();
        byte[] uuidBytes = new byte[16];
        buffer.get(uuidBytes);
        UUID playerId = uuid(uuidBytes);
        long timestamp = buffer.getLong();
        byte[] nonce = new byte[16];
        buffer.get(nonce);
        int payloadLength = data.length - buffer.position() - 32;
        if (payloadLength < 0) {
            return VerifiedMessage.invalid("truncated-mac");
        }
        byte[] payload = new byte[payloadLength];
        buffer.get(payload);
        byte[] mac = new byte[32];
        buffer.get(mac);

        if (magic != MAGIC || version != VERSION) {
            return VerifiedMessage.invalid("bad-header");
        }
        if (expectedPlayer != null && !expectedPlayer.equals(playerId)) {
            return VerifiedMessage.invalid("uuid-mismatch");
        }
        long now = Instant.now().toEpochMilli();
        if (Math.abs(now - timestamp) > MAX_SKEW_MS) {
            return VerifiedMessage.invalid("stale");
        }
        byte[] body = body(type, playerId, timestamp, nonce, payload);
        if (!MessageDigest.isEqual(mac, hmac(body))) {
            return VerifiedMessage.invalid("bad-mac");
        }
        String nonceKey = HexFormat.of().formatHex(nonce);
        if (seenNonces.putIfAbsent(nonceKey, now) != null) {
            return VerifiedMessage.invalid("replay");
        }
        return VerifiedMessage.ok(type, playerId, payload, timestamp);
    }

    public static String randomSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private byte[] hmac(byte[] body) {
        try {
            return macs.get().doFinal(body);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to compute HMAC", ex);
        }
    }

    private Mac newMac() {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac;
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to compute HMAC", ex);
        }
    }

    private static byte[] body(byte type, UUID playerId, long timestamp, byte[] nonce, byte[] payload) {
        ByteBuffer buffer = ByteBuffer.allocate(4 + 1 + 1 + 16 + 8 + 16 + payload.length);
        buffer.putInt(MAGIC);
        buffer.put(VERSION);
        buffer.put(type);
        buffer.putLong(playerId.getMostSignificantBits());
        buffer.putLong(playerId.getLeastSignificantBits());
        buffer.putLong(timestamp);
        buffer.put(nonce);
        buffer.put(payload);
        return buffer.array();
    }

    private static UUID uuid(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    private void cleanup() {
        long now = Instant.now().toEpochMilli();
        long previous = lastCleanup.get();
        if (now - previous < 5_000L || !lastCleanup.compareAndSet(previous, now)) {
            return;
        }
        long cutoff = now - MAX_SKEW_MS * 2;
        seenNonces.entrySet().removeIf(entry -> entry.getValue() < cutoff);
    }

    public record VerifiedMessage(boolean valid, String reason, byte type, UUID playerId, byte[] payload, long timestamp) {
        static VerifiedMessage invalid(String reason) {
            return new VerifiedMessage(false, reason, (byte) 0, null, new byte[0], 0L);
        }

        static VerifiedMessage ok(byte type, UUID playerId, byte[] payload, long timestamp) {
            return new VerifiedMessage(true, "", type, playerId, payload, timestamp);
        }
    }
}
