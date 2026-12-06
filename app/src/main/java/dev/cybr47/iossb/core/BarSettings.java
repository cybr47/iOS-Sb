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
 * @param offsets        vertical position of each {@link StatusIcon} in dp, positive moves it up
 *                       (-16 to 16, 0 is centred), in enum order
 * @param gaps           space to the left of each {@link StatusIcon} in dp (0 to 16), in enum order
 * @param mediaRoundness music card corner radius, 0 to 100 percent of One UI's own
 */
public record BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                          int clockGap, List<Integer> scales, int notificationRoundness,
                          boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                          int mediaRoundness) {
    public static final String GROUP = "status_bar";
    public static final String KEY = "settings";
    public static final int MIN_SCALE = 50, MAX_SCALE = 150, DEFAULT_SCALE = 100;
    public static final int MIN_CLOCK_GAP = 0, MAX_CLOCK_GAP = 16, DEFAULT_CLOCK_GAP = 6;
    public static final int DEFAULT_ROUNDNESS = 100;
    /** Vertical offset range; the Quick Settings strip leaves this much room above and below. */
    public static final int MAX_OFFSET = 16;
    public static final int MIN_ICON_GAP = 0, MAX_ICON_GAP = 16;
    public static final BarSettings DEFAULT = new BarSettings(true, BatteryPercent.EVERYWHERE, true,
            DEFAULT_CLOCK_GAP, List.of(), DEFAULT_ROUNDNESS, true, List.of(), List.of(), DEFAULT_ROUNDNESS);

    /** Icons the module draws, in the order the resize menu lists them. */
    public enum StatusIcon {
        SIGNAL("Mobile signal", 4),
        NETWORK("4G / 5G", 3),
        WIFI("Wi-Fi", 4),
        AIRPLANE("Airplane mode", 0),
        BATTERY("Battery", 3),
        PERCENT("Battery percentage", 6);

        public final String label;
        /**
         * Space to the icon's left as the module has always drawn it. Airplane mode is the first
         * icon of the group, so its gap separates it from One UI's own system icons.
         */
        public final int defaultGap;

        StatusIcon(String label, int defaultGap) {
            this.label = label;
            this.defaultGap = defaultGap;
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
        mediaRoundness = clamp(mediaRoundness, 0, 100);
        List<Integer> shifted = new ArrayList<>(StatusIcon.values().length);
        List<Integer> spaced = new ArrayList<>(StatusIcon.values().length);
        for (StatusIcon icon : StatusIcon.values()) {
            int i = icon.ordinal();
            Integer offset = offsets != null && i < offsets.size() ? offsets.get(i) : null;
            shifted.add(clamp(offset == null ? 0 : offset, -MAX_OFFSET, MAX_OFFSET));
            Integer gap = gaps != null && i < gaps.size() ? gaps.get(i) : null;
            spaced.add(clamp(gap == null ? icon.defaultGap : gap, MIN_ICON_GAP, MAX_ICON_GAP));
        }
        offsets = List.copyOf(shifted);
        gaps = List.copyOf(spaced);
    }

    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales) {
        this(enabled, batteryPercent, networkType, clockGap, scales, DEFAULT_ROUNDNESS, true, List.of(), List.of(),
                DEFAULT_ROUNDNESS);
    }

    public BarSettings withNotificationRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, value, continuousCorners,
                offsets, gaps, mediaRoundness);
    }

    public BarSettings withMediaRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, value);
    }

    public BarSettings withContinuousCorners(boolean value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, value,
                offsets, gaps, mediaRoundness);
    }

    /** Vertical offset in dp, positive is up. */
    public int offset(StatusIcon icon) {
        return offsets.get(icon.ordinal());
    }

    public BarSettings withOffset(StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(offsets);
        next.set(icon.ordinal(), value);
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, next, gaps, mediaRoundness);
    }

    /** Largest offset in either direction, in dp. */
    public int maxOffset() {
        int max = 0;
        for (int value : offsets) max = Math.max(max, Math.abs(value));
        return max;
    }

    /** Space to the icon's left in dp. */
    public int gap(StatusIcon icon) {
        return gaps.get(icon.ordinal());
    }

    public BarSettings withGap(StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(gaps);
        next.set(icon.ordinal(), value);
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, next, mediaRoundness);
    }

    /** Size, position and gap of one icon back to their defaults. */
    public BarSettings resetIcon(StatusIcon icon) {
        return withScale(icon, DEFAULT_SCALE).withOffset(icon, 0).withGap(icon, icon.defaultGap);
    }

    /** Sizes, positions and gaps of every icon back to their defaults. */
    public BarSettings resetIcons() {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, List.of(), notificationRoundness,
                continuousCorners, List.of(), List.of(), mediaRoundness);
    }

    /** True when notification corners differ from One UI's. Independent of the status bar switch. */
    public boolean customCorners() {
        return continuousCorners || notificationRoundness != DEFAULT_ROUNDNESS;
    }

    /** True when the music card's corners differ from One UI's. */
    public boolean customMediaCorners() {
        return continuousCorners || mediaRoundness != DEFAULT_ROUNDNESS;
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
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, next, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness);
    }

    public BarSettings withEnabled(boolean value) {
        return new BarSettings(value, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness);
    }

    public BarSettings withBatteryPercent(BatteryPercent value) {
        return new BarSettings(enabled, value, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness);
    }

    public BarSettings withNetworkType(boolean value) {
        return new BarSettings(enabled, batteryPercent, value, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness);
    }

    public BarSettings withClockGap(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, value, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness);
    }

    public static BarSettings read(SharedPreferences preferences) {
        return decode(preferences.getString(KEY, ""));
    }

    /**
     * Version 7: switch, percentage, network type, clock gap, notification roundness, continuous
     * corners, the icon count n, then n scales, n vertical offsets and n gaps in StatusIcon order
     * (new icons can be appended later), then the music card roundness.
     */
    public String encode() {
        List<String> fields = new ArrayList<>(List.of("7", flag(enabled), batteryPercent.name(),
                flag(networkType), Integer.toString(clockGap), Integer.toString(notificationRoundness),
                flag(continuousCorners), Integer.toString(scales.size())));
        for (int value : scales) fields.add(Integer.toString(value));
        for (int value : offsets) fields.add(Integer.toString(value));
        for (int value : gaps) fields.add(Integer.toString(value));
        fields.add(Integer.toString(mediaRoundness));
        return String.join("\n", fields);
    }

    /**
     * Reads versions 4 to 7; older versions get default offsets and gaps. Version 3 keeps
     * everything and maps its 4G / 5G size to {@link StatusIcon#NETWORK}; versions 1 and 2 keep
     * the switch and percentage mode.
     */
    public static BarSettings decode(String value) {
        if (value == null) return DEFAULT;
        String[] fields = value.split("\n");
        try {
            boolean v7 = fields[0].equals("7");
            if (fields.length >= 8 && (v7 || fields[0].equals("6"))) {
                int count = Integer.parseInt(fields[7]);
                if (count < 0 || fields.length < 8 + 3 * count + (v7 ? 1 : 0)) return DEFAULT;
                List<Integer> scales = new ArrayList<>(), offsets = new ArrayList<>(), gaps = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    scales.add(Integer.parseInt(fields[8 + i]));
                    offsets.add(Integer.parseInt(fields[8 + count + i]));
                    gaps.add(Integer.parseInt(fields[8 + 2 * count + i]));
                }
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales,
                        Integer.parseInt(fields[5]), fields[6].equals("1"), offsets, gaps,
                        v7 ? Integer.parseInt(fields[8 + 3 * count]) : DEFAULT_ROUNDNESS);
            }
            if (fields.length >= 7 && fields[0].equals("5")) {
                List<Integer> scales = new ArrayList<>();
                for (int i = 7; i < fields.length; i++) scales.add(Integer.parseInt(fields[i]));
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales,
                        Integer.parseInt(fields[5]), fields[6].equals("1"), List.of(), List.of(),
                        DEFAULT_ROUNDNESS);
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
