package me.ritanium.riveauth.util;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class AdminTimes {
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter
            .ofPattern("yyyy-MM-dd h:mm:ss a", Locale.US)
            .withZone(ZoneOffset.UTC);

    private AdminTimes() {
    }

    public static String format(Instant instant) {
        if (instant == null) {
            return "-";
        }
        return DISPLAY.format(instant).toLowerCase(Locale.US);
    }
}
