package me.ritanium.riveauth.network;

public final class DisplayNameStatus {
    public static final byte RESOLVED = 1;
    public static final byte UNAVAILABLE = 2;
    public static final byte FAILED = 3;

    private DisplayNameStatus() {
    }

    public static boolean known(byte status) {
        return status == RESOLVED || status == UNAVAILABLE || status == FAILED;
    }
}
