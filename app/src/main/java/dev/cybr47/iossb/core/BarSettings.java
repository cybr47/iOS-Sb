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
 * @param scales         size of each {@link StatusIcon} in tenths of a percent (500 to 1500, so
 *                       50.0% to 150.0%), in enum order
 * @param notificationRoundness notification corner radius, 0 to 100 percent of One UI's own
 * @param continuousCorners     draw notification corners with iOS-style continuous curvature
 * @param offsets        vertical position of each {@link StatusIcon} in tenths of a dp, positive
 *                       moves it up (-160 to 160, so -16.0 to 16.0 dp; 0 is centred), in enum order
 * @param gaps           space to the left of each {@link StatusIcon} in tenths of a dp (0 to 160,
 *                       so 0.0 to 16.0 dp; from -80 for One UI's own icons), in enum order
 * @param mediaRoundness music card corner radius, 0 to 100 percent of One UI's own
 * @param musicWaves     how the waves of One UI's music card animate
 */
public record BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                          int clockGap, List<Integer> scales, int notificationRoundness,
                          boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                          int mediaRoundness, MusicWaves musicWaves) {
    public static final String GROUP = "status_bar";
    public static final String KEY = "settings";
    /** Icon sizes, heights and gaps are stored in tenths: 0.1% and 0.1 dp steps. */
    public static final int TENTHS = 10;
    /** Icon size range in percent. */
    public static final int MIN_SCALE = 50, MAX_SCALE = 150, DEFAULT_SCALE = 100;
    public static final int MIN_CLOCK_GAP = 0, MAX_CLOCK_GAP = 16, DEFAULT_CLOCK_GAP = 6;
    public static final int DEFAULT_ROUNDNESS = 100;
    /** Vertical offset range; the Quick Settings strip leaves this much room above and below. */
    public static final int MAX_OFFSET = 16;
    public static final int MIN_ICON_GAP = 0, MAX_ICON_GAP = 16, MIN_NATIVE_GAP = -8;
    public static final BarSettings DEFAULT = new BarSettings(true, BatteryPercent.EVERYWHERE, true,
            DEFAULT_CLOCK_GAP, List.of(), DEFAULT_ROUNDNESS, true, List.of(), List.of(), DEFAULT_ROUNDNESS,
            MusicWaves.SMOOTH);

    /** How the animated waves of One UI's music card behave. */
    public enum MusicWaves {
        /** Waves animate, but hold still while the shade or panel is moving, so it opens smoothly. */
        SMOOTH("Smooth: hold still while the panel moves"),
        /** One UI's behaviour: waves redraw on every frame, even during panel motion. */
        ALWAYS("Always animate (One UI)"),
        /** Waves stay still, as when the music is paused. */
        OFF("Off");

        public final String label;

        MusicWaves(String label) {
            this.label = label;
        }
    }

    /**
     * Icons whose size and position can be set: the iOS icons, One UI's home clock, and the icons
     * One UI itself shows in its status icon strip. Saved settings refer to them by position, so
     * new ones go at the end; {@link #HOME} and {@link #PANEL} give the order on screen.
     */
    public enum StatusIcon {
        SIGNAL("Mobile signal", 4),
        NETWORK("4G / 5G", 3),
        WIFI("Wi-Fi", 4),
        AIRPLANE("Airplane mode", 0),
        BATTERY("Battery", 3),
        PERCENT("Battery percentage", 6),
        /**
         * One UI's clock on the home status bar (not the Quick Settings or shade clock). Size and
         * height only: its gap is "Gap between clock and notification icons".
         */
        CLOCK("Clock", 0, false),

        // One UI's own icons, by the framework's status_bar_* slot names.
        HOTSPOT("Mobile hotspot", "hotspot"),
        SILENT("Silent", "mute"),
        VIBRATE("Vibrate", "volume"),
        DO_NOT_DISTURB("Do Not Disturb", "zen"),
        LOCATION("Location", "location"),
        WORK_PROFILE("Work profile", "managed_profile"),
        BLUETOOTH("Bluetooth", "bluetooth", "bluetooth_connected"),
        VPN("VPN", "vpn"),
        ALARM("Alarm", "alarm_clock"),
        NFC("NFC", "nfc"),
        HEADSET("Headphones", "headset"),
        ROTATION("Rotation lock", "rotate"),
        DATA_SAVER("Data saver", "data_saver");

        /**
         * Icons the home status bar can show. For One UI's icons this is the part of SystemUI's
         * {@code config_status_bar_system_icon_allowlist} listed here: the home and lock screen
         * bars drop every icon that is not in it.
         */
        public static final List<StatusIcon> HOME = List.of(SIGNAL, WIFI, NETWORK, AIRPLANE, BATTERY, PERCENT,
                CLOCK, HOTSPOT, SILENT, VIBRATE, DO_NOT_DISTURB, LOCATION, WORK_PROFILE);
        /** Icons outside that list, which One UI shows only in the Quick Settings and shade header. */
        public static final List<StatusIcon> PANEL = List.of(BLUETOOTH, VPN, ALARM, NFC, HEADSET, ROTATION,
                DATA_SAVER);

        public final String label;
        /** Names of One UI's icon slots this stands for; empty for the icons the module draws. */
        public final List<String> slots;
        /**
         * Space to the icon's left as the module has always drawn it. Airplane mode is the first
         * icon of the group, so its gap separates it from One UI's own system icons.
         */
        public final int defaultGap;
        /** Whether the icon has a gap slider. */
        public final boolean hasGap;

        StatusIcon(String label, int defaultGap) {
            this(label, defaultGap, true);
        }

        StatusIcon(String label, int defaultGap, boolean hasGap) {
            this.label = label;
            this.defaultGap = defaultGap;
            this.hasGap = hasGap;
            slots = List.of();
        }

        /** An icon of One UI's: its gap is added to the space One UI leaves, so 0 is stock. */
        StatusIcon(String label, String... slots) {
            this.label = label;
            this.slots = List.of(slots);
            defaultGap = 0;
            hasGap = true;
        }

        /** True for an icon One UI places itself. */
        public boolean isNative() {
            return !slots.isEmpty();
        }

        /** Smallest gap in dp. One UI's icons can also move closer together than stock. */
        public int minGap() {
            return isNative() ? MIN_NATIVE_GAP : MIN_ICON_GAP;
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
            normalized.add(clamp(value == null ? DEFAULT_SCALE * TENTHS : value,
                    MIN_SCALE * TENTHS, MAX_SCALE * TENTHS));
        }
        scales = List.copyOf(normalized);
        notificationRoundness = clamp(notificationRoundness, 0, 100);
        mediaRoundness = clamp(mediaRoundness, 0, 100);
        if (musicWaves == null) musicWaves = MusicWaves.SMOOTH;
        List<Integer> shifted = new ArrayList<>(StatusIcon.values().length);
        List<Integer> spaced = new ArrayList<>(StatusIcon.values().length);
        for (StatusIcon icon : StatusIcon.values()) {
            int i = icon.ordinal();
            Integer offset = offsets != null && i < offsets.size() ? offsets.get(i) : null;
            shifted.add(clamp(offset == null ? 0 : offset, -MAX_OFFSET * TENTHS, MAX_OFFSET * TENTHS));
            Integer gap = gaps != null && i < gaps.size() ? gaps.get(i) : null;
            spaced.add(clamp(gap == null ? icon.defaultGap * TENTHS : gap,
                    icon.minGap() * TENTHS, MAX_ICON_GAP * TENTHS));
        }
        offsets = List.copyOf(shifted);
        gaps = List.copyOf(spaced);
    }

    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales) {
        this(enabled, batteryPercent, networkType, clockGap, scales, DEFAULT_ROUNDNESS, true, List.of(), List.of(),
                DEFAULT_ROUNDNESS, MusicWaves.SMOOTH);
    }

    public BarSettings withNotificationRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, value, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves);
    }

    public BarSettings withMediaRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, value, musicWaves);
    }

    public BarSettings withMusicWaves(MusicWaves value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, value);
    }

    public BarSettings withContinuousCorners(boolean value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, value,
                offsets, gaps, mediaRoundness, musicWaves);
    }

    /** Vertical offset in tenths of a dp, positive is up. */
    public int offsetTenths(StatusIcon icon) {
        return offsets.get(icon.ordinal());
    }

    /** Vertical offset in dp, positive is up. */
    public float offset(StatusIcon icon) {
        return offsetTenths(icon) / (float) TENTHS;
    }

    /** @param value offset in tenths of a dp */
    public BarSettings withOffset(StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(offsets);
        next.set(icon.ordinal(), value);
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, next, gaps, mediaRoundness, musicWaves);
    }

    /** True when an icon can reach outside the space One UI's layout gives it. */
    public boolean overflows() {
        for (StatusIcon icon : StatusIcon.values()) {
            if (offsetTenths(icon) != 0) return true;
            if (icon.isNative() && (scaleTenths(icon) > DEFAULT_SCALE * TENTHS || gapTenths(icon) < 0)) return true;
        }
        return false;
    }

    /** True when the icon has a size, position or gap other than its default. */
    public boolean adjusted(StatusIcon icon) {
        return scaleTenths(icon) != DEFAULT_SCALE * TENTHS || offsetTenths(icon) != 0
                || gapTenths(icon) != icon.defaultGap * TENTHS;
    }

    /** Space to the icon's left in tenths of a dp. */
    public int gapTenths(StatusIcon icon) {
        return gaps.get(icon.ordinal());
    }

    /** Space to the icon's left in dp. */
    public float gap(StatusIcon icon) {
        return gapTenths(icon) / (float) TENTHS;
    }

    /** @param value gap in tenths of a dp */
    public BarSettings withGap(StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(gaps);
        next.set(icon.ordinal(), value);
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, next, mediaRoundness, musicWaves);
    }

    /** Size, position and gap of one icon back to their defaults. */
    public BarSettings resetIcon(StatusIcon icon) {
        return withScale(icon, DEFAULT_SCALE * TENTHS).withOffset(icon, 0).withGap(icon, icon.defaultGap * TENTHS);
    }

    /** Sizes, positions and gaps of every icon back to their defaults. */
    public BarSettings resetIcons() {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, List.of(), notificationRoundness,
                continuousCorners, List.of(), List.of(), mediaRoundness, musicWaves);
    }

    /** True when notification corners differ from One UI's. Independent of the status bar switch. */
    public boolean customCorners() {
        return continuousCorners || notificationRoundness != DEFAULT_ROUNDNESS;
    }

    /** True when the music card's corners differ from One UI's. */
    public boolean customMediaCorners() {
        return continuousCorners || mediaRoundness != DEFAULT_ROUNDNESS;
    }

    /** Size in tenths of a percent. */
    public int scaleTenths(StatusIcon icon) {
        return scales.get(icon.ordinal());
    }

    /** Size in percent. */
    public float scale(StatusIcon icon) {
        return scaleTenths(icon) / (float) TENTHS;
    }

    /** Multiplier for drawing, 0.5 to 1.5. */
    public float factor(StatusIcon icon) {
        return scaleTenths(icon) / (100f * TENTHS);
    }

    /** @param value size in tenths of a percent */
    public BarSettings withScale(StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(scales);
        next.set(icon.ordinal(), value);
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, next, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves);
    }

    public BarSettings withEnabled(boolean value) {
        return new BarSettings(value, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves);
    }

    public BarSettings withBatteryPercent(BatteryPercent value) {
        return new BarSettings(enabled, value, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves);
    }

    public BarSettings withNetworkType(boolean value) {
        return new BarSettings(enabled, batteryPercent, value, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves);
    }

    public BarSettings withClockGap(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, value, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves);
    }

    public static BarSettings read(SharedPreferences preferences) {
        return decode(preferences.getString(KEY, ""));
    }

    /**
     * Version 9: switch, percentage, network type, clock gap, notification roundness, continuous
     * corners, the icon count n, then n scales, n vertical offsets and n gaps in StatusIcon order
     * (new icons can be appended later), then the music card roundness and the music wave mode.
     * Scales, offsets and gaps are in tenths; version 8 lacked the wave mode, and version 7 had
     * version 8's layout in whole percent and dp.
     */
    public String encode() {
        List<String> fields = new ArrayList<>(List.of("9", flag(enabled), batteryPercent.name(),
                flag(networkType), Integer.toString(clockGap), Integer.toString(notificationRoundness),
                flag(continuousCorners), Integer.toString(scales.size())));
        for (int value : scales) fields.add(Integer.toString(value));
        for (int value : offsets) fields.add(Integer.toString(value));
        for (int value : gaps) fields.add(Integer.toString(value));
        fields.add(Integer.toString(mediaRoundness));
        fields.add(musicWaves.name());
        return String.join("\n", fields);
    }

    /**
     * Reads versions 4 to 9; older versions get default offsets and gaps. Version 3 keeps
     * everything and maps its 4G / 5G size to {@link StatusIcon#NETWORK}; versions 1 and 2 keep
     * the switch and percentage mode.
     */
    public static BarSettings decode(String value) {
        if (value == null) return DEFAULT;
        String[] fields = value.split("\n");
        try {
            boolean v9 = fields[0].equals("9"), v8 = v9 || fields[0].equals("8"), v7 = v8 || fields[0].equals("7");
            if (fields.length >= 8 && (v7 || fields[0].equals("6"))) {
                int count = Integer.parseInt(fields[7]);
                if (count < 0 || fields.length < 8 + 3 * count + (v9 ? 2 : v7 ? 1 : 0)) return DEFAULT;
                // Before version 8 these were whole percent and dp.
                int unit = v8 ? 1 : TENTHS;
                List<Integer> scales = new ArrayList<>(), offsets = new ArrayList<>(), gaps = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    scales.add(Integer.parseInt(fields[8 + i]) * unit);
                    offsets.add(Integer.parseInt(fields[8 + count + i]) * unit);
                    gaps.add(Integer.parseInt(fields[8 + 2 * count + i]) * unit);
                }
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales,
                        Integer.parseInt(fields[5]), fields[6].equals("1"), offsets, gaps,
                        v7 ? Integer.parseInt(fields[8 + 3 * count]) : DEFAULT_ROUNDNESS,
                        v9 ? MusicWaves.valueOf(fields[9 + 3 * count]) : MusicWaves.SMOOTH);
            }
            if (fields.length >= 7 && fields[0].equals("5")) {
                List<Integer> scales = new ArrayList<>();
                for (int i = 7; i < fields.length; i++) scales.add(Integer.parseInt(fields[i]) * TENTHS);
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales,
                        Integer.parseInt(fields[5]), fields[6].equals("1"), List.of(), List.of(),
                        DEFAULT_ROUNDNESS, MusicWaves.SMOOTH);
            }
            if (fields.length >= 5 && fields[0].equals("4")) {
                List<Integer> scales = new ArrayList<>();
                for (int i = 5; i < fields.length; i++) scales.add(Integer.parseInt(fields[i]) * TENTHS);
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales);
            }
            if (fields.length == 6 && fields[0].equals("3")) {
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[5]), List.of())
                        .withScale(StatusIcon.NETWORK, Integer.parseInt(fields[4]) * TENTHS);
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
