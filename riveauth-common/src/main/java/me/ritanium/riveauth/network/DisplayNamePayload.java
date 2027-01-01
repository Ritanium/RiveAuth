package me.ritanium.riveauth.network;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class DisplayNamePayload {
    private DisplayNamePayload() {
    }

    public static byte[] encode(String displayName) {
        byte[] value = (displayName == null ? "" : displayName).getBytes(StandardCharsets.UTF_8);
        if (value.length > 512) {
            throw new IllegalArgumentException("display name is too long");
        }
        ByteBuffer buffer = ByteBuffer.allocate(2 + value.length);
        buffer.putShort((short) value.length);
        buffer.put(value);
        return buffer.array();
    }

    public static String decode(byte[] payload) {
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
}
