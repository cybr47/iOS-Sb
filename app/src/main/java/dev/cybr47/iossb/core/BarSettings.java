package dev.cybr47.iossb.core;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Module preferences.
 *
 * <p>Icon size, height and gap are kept twice: once for the status bar (home and lock screen)
 * and once for the panel header (Quick Settings and notification shade), so the two can differ.
 * Methods that read or change them take {@code panel}: false for the status bar, true for the panel.
 *
 * @param enabled        master switch
 * @param batteryPercent where the percentage next to the battery is shown
 * @param networkType    show 4G / 5G next to the mobile signal while on mobile data
 * @param clockGap       gap between the clock and the notification icons, in dp
 * @param scales         status bar size of each {@link StatusIcon} in tenths of a percent (500 to
 *                       1500, so 50.0% to 150.0%), in enum order
 * @param notificationRoundness notification corner radius, 0 to 100 percent of One UI's own
 * @param continuousCorners     draw notification corners with iOS-style continuous curvature
 * @param offsets        status bar vertical position of each {@link StatusIcon} in tenths of a dp,
 *                       positive moves it up (-160 to 160, so -16.0 to 16.0 dp; 0 is centred)
 * @param gaps           status bar space to the left of each {@link StatusIcon} in tenths of a dp
 *                       (0 to 160, so 0.0 to 16.0 dp; from -80 for One UI's own icons)
 * @param mediaRoundness music card corner radius, 0 to 100 percent of One UI's own
 * @param musicWaves     how the waves of One UI's music card animate
 * @param panelScales    as {@code scales}, for the panel header; null copies {@code scales}
 * @param panelOffsets   as {@code offsets}, for the panel header; null copies {@code offsets}
 * @param panelGaps      as {@code gaps}, for the panel header; null copies {@code gaps}
 * @param combineSignal  combine Wi-Fi and mobile signal: the status bar hides the mobile signal
 *                       bars while Wi-Fi is connected; off shows both
 * @param samsungBattery with the iOS status bar off, show One UI 6's standing battery instead of
 *                       One UI 9's pill in the status bar and the Quick Settings header
 * @param samsungPercent where that battery shows its percentage
 * @param samsungSize    that battery's height in tenths of a dp (65 to 195; 130 is One UI 6's
 *                       13 dp), its width follows in proportion
 * @param samsungOffset  that battery's vertical position in tenths of a dp, positive is up
 *                       (-160 to 160), for the status bar and the Quick Settings header
 * @param samsungPercentSize   that battery's percentage text size in tenths of an sp (80 to 200;
 *                             125 is 12.5 sp)
 * @param samsungPercentOffset the percentage text's own vertical position in tenths of a dp,
 *                             positive is up, on top of {@code samsungOffset} (-160 to 160)
 */
