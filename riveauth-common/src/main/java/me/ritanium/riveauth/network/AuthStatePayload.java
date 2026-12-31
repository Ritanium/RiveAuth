package me.ritanium.riveauth.network;

import me.ritanium.riveauth.api.AccountType;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public record AuthStatePayload(
        boolean authenticated,
        boolean registered,
        AccountType accountType,
        String username,
        long sessionExpiresAt
) {
    public byte[] encode() {
        byte[] name = username.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(1 + 1 + 1 + 2 + name.length + 8);
        buffer.put((byte) (authenticated ? 1 : 0));
        buffer.put((byte) (registered ? 1 : 0));
        buffer.put((byte) (accountType == null ? 0 : accountType.ordinal() + 1));
        buffer.putShort((short) name.length);
        buffer.put(name);
        buffer.putLong(sessionExpiresAt);
        return buffer.array();
    }

    public static AuthStatePayload decode(byte[] payload) {
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        boolean authenticated = buffer.get() == 1;
        boolean registered = buffer.get() == 1;
        int type = buffer.get();
        AccountType accountType = type == 0 ? null : AccountType.values()[type - 1];
        int length = Short.toUnsignedInt(buffer.getShort());
        byte[] name = new byte[length];
        buffer.get(name);
        long expires = buffer.getLong();
        return new AuthStatePayload(authenticated, registered, accountType, new String(name, StandardCharsets.UTF_8), expires);
    }
}
