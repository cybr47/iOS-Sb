package dev.cybr47.iossb.core;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Module preferences.
 *
 * @param enabled        master switch
 * @param batteryPercent where the percentage next to the battery is shown
 * @param networkType    show 4G / 5G next to the mobile signal while on mobile data
 * @param clockGap       gap between the clock and the notification icons, in dp
 * @param scales         size of each {@link StatusIcon}, 50 to 150 percent, in enum order
 * @param notificationRoundness notification corner radius, 0 to 100 percent of One UI's own
 * @param continuousCorners     draw notification corners with iOS-style continuous curvature
 */
public record BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                          int clockGap, List<Integer> scales, int notificationRoundness,
                          boolean continuousCorners) {
    public static final String GROUP = "status_bar";
    public static final String KEY = "settings";
    public static final int MIN_SCALE = 50, MAX_SCALE = 150, DEFAULT_SCALE = 100;
    public static final int MIN_CLOCK_GAP = 0, MAX_CLOCK_GAP = 16, DEFAULT_CLOCK_GAP = 6;
    public static final int DEFAULT_ROUNDNESS = 100;
    public static final BarSettings DEFAULT = new BarSettings(true, BatteryPercent.EVERYWHERE, true,
            DEFAULT_CLOCK_GAP, List.of(), DEFAULT_ROUNDNESS, true);

    /** Icons the module draws, in the order the resize menu lists them. */
    public enum StatusIcon {
        SIGNAL("Mobile signal"),
        NETWORK("4G / 5G"),
        WIFI("Wi-Fi"),
        AIRPLANE("Airplane mode"),
        BATTERY("Battery"),
        PERCENT("Battery percentage");

        public final String label;

        StatusIcon(String label) {
            this.label = label;
        }
    }

    public enum BatteryPercent {
        PANEL, EVERYWHERE, HIDDEN;

        public boolean shows(boolean panel) {
            return this == EVERYWHERE || (panel && this == PANEL);
        }
    }

    public BarSettings {
        if (batteryPercent == null) batteryPercent = BatteryPercent.EVERYWHERE;
        clockGap = clamp(clockGap, MIN_CLOCK_GAP, MAX_CLOCK_GAP);
        List<Integer> normalized = new ArrayList<>(StatusIcon.values().length);
        for (int i = 0; i < StatusIcon.values().length; i++) {
            Integer value = scales != null && i < scales.size() ? scales.get(i) : null;
            normalized.add(clamp(value == null ? DEFAULT_SCALE : value, MIN_SCALE, MAX_SCALE));
        }
        scales = List.copyOf(normalized);
        notificationRoundness = clamp(notificationRoundness, 0, 100);
    }

    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales) {
        this(enabled, batteryPercent, networkType, clockGap, scales, DEFAULT_ROUNDNESS, true);
    }

    public BarSettings withNotificationRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, value, continuousCorners);
    }

    public BarSettings withContinuousCorners(boolean value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, value);
    }

    /** True when notification corners differ from One UI's. Independent of the status bar switch. */
    public boolean customCorners() {
        return continuousCorners || notificationRoundness != DEFAULT_ROUNDNESS;
    }

    public int scale(StatusIcon icon) {
        return scales.get(icon.ordinal());
    }

    /** Multiplier for drawing, 0.5 to 1.5. */
    public float factor(StatusIcon icon) {
        return scale(icon) / 100f;
    }

    public BarSettings withScale(StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(scales);
        next.set(icon.ordinal(), value);
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, next, notificationRoundness, continuousCorners);
    }

    public BarSettings withEnabled(boolean value) {
        return new BarSettings(value, batteryPercent, networkType, clockGap, scales, notificationRoundness, continuousCorners);
    }

    public BarSettings withBatteryPercent(BatteryPercent value) {
        return new BarSettings(enabled, value, networkType, clockGap, scales, notificationRoundness, continuousCorners);
    }

    public BarSettings withNetworkType(boolean value) {
        return new BarSettings(enabled, batteryPercent, value, clockGap, scales, notificationRoundness, continuousCorners);
    }

    public BarSettings withClockGap(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, value, scales, notificationRoundness, continuousCorners);
    }

    public static BarSettings read(SharedPreferences preferences) {
        return decode(preferences.getString(KEY, ""));
    }

    /**
     * Version 5: switch, percentage, network type, clock gap, notification roundness, continuous
     * corners, then one scale per StatusIcon (new icons can be appended later).
     */
    public String encode() {
        List<String> fields = new ArrayList<>(List.of("5", flag(enabled), batteryPercent.name(),
                flag(networkType), Integer.toString(clockGap), Integer.toString(notificationRoundness),
                flag(continuousCorners)));
        for (int value : scales) fields.add(Integer.toString(value));
        return String.join("\n", fields);
    }

    /**
     * Reads version 4. Version 3 keeps everything and maps its 4G / 5G size to {@link
     * StatusIcon#NETWORK}; versions 1 and 2 keep the switch and percentage mode.
     */
    public static BarSettings decode(String value) {
        if (value == null) return DEFAULT;
        String[] fields = value.split("\n");
        try {
            if (fields.length >= 7 && fields[0].equals("5")) {
                List<Integer> scales = new ArrayList<>();
                for (int i = 7; i < fields.length; i++) scales.add(Integer.parseInt(fields[i]));
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales,
                        Integer.parseInt(fields[5]), fields[6].equals("1"));
            }
            if (fields.length >= 5 && fields[0].equals("4")) {
                List<Integer> scales = new ArrayList<>();
                for (int i = 5; i < fields.length; i++) scales.add(Integer.parseInt(fields[i]));
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales);
            }
            if (fields.length == 6 && fields[0].equals("3")) {
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[5]), List.of())
                        .withScale(StatusIcon.NETWORK, Integer.parseInt(fields[4]));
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
