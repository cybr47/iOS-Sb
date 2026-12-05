package dev.cybr47.iossb.core;

import android.content.SharedPreferences;

/**
 * Module preferences.
 *
 * @param enabled        master switch
 * @param batteryPercent where the percentage next to the battery is shown
 * @param networkType    show 4G / 5G next to the mobile signal while on mobile data
 * @param networkScale   4G / 5G text size, 50 to 150 percent
 * @param clockGap       gap between the clock and the notification icons, in dp
 */
public record BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                          int networkScale, int clockGap) {
    public static final String GROUP = "status_bar";
    public static final String KEY = "settings";
    public static final int MIN_NETWORK_SCALE = 50, MAX_NETWORK_SCALE = 150, DEFAULT_NETWORK_SCALE = 100;
    public static final int MIN_CLOCK_GAP = 0, MAX_CLOCK_GAP = 16, DEFAULT_CLOCK_GAP = 6;
    public static final BarSettings DEFAULT = new BarSettings(true, BatteryPercent.EVERYWHERE, true,
            DEFAULT_NETWORK_SCALE, DEFAULT_CLOCK_GAP);

    public BarSettings {
        if (batteryPercent == null) batteryPercent = BatteryPercent.EVERYWHERE;
        networkScale = clamp(networkScale, MIN_NETWORK_SCALE, MAX_NETWORK_SCALE);
        clockGap = clamp(clockGap, MIN_CLOCK_GAP, MAX_CLOCK_GAP);
    }

    public enum BatteryPercent {
        PANEL, EVERYWHERE, HIDDEN;

        public boolean shows(boolean panel) {
            return this == EVERYWHERE || (panel && this == PANEL);
        }
    }

    public BarSettings withEnabled(boolean value) {
        return new BarSettings(value, batteryPercent, networkType, networkScale, clockGap);
    }

    public BarSettings withBatteryPercent(BatteryPercent value) {
        return new BarSettings(enabled, value, networkType, networkScale, clockGap);
    }

    public BarSettings withNetworkType(boolean value) {
        return new BarSettings(enabled, batteryPercent, value, networkScale, clockGap);
    }

    public BarSettings withNetworkScale(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, value, clockGap);
    }

    public BarSettings withClockGap(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, networkScale, value);
    }

    public static BarSettings read(SharedPreferences preferences) {
        return decode(preferences.getString(KEY, ""));
    }

    public String encode() {
        return String.join("\n", "3", flag(enabled), batteryPercent.name(), flag(networkType),
                Integer.toString(networkScale), Integer.toString(clockGap));
    }

    /** Reads version 3, and keeps the master switch and percentage mode from versions 1 and 2. */
    public static BarSettings decode(String value) {
        if (value == null) return DEFAULT;
        String[] fields = value.split("\n");
        try {
            if (fields.length == 6 && fields[0].equals("3")) {
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), Integer.parseInt(fields[5]));
            }
            if (fields.length >= 3 && (fields[0].equals("1") || fields[0].equals("2"))) {
                return DEFAULT.withEnabled(fields[1].equals("1"))
                        .withBatteryPercent(BatteryPercent.valueOf(fields[2]));
            }
        } catch (IllegalArgumentException badValue) {
            return DEFAULT;
        }
        return DEFAULT;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String flag(boolean value) {
        return value ? "1" : "0";
    }
}
