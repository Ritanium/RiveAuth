package me.ritanium.riveauth.network;

public final class MessageTypes {
    public static final byte AUTH_STATE = 1;
    public static final byte AUTH_REQUEST = 2;
    public static final byte SPAWN_COMMAND = 3;
    public static final byte AUTH_CONFIRM = 4;
    public static final byte DISPLAY_REQUEST = 5;
    public static final byte DISPLAY_NAME = 6;
    public static final byte DISPLAY_LOOKUP = 7;
    public static final byte DISPLAY_SUBJECT = 8;
    public static final String CHANNEL = "riveauth:main";

    private MessageTypes() {
    }
}
