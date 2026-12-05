package dev.cybr47.iossb.core;

import android.content.SharedPreferences;

public record BarSettings(boolean enabled, String customCarrier, BatteryPercent batteryPercent,
                          ClockFormat clockFormat, boolean amPm, boolean panelCarrier,
                          boolean panelCellularOnWifi) {
    public static final String GROUP = "status_bar";
    public static final String KEY = "settings";
    public static final BarSettings DEFAULT = new BarSettings(true, null,
            BatteryPercent.EVERYWHERE, ClockFormat.SYSTEM, true, true, false);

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

    public String encode() {
        return String.join("\n", "1", flag(enabled), batteryPercent.name(), clockFormat.name(),
                flag(amPm), flag(panelCarrier), flag(panelCellularOnWifi),
                flag(customCarrier != null), customCarrier == null ? "" : customCarrier);
    }

    public static BarSettings decode(String value) {
        String[] fields = value.split("\n", 9);
        if (fields.length != 9 || !fields[0].equals("1")) return DEFAULT;
        try {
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
