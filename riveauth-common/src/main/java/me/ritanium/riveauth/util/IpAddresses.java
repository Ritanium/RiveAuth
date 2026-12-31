package me.ritanium.riveauth.util;

import java.net.InetAddress;
import java.net.InetSocketAddress;

public final class IpAddresses {
    private IpAddresses() {
    }

    public static String stringify(InetSocketAddress address) {
        if (address == null) {
            return "unknown";
        }
        InetAddress inet = address.getAddress();
        if (inet == null) {
            return address.getHostString();
        }
        return inet.getHostAddress();
    }

    public static boolean isValid(String ip) {
        if (ip == null || ip.isBlank() || ip.length() > 45) {
            return false;
        }
        try {
            InetAddress.getByName(ip);
            return !ip.contains(" ");
        } catch (Exception ignored) {
            return false;
        }
    }
}
