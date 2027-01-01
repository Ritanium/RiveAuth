package me.ritanium.riveauth.network;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class DisplayNamePayload {
    private DisplayNamePayload() {
    }

    public static byte[] encode(String displayName) {
        return encodeString(displayName);
    }

    public static String decode(byte[] payload) {
        return decodeString(payload);
    }

    public static byte[] encodeLookup(UUID playerId, String username) {
        byte[] name = encodeString(username);
        ByteBuffer buffer = ByteBuffer.allocate(16 + name.length);
        buffer.putLong(playerId.getMostSignificantBits());
        buffer.putLong(playerId.getLeastSignificantBits());
        buffer.put(name);
        return buffer.array();
    }

    public static Lookup decodeLookup(byte[] payload) {
        if (payload == null || payload.length < 18) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        UUID playerId = new UUID(buffer.getLong(), buffer.getLong());
        byte[] rest = new byte[buffer.remaining()];
        buffer.get(rest);
        String username = decodeString(rest);
        if (username.isBlank()) {
            return null;
        }
        return new Lookup(playerId, username);
    }

    public static byte[] encodeSubject(String username, String displayName) {
        byte[] name = encodeString(username);
        byte[] display = encodeString(displayName);
        ByteBuffer buffer = ByteBuffer.allocate(name.length + display.length);
        buffer.put(name);
        buffer.put(display);
        return buffer.array();
    }

    public static Subject decodeSubject(byte[] payload) {
        if (payload == null || payload.length < 4) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(payload);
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
        return new Subject(username, displayName);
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

    public record Lookup(UUID playerId, String username) {
    }

    public record Subject(String username, String displayName) {
    }
}