public record BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                          int clockGap, List<Integer> scales, int notificationRoundness,
                          boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                          int mediaRoundness, MusicWaves musicWaves, List<Integer> panelScales,
                          List<Integer> panelOffsets, List<Integer> panelGaps, boolean combineSignal,
                          boolean samsungBattery, SamsungPercent samsungPercent, int samsungSize,
                          int samsungOffset, int samsungPercentSize, int samsungPercentOffset) {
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
    /** One UI 6 battery height in tenths of a dp: 6.5 to 19.5 dp, 13.0 dp by default. */
    public static final int MIN_SAMSUNG_SIZE = 65, MAX_SAMSUNG_SIZE = 195, DEFAULT_SAMSUNG_SIZE = 130;
    /** One UI 6 battery percentage text size in tenths of an sp: 8.0 to 20.0 sp, 12.5 by default. */
    public static final int MIN_SAMSUNG_TEXT = 80, MAX_SAMSUNG_TEXT = 200, DEFAULT_SAMSUNG_TEXT = 125;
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

    /** Where One UI 6's standing battery shows its percentage. */
    public enum SamsungPercent {
        HIDDEN("Hidden"),
        LEFT("Left of the icon"),
        RIGHT("Right of the icon");

        public final String label;

        SamsungPercent(String label) {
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
        /**
         * Icons of the panel header (Quick Settings and notification shade): the iOS icons, then
         * every One UI icon. The home clock is not here; the header has its own clock.
         */
        public static final List<StatusIcon> PANEL_ICONS = List.of(SIGNAL, WIFI, NETWORK, AIRPLANE, BATTERY,
                PERCENT, HOTSPOT, SILENT, VIBRATE, DO_NOT_DISTURB, LOCATION, WORK_PROFILE, BLUETOOTH, VPN,
                ALARM, NFC, HEADSET, ROTATION, DATA_SAVER);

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
        notificationRoundness = clamp(notificationRoundness, 0, 100);
        mediaRoundness = clamp(mediaRoundness, 0, 100);
        if (musicWaves == null) musicWaves = MusicWaves.SMOOTH;
        if (samsungPercent == null) samsungPercent = SamsungPercent.LEFT;
        samsungSize = clamp(samsungSize, MIN_SAMSUNG_SIZE, MAX_SAMSUNG_SIZE);
        samsungOffset = clamp(samsungOffset, -MAX_OFFSET * TENTHS, MAX_OFFSET * TENTHS);
        samsungPercentSize = clamp(samsungPercentSize, MIN_SAMSUNG_TEXT, MAX_SAMSUNG_TEXT);
        samsungPercentOffset = clamp(samsungPercentOffset, -MAX_OFFSET * TENTHS, MAX_OFFSET * TENTHS);
        scales = scales(scales);
        offsets = offsets(offsets);
        gaps = gaps(gaps);
        // Settings saved before the panel had its own values keep what the panel showed.
        panelScales = panelScales == null ? scales : scales(panelScales);
        panelOffsets = panelOffsets == null ? offsets : offsets(panelOffsets);
        panelGaps = panelGaps == null ? gaps : gaps(panelGaps);
    }

    /** Before the percentage had its own size and height: 12.5 sp, level with the battery. */
    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales, int notificationRoundness,
                       boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                       int mediaRoundness, MusicWaves musicWaves, List<Integer> panelScales,
                       List<Integer> panelOffsets, List<Integer> panelGaps, boolean combineSignal,
                       boolean samsungBattery, SamsungPercent samsungPercent, int samsungSize,
                       int samsungOffset) {
        this(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps, combineSignal,
                samsungBattery, samsungPercent, samsungSize, samsungOffset, DEFAULT_SAMSUNG_TEXT, 0);
    }

    /** Before the Samsung battery had a size and height: 13.0 dp, centred. */
    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales, int notificationRoundness,
                       boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                       int mediaRoundness, MusicWaves musicWaves, List<Integer> panelScales,
                       List<Integer> panelOffsets, List<Integer> panelGaps, boolean combineSignal,
                       boolean samsungBattery, SamsungPercent samsungPercent) {
        this(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps, combineSignal,
                samsungBattery, samsungPercent, DEFAULT_SAMSUNG_SIZE, 0, DEFAULT_SAMSUNG_TEXT, 0);
    }

    /** Before the Samsung battery option: it is off, with the percentage on the left. */
    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales, int notificationRoundness,
                       boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                       int mediaRoundness, MusicWaves musicWaves, List<Integer> panelScales,
                       List<Integer> panelOffsets, List<Integer> panelGaps, boolean combineSignal) {
        this(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps, combineSignal,
                false, SamsungPercent.LEFT, DEFAULT_SAMSUNG_SIZE, 0, DEFAULT_SAMSUNG_TEXT, 0);
    }

    /** Before the signal option: Wi-Fi and mobile signal are combined. */
    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales, int notificationRoundness,
                       boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                       int mediaRoundness, MusicWaves musicWaves, List<Integer> panelScales,
                       List<Integer> panelOffsets, List<Integer> panelGaps) {
        this(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps, true);
    }

    /** Before the panel had its own sizes: the panel shares the status bar's. */
    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales, int notificationRoundness,
                       boolean continuousCorners, List<Integer> offsets, List<Integer> gaps,
                       int mediaRoundness, MusicWaves musicWaves) {
        this(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves, null, null, null);
    }

    public BarSettings(boolean enabled, BatteryPercent batteryPercent, boolean networkType,
                       int clockGap, List<Integer> scales) {
        this(enabled, batteryPercent, networkType, clockGap, scales, DEFAULT_ROUNDNESS, true, List.of(), List.of(),
                DEFAULT_ROUNDNESS, MusicWaves.SMOOTH);
    }

    /** One value per icon, missing ones at the default size, all within the size range. */
    private static List<Integer> scales(List<Integer> values) {
        List<Integer> result = new ArrayList<>(StatusIcon.values().length);
        for (StatusIcon icon : StatusIcon.values()) {
            Integer value = at(values, icon);
            result.add(clamp(value == null ? DEFAULT_SCALE * TENTHS : value, MIN_SCALE * TENTHS, MAX_SCALE * TENTHS));
        }
        return List.copyOf(result);
    }

    private static List<Integer> offsets(List<Integer> values) {
        List<Integer> result = new ArrayList<>(StatusIcon.values().length);
        for (StatusIcon icon : StatusIcon.values()) {
            Integer value = at(values, icon);
            result.add(clamp(value == null ? 0 : value, -MAX_OFFSET * TENTHS, MAX_OFFSET * TENTHS));
        }
        return List.copyOf(result);
    }

    private static List<Integer> gaps(List<Integer> values) {
        List<Integer> result = new ArrayList<>(StatusIcon.values().length);
        for (StatusIcon icon : StatusIcon.values()) {
            Integer value = at(values, icon);
            result.add(clamp(value == null ? icon.defaultGap * TENTHS : value,
                    icon.minGap() * TENTHS, MAX_ICON_GAP * TENTHS));
        }
        return List.copyOf(result);
    }

    private static Integer at(List<Integer> values, StatusIcon icon) {
        return values != null && icon.ordinal() < values.size() ? values.get(icon.ordinal()) : null;
    }

    private static List<Integer> replaced(List<Integer> values, StatusIcon icon, int value) {
        List<Integer> next = new ArrayList<>(values);
        next.set(icon.ordinal(), value);
        return next;
    }

    /** Copy with new icon values for one surface; the other surface keeps its own. */
    private BarSettings withIcons(boolean panel, List<Integer> scales, List<Integer> offsets, List<Integer> gaps) {
        return panel
                ? new BarSettings(enabled, batteryPercent, networkType, clockGap, this.scales, notificationRoundness,
                        continuousCorners, this.offsets, this.gaps, mediaRoundness, musicWaves, scales, offsets, gaps,
                        combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset)
                : new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                        continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets,
                        panelGaps, combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    private List<Integer> scales(boolean panel) {
        return panel ? panelScales : scales;
    }

    private List<Integer> offsets(boolean panel) {
        return panel ? panelOffsets : offsets;
    }

    private List<Integer> gaps(boolean panel) {
        return panel ? panelGaps : gaps;
    }

    public BarSettings withNotificationRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, value, continuousCorners,
                offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withMediaRoundness(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, value, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withMusicWaves(MusicWaves value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, value, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withCombineSignal(boolean value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                value, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withSamsungBattery(boolean value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, value, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withSamsungPercent(SamsungPercent value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, value, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    /** Height of One UI 6's battery in tenths of a dp; the width follows. */
    public BarSettings withSamsungSize(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, value, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    /** Vertical position of One UI 6's battery in tenths of a dp, positive is up. */
    public BarSettings withSamsungOffset(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, value, samsungPercentSize, samsungPercentOffset);
    }

    /** The percentage's text size in tenths of an sp. */
    public BarSettings withSamsungPercentSize(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, value,
                samsungPercentOffset);
    }

    /** The percentage's own vertical position in tenths of a dp, positive is up. */
    public BarSettings withSamsungPercentOffset(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize,
                value);
    }

    /** Back to 13.0 dp, 12.5 sp and centred; the switch and the percentage position stay. */
    public BarSettings resetSamsungBattery() {
        return withSamsungSize(DEFAULT_SAMSUNG_SIZE).withSamsungOffset(0)
                .withSamsungPercentSize(DEFAULT_SAMSUNG_TEXT).withSamsungPercentOffset(0);
    }

    /** True when One UI 6's battery can reach outside the space One UI's layout gives it. */
    public boolean samsungOverflows() {
        return samsungOffset != 0 || samsungSize > DEFAULT_SAMSUNG_SIZE || samsungPercentOffset != 0
                || samsungPercentSize > DEFAULT_SAMSUNG_TEXT;
    }

    public BarSettings withContinuousCorners(boolean value) {
        return new BarSettings(enabled, batteryPercent, networkType, clockGap, scales, notificationRoundness, value,
                offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    /** Vertical offset in tenths of a dp, positive is up. */
    public int offsetTenths(StatusIcon icon, boolean panel) {
        return offsets(panel).get(icon.ordinal());
    }

    /** Vertical offset in dp, positive is up. */
    public float offset(StatusIcon icon, boolean panel) {
        return offsetTenths(icon, panel) / (float) TENTHS;
    }

    /** @param value offset in tenths of a dp */
    public BarSettings withOffset(StatusIcon icon, boolean panel, int value) {
        return withIcons(panel, scales(panel), replaced(offsets(panel), icon, value), gaps(panel));
    }

    /** True when an icon of this surface can reach outside the space One UI's layout gives it. */
    public boolean overflows(boolean panel) {
        for (StatusIcon icon : StatusIcon.values()) {
            if (offsetTenths(icon, panel) != 0) return true;
            if (icon.isNative() && (scaleTenths(icon, panel) > DEFAULT_SCALE * TENTHS
                    || gapTenths(icon, panel) < 0)) return true;
        }
        return false;
    }

    /** True when the icon has a size, position or gap other than its default on this surface. */
    public boolean adjusted(StatusIcon icon, boolean panel) {
        return scaleTenths(icon, panel) != DEFAULT_SCALE * TENTHS || offsetTenths(icon, panel) != 0
                || gapTenths(icon, panel) != icon.defaultGap * TENTHS;
    }

    /** Space to the icon's left in tenths of a dp. */
    public int gapTenths(StatusIcon icon, boolean panel) {
        return gaps(panel).get(icon.ordinal());
    }

    /** Space to the icon's left in dp. */
    public float gap(StatusIcon icon, boolean panel) {
        return gapTenths(icon, panel) / (float) TENTHS;
    }

    /** @param value gap in tenths of a dp */
    public BarSettings withGap(StatusIcon icon, boolean panel, int value) {
        return withIcons(panel, scales(panel), offsets(panel), replaced(gaps(panel), icon, value));
    }

    /** Size, position and gap of one icon on one surface back to their defaults. */
    public BarSettings resetIcon(StatusIcon icon, boolean panel) {
        return withScale(icon, panel, DEFAULT_SCALE * TENTHS).withOffset(icon, panel, 0)
                .withGap(icon, panel, icon.defaultGap * TENTHS);
    }

    /** Sizes, positions and gaps of every icon on one surface back to their defaults. */
    public BarSettings resetIcons(boolean panel) {
        return withIcons(panel, List.of(), List.of(), List.of());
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
    public int scaleTenths(StatusIcon icon, boolean panel) {
        return scales(panel).get(icon.ordinal());
    }

    /** Size in percent. */
    public float scale(StatusIcon icon, boolean panel) {
        return scaleTenths(icon, panel) / (float) TENTHS;
    }

    /** Multiplier for drawing, 0.5 to 1.5. */
    public float factor(StatusIcon icon, boolean panel) {
        return scaleTenths(icon, panel) / (100f * TENTHS);
    }

    /** @param value size in tenths of a percent */
    public BarSettings withScale(StatusIcon icon, boolean panel, int value) {
        return withIcons(panel, replaced(scales(panel), icon, value), offsets(panel), gaps(panel));
    }

    public BarSettings withEnabled(boolean value) {
        return new BarSettings(value, batteryPercent, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withBatteryPercent(BatteryPercent value) {
        return new BarSettings(enabled, value, networkType, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withNetworkType(boolean value) {
        return new BarSettings(enabled, batteryPercent, value, clockGap, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public BarSettings withClockGap(int value) {
        return new BarSettings(enabled, batteryPercent, networkType, value, scales, notificationRoundness,
                continuousCorners, offsets, gaps, mediaRoundness, musicWaves, panelScales, panelOffsets, panelGaps,
                combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
    }

    public static BarSettings read(SharedPreferences preferences) {
        return decode(preferences.getString(KEY, ""));
    }

    /**
     * Version 14: switch, percentage, network type, clock gap, notification roundness, continuous
     * corners, the icon count n, then n scales, n vertical offsets and n gaps in StatusIcon order
     * (new icons can be appended later), then the music card roundness and the music wave mode,
     * then the panel's icon count and its scales, offsets and gaps the same way, then whether Wi-Fi
     * and mobile signal are combined, then the Samsung battery switch and its percentage position,
     * then that battery's size and offset, then its percentage's text size and offset. Scales,
     * offsets and gaps are in tenths. Version 13 lacked the last two (12.5 sp, level), version 12
     * the last four (13.0 dp, centred). Version 11 lacked the two Samsung battery fields (off,
     * left). Version 10 lacked the
     * last field (signal always combined). Version 9 ended after the wave mode (the panel shared the status
     * bar's values), version 8 lacked the wave mode, and version 7 had version 8's layout in whole
     * percent and dp.
     */
    public String encode() {
        List<String> fields = new ArrayList<>(List.of("14", flag(enabled), batteryPercent.name(),
                flag(networkType), Integer.toString(clockGap), Integer.toString(notificationRoundness),
                flag(continuousCorners), Integer.toString(scales.size())));
        for (int value : scales) fields.add(Integer.toString(value));
        for (int value : offsets) fields.add(Integer.toString(value));
        for (int value : gaps) fields.add(Integer.toString(value));
        fields.add(Integer.toString(mediaRoundness));
        fields.add(musicWaves.name());
        fields.add(Integer.toString(panelScales.size()));
        for (int value : panelScales) fields.add(Integer.toString(value));
        for (int value : panelOffsets) fields.add(Integer.toString(value));
        for (int value : panelGaps) fields.add(Integer.toString(value));
        fields.add(flag(combineSignal));
        fields.add(flag(samsungBattery));
        fields.add(samsungPercent.name());
        fields.add(Integer.toString(samsungSize));
        fields.add(Integer.toString(samsungOffset));
        fields.add(Integer.toString(samsungPercentSize));
        fields.add(Integer.toString(samsungPercentOffset));
        return String.join("\n", fields);
    }

    /**
     * Reads versions 4 to 14; before version 12 the Samsung battery is off; before version 11 Wi-Fi and mobile signal are combined; older versions get default offsets and gaps, and before version 10
     * the panel takes the status bar's sizes, offsets and gaps. Version 3 keeps
     * everything and maps its 4G / 5G size to {@link StatusIcon#NETWORK}; versions 1 and 2 keep
     * the switch and percentage mode.
     */
    public static BarSettings decode(String value) {
        if (value == null) return DEFAULT;
        String[] fields = value.split("\n");
        try {
            boolean v14 = fields[0].equals("14"), v13 = v14 || fields[0].equals("13"), v12 = v13 || fields[0].equals("12"), v11 = v12 || fields[0].equals("11"), v10 = v11 || fields[0].equals("10"), v9 = v10 || fields[0].equals("9"),
                    v8 = v9 || fields[0].equals("8"), v7 = v8 || fields[0].equals("7");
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
                List<Integer> panelScales = null, panelOffsets = null, panelGaps = null;
                boolean combineSignal = true, samsungBattery = false;
                SamsungPercent samsungPercent = SamsungPercent.LEFT;
                int samsungSize = DEFAULT_SAMSUNG_SIZE, samsungOffset = 0;
                int samsungPercentSize = DEFAULT_SAMSUNG_TEXT, samsungPercentOffset = 0;
                if (v10) {
                    int start = 10 + 3 * count;
                    if (fields.length <= start) return DEFAULT;
                    int panelCount = Integer.parseInt(fields[start]);
                    if (panelCount < 0 || fields.length < start + 1 + 3 * panelCount) return DEFAULT;
                    panelScales = new ArrayList<>();
                    panelOffsets = new ArrayList<>();
                    panelGaps = new ArrayList<>();
                    for (int i = 0; i < panelCount; i++) {
                        panelScales.add(Integer.parseInt(fields[start + 1 + i]));
                        panelOffsets.add(Integer.parseInt(fields[start + 1 + panelCount + i]));
                        panelGaps.add(Integer.parseInt(fields[start + 1 + 2 * panelCount + i]));
                    }
                    if (v11) {
                        int flagAt = start + 1 + 3 * panelCount;
                        if (fields.length <= flagAt) return DEFAULT;
                        combineSignal = fields[flagAt].equals("1");
                        if (v12) {
                            if (fields.length <= flagAt + 2) return DEFAULT;
                            samsungBattery = fields[flagAt + 1].equals("1");
                            samsungPercent = SamsungPercent.valueOf(fields[flagAt + 2]);
                            if (v13) {
                                if (fields.length <= flagAt + 4) return DEFAULT;
                                samsungSize = Integer.parseInt(fields[flagAt + 3]);
                                samsungOffset = Integer.parseInt(fields[flagAt + 4]);
                                if (v14) {
                                    if (fields.length <= flagAt + 6) return DEFAULT;
                                    samsungPercentSize = Integer.parseInt(fields[flagAt + 5]);
                                    samsungPercentOffset = Integer.parseInt(fields[flagAt + 6]);
                                }
                            }
                        }
                    }
                }
                return new BarSettings(fields[1].equals("1"), BatteryPercent.valueOf(fields[2]),
                        fields[3].equals("1"), Integer.parseInt(fields[4]), scales,
                        Integer.parseInt(fields[5]), fields[6].equals("1"), offsets, gaps,
                        v7 ? Integer.parseInt(fields[8 + 3 * count]) : DEFAULT_ROUNDNESS,
                        v9 ? MusicWaves.valueOf(fields[9 + 3 * count]) : MusicWaves.SMOOTH,
                        panelScales, panelOffsets, panelGaps, combineSignal, samsungBattery, samsungPercent, samsungSize, samsungOffset, samsungPercentSize, samsungPercentOffset);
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
                        .withScale(StatusIcon.NETWORK, false, Integer.parseInt(fields[4]) * TENTHS)
                        .withScale(StatusIcon.NETWORK, true, Integer.parseInt(fields[4]) * TENTHS);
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
