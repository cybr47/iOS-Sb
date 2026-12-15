package dev.cybr47.iossb.core;

/**
 * One UI 6's standing battery ({@code LegacySamsungBatteryMeterDrawable} in One UI 6 SystemUI),
 * as numbers: its paths in an 8 x 14 viewport, its size, and the rules for level and colour.
 *
 * <p>The three paths are Samsung's {@code stat_sys_battery_over_95}, {@code
 * stat_sys_battery_under_15} and {@code stat_sys_battery_charging} vector drawables, copied
 * verbatim from One UI 6 SystemUI (see NOTICE.md).
 */
public final class SamsungSpec {
    private SamsungSpec() {}

    static final float VIEW_W = 8f, VIEW_H = 14f;
    /** The drawable's size in dp ({@code status_bar_battery_icon_width} / {@code _height}). */
    public static final float WIDTH_DP = 7.8f, HEIGHT_DP = 13f;
    /** Whole pixels for a battery {@code heightPx} tall, keeping One UI 6's 7.8 : 13 proportion. */
    public static int widthFor(int heightPx) {
        return Math.max(1, Math.round(heightPx * WIDTH_DP / HEIGHT_DP));
    }

    /** Space between the percentage and the icon, in dp ({@code battery_level_margin_end}). */
    public static final float PERCENT_GAP_DP = 2f;

    /** The cap with its shoulders, filled from 96%. */
    static final String CAP = "M5.828,2.567L5.828,1.591C5.828,1.26 5.56,0.991 5.228,0.991L2.7667,0.991"
            + "C2.4347,0.991 2.1667,1.26 2.1667,1.591L2.1667,2.567L1.3,2.567C0.5827,2.567 0,3.149 0,3.867"
            + "L8,3.867C8,3.149 7.4173,2.567 6.7,2.567L5.828,2.567Z";
    /** The rounded base, filled above the critical level. */
    static final String BASE = "M0,11L0,11.709C0,12.427 0.582,13.009 1.3,13.009L6.7,13.009"
            + "C7.418,13.009 8,12.427 8,11.709L8,11L0,11Z";
    static final String BOLT = "M6.146,7.266L3.074,10.886C2.818,11.114 2.569,10.892 2.64,10.704L3.829,8.095"
            + "C3.851,8.035 3.807,7.972 3.744,7.972L2.263,7.972C1.995,7.972 1.818,7.692 1.934,7.45L3.17,4.855"
            + "C3.23,4.728 3.359,4.647 3.499,4.647L4.688,4.647C4.963,4.647 5.139,4.939 5.011,5.182L4.302,6.523"
            + "C4.269,6.583 4.313,6.657 4.382,6.657L5.875,6.657C6.191,6.657 6.357,7.031 6.146,7.266Z";
    /** The body between the cap and the base. */
    static final float BODY_TOP = 3.867f, BODY_BOTTOM = 11f;

    /** At or below this the base is unfilled, and "!" shows when not charging. */
    public static final int CRITICAL = 4;
    /** At or below this the body is empty and red when not charging ({@code batterymeter_color_levels}). */
    public static final int LOW = 15;
    /** From here the cap is filled and the body full. */
    public static final int FULL = 96;
    /** Alpha of unfilled parts: 89 of 255, about 35%. */
    public static final int DIM_ALPHA = 89;
    /** The bolt's light and dark colours on a light status bar tint. */
    public static final int BOLT_LIGHT = 0xFFFFFFFF, BOLT_DARK = 0xFF141414;
    /** The icon's alpha on a dark (light-icon) bar and on a light (dark-icon) bar. */
    public static final float ALPHA_LIGHT_ICONS = .93f, ALPHA_DARK_ICONS = .70f;
    /** Size of "!" relative to the icon height ({@code battery_meter_text_size_ratio}). */
    public static final float TEXT_RATIO = .666f;

    /** Share of the body that is filled. */
    public static float fillFraction(int level) {
        if (level >= FULL) return 1f;
        if (level <= LOW) return 0f;
        return (level - LOW) / 80f;
    }

    public static boolean capFilled(int level) {
        return level >= FULL;
    }

    public static boolean baseFilled(int level) {
        return level > CRITICAL;
    }

    /** Red is used for the level colour: low and not charging. */
    public static boolean lowColour(int level, boolean charging) {
        return !charging && level <= LOW;
    }

    public static boolean warning(int level, boolean charging) {
        return !charging && level <= CRITICAL;
    }

    /**
     * How dark the icons are, 0 for white icons and 1 for black, from the tint's luminance; One UI
     * passes this as {@code darkIntensity}.
     */
    public static float darkness(int tint) {
        int r = (tint >> 16) & 0xff, g = (tint >> 8) & 0xff, b = tint & 0xff;
        float luminance = (.2126f * r + .7152f * g + .0722f * b) / 255f;
        return Math.max(0f, Math.min(1f, 1f - luminance));
    }

    /** {@code ArgbEvaluator} between two opaque colours. */
    public static int blend(float fraction, int from, int to) {
        int a = Math.round(((from >>> 24) & 0xff) + (((to >>> 24) & 0xff) - ((from >>> 24) & 0xff)) * fraction);
        int r = Math.round(((from >> 16) & 0xff) + (((to >> 16) & 0xff) - ((from >> 16) & 0xff)) * fraction);
        int g = Math.round(((from >> 8) & 0xff) + (((to >> 8) & 0xff) - ((from >> 8) & 0xff)) * fraction);
        int b = Math.round((from & 0xff) + ((to & 0xff) - (from & 0xff)) * fraction);
        return a << 24 | r << 16 | g << 8 | b;
    }
}
