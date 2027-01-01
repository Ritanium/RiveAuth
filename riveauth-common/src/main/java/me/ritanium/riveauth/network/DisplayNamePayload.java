package me.ritanium.riveauth.network;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class DisplayNamePayload {
    private DisplayNamePayload() {
    }

    public static byte[] encodeRequest(UUID requestId) {
        if (requestId == null) {
            throw new IllegalArgumentException("display request id is required");
        }
        ByteBuffer buffer = ByteBuffer.allocate(16);
        putUuid(buffer, requestId);
        return buffer.array();
    }

    public static UUID decodeRequest(byte[] payload) {
        if (payload == null || payload.length != 16) {
            return null;
        }
        return uuid(ByteBuffer.wrap(payload));
    }

    public static byte[] encodeName(UUID requestId, String displayName, byte status) {
        byte[] name = encodeString(displayName);
        ByteBuffer buffer = ByteBuffer.allocate(16 + 1 + name.length);
        putUuid(buffer, requestId);
        buffer.put(status);
        buffer.put(name);
        return buffer.array();
    }

    public static Name decodeName(byte[] payload) {
        if (payload == null || payload.length < 19) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        UUID requestId = uuid(buffer);
        byte status = buffer.get();
        if (!DisplayNameStatus.known(status)) {
            return null;
        }
        byte[] rest = new byte[buffer.remaining()];
        buffer.get(rest);
        return new Name(requestId, decodeString(rest), status);
    }

    public static byte[] encodeLookup(UUID requestId, UUID playerId, String username) {
        byte[] name = encodeString(username);
        ByteBuffer buffer = ByteBuffer.allocate(32 + name.length);
        putUuid(buffer, requestId);
        putUuid(buffer, playerId);
        buffer.put(name);
        return buffer.array();
    }

    public static Lookup decodeLookup(byte[] payload) {
        if (payload == null || payload.length < 34) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        UUID requestId = uuid(buffer);
        UUID playerId = uuid(buffer);
        byte[] rest = new byte[buffer.remaining()];
        buffer.get(rest);
        String username = decodeString(rest);
        if (username.isBlank()) {
            return null;
        }
        return new Lookup(requestId, playerId, username);
    }

    public static byte[] encodeSubject(UUID requestId, String username, String displayName, byte status) {
        byte[] name = encodeString(username);
        byte[] display = encodeString(displayName);
        ByteBuffer buffer = ByteBuffer.allocate(16 + 1 + name.length + display.length);
        putUuid(buffer, requestId);
        buffer.put(status);
        buffer.put(name);
        buffer.put(display);
        return buffer.array();
    }

    public static Subject decodeSubject(byte[] payload) {
        if (payload == null || payload.length < 21) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        UUID requestId = uuid(buffer);
        byte status = buffer.get();
        if (!DisplayNameStatus.known(status) || buffer.remaining() < 2) {
            return null;
        }
        int nameLength = Short.toUnsignedInt(buffer.getShort());
        if (nameLength < 0 || nameLength > buffer.remaining() || nameLength > 16) {
            return null;
        }
        byte[] name = new byte[nameLength];
        buffer.get(name);
        byte[] rest = new byte[buffer.remaining()];
        buffer.get(rest);
        String username = new String(name, StandardCharsets.UTF_8);
        String displayName = decodeString(rest);
        if (username.isBlank()) {
            return null;
        }
        return new Subject(requestId, username, displayName, status);
    }

    private static byte[] encodeString(String value) {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > 512) {
            throw new IllegalArgumentException("display name payload is too long");
        }
        ByteBuffer buffer = ByteBuffer.allocate(2 + bytes.length);
        buffer.putShort((short) bytes.length);
        buffer.put(bytes);
        return buffer.array();
    }

    private static String decodeString(byte[] payload) {
        if (payload == null || payload.length < 2) {
            return "";
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        int length = Short.toUnsignedInt(buffer.getShort());
        if (length < 0 || length > buffer.remaining() || length > 512) {
            return "";
        }
        byte[] value = new byte[length];
        buffer.get(value);
        return new String(value, StandardCharsets.UTF_8);
    }

    private static void putUuid(ByteBuffer buffer, UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("uuid is required");
        }
        buffer.putLong(id.getMostSignificantBits());
        buffer.putLong(id.getLeastSignificantBits());
    }

    private static UUID uuid(ByteBuffer buffer) {
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    public record Name(UUID requestId, String displayName, byte status) {
    }

    public record Lookup(UUID requestId, UUID playerId, String username) {
    }

    public record Subject(UUID requestId, String username, String displayName, byte status) {
    }
}
