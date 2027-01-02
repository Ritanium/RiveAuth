package me.ritanium.riveauth.network;

import me.ritanium.riveauth.api.AccountType;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public record AuthStatePayload(
        boolean authenticated,
        boolean registered,
        AccountType accountType,
        String username,
        long sessionExpiresAt,
        String serverName,
        boolean holdRestrictions,
        boolean mustChangePassword
) {
    public AuthStatePayload(
            boolean authenticated,
            boolean registered,
            AccountType accountType,
            String username,
            long sessionExpiresAt
    ) {
        this(authenticated, registered, accountType, username, sessionExpiresAt, "", false, false);
    }

    public AuthStatePayload(
            boolean authenticated,
            boolean registered,
            AccountType accountType,
            String username,
            long sessionExpiresAt,
            String serverName
    ) {
        this(authenticated, registered, accountType, username, sessionExpiresAt, serverName, false, false);
    }

    public AuthStatePayload(
            boolean authenticated,
            boolean registered,
            AccountType accountType,
            String username,
            long sessionExpiresAt,
            String serverName,
            boolean holdRestrictions
    ) {
        this(authenticated, registered, accountType, username, sessionExpiresAt, serverName, holdRestrictions, false);
    }

    public byte[] encode() {
        byte[] name = username.getBytes(StandardCharsets.UTF_8);
        byte[] server = (serverName == null ? "" : serverName).getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(1 + 1 + 1 + 2 + name.length + 8 + 2 + server.length + 1 + 1);
        buffer.put((byte) (authenticated ? 1 : 0));
        buffer.put((byte) (registered ? 1 : 0));
        buffer.put((byte) (accountType == null ? 0 : accountType.ordinal() + 1));
        buffer.putShort((short) name.length);
        buffer.put(name);
        buffer.putLong(sessionExpiresAt);
        buffer.putShort((short) server.length);
        buffer.put(server);
        buffer.put((byte) (holdRestrictions ? 1 : 0));
        buffer.put((byte) (mustChangePassword ? 1 : 0));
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
        String serverName = "";
        if (buffer.remaining() >= 2) {
            int serverLength = Short.toUnsignedInt(buffer.getShort());
            if (serverLength > 0 && buffer.remaining() >= serverLength) {
                byte[] server = new byte[serverLength];
                buffer.get(server);
                serverName = new String(server, StandardCharsets.UTF_8);
            }
        }
        boolean holdRestrictions = buffer.remaining() >= 1 && buffer.get() == 1;
        boolean mustChangePassword = buffer.remaining() >= 1 && buffer.get() == 1;
        return new AuthStatePayload(
                authenticated,
                registered,
                accountType,
                new String(name, StandardCharsets.UTF_8),
                expires,
                serverName,
                holdRestrictions,
                mustChangePassword
        );
    }
}
