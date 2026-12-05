package dev.cybr47.iossb.core;

import android.content.SharedPreferences;

public record BarSettings(boolean enabled, String customCarrier, BatteryPercent batteryPercent,
                          ClockFormat clockFormat, boolean amPm, boolean panelCarrier,
                          boolean panelCellularOnWifi, int networkScale) {
    public static final String GROUP = "status_bar";
    public static final String KEY = "settings";
    public static final int MIN_NETWORK_SCALE = 50;
    public static final int MAX_NETWORK_SCALE = 150;
    public static final int DEFAULT_NETWORK_SCALE = 100;
    public static final BarSettings DEFAULT = new BarSettings(true, null,
            BatteryPercent.EVERYWHERE, ClockFormat.SYSTEM, true, true, false, DEFAULT_NETWORK_SCALE);

    public BarSettings {
        networkScale = Math.max(MIN_NETWORK_SCALE, Math.min(MAX_NETWORK_SCALE, networkScale));
    }

    public BarSettings(boolean enabled, String customCarrier, BatteryPercent batteryPercent,
                       ClockFormat clockFormat, boolean amPm, boolean panelCarrier,
                       boolean panelCellularOnWifi) {
        this(enabled, customCarrier, batteryPercent, clockFormat, amPm, panelCarrier,
                panelCellularOnWifi, DEFAULT_NETWORK_SCALE);
    }

    public BarSettings withNetworkScale(int scale) {
        return new BarSettings(enabled, customCarrier, batteryPercent, clockFormat, amPm,
                panelCarrier, panelCellularOnWifi, scale);
    }

    public enum BatteryPercent {
        PANEL, EVERYWHERE, HIDDEN;

        public boolean shows(boolean panel) {
            return this == EVERYWHERE || (panel && this == PANEL);
        }
    }

    public enum ClockFormat {
        SYSTEM, TWELVE, TWENTY_FOUR;

        public boolean is24Hour(boolean system24Hour) {
            return this == TWENTY_FOUR || (this == SYSTEM && system24Hour);
        }
    }

    public static BarSettings read(SharedPreferences preferences) {
        return decode(preferences.getString(KEY, ""));
    }

    /** Version 2 adds the network type scale. The carrier text stays last because it may contain newlines. */
    public String encode() {
        return String.join("\n", "2", flag(enabled), batteryPercent.name(), clockFormat.name(),
                flag(amPm), flag(panelCarrier), flag(panelCellularOnWifi), Integer.toString(networkScale),
                flag(customCarrier != null), customCarrier == null ? "" : customCarrier);
    }

    public static BarSettings decode(String value) {
        try {
            if (value.startsWith("2\n")) {
                String[] fields = value.split("\n", 10);
                if (fields.length != 10) return DEFAULT;
                return new BarSettings(fields[1].equals("1"), fields[8].equals("1") ? fields[9] : null,
                        BatteryPercent.valueOf(fields[2]), ClockFormat.valueOf(fields[3]),
                        fields[4].equals("1"), fields[5].equals("1"), fields[6].equals("1"),
                        Integer.parseInt(fields[7]));
            }
            String[] fields = value.split("\n", 9);
            if (fields.length != 9 || !fields[0].equals("1")) return DEFAULT;
            return new BarSettings(fields[1].equals("1"), fields[7].equals("1") ? fields[8] : null,
                    BatteryPercent.valueOf(fields[2]), ClockFormat.valueOf(fields[3]),
                    fields[4].equals("1"), fields[5].equals("1"), fields[6].equals("1"));
        } catch (IllegalArgumentException badValue) {
            return DEFAULT;
        }
    }

    private static String flag(boolean value) {
        return value ? "1" : "0";
    }
}
