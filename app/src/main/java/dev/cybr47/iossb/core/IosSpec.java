package dev.cybr47.iossb.core;

/**
 * Measurements of the iOS 16.0 status bar (iPhone 14, build 20A362), in points. The shapes in
 * {@link IosGlyphs}, {@link NetworkLabel} and {@link StatusSymbol} are drawn from these numbers;
 * no Apple artwork, outlines or fonts are included.
 *
 * <p>One scale converts points to dp for every icon ({@link #DP_PER_POINT}), so the icons keep
 * the proportions they have to each other on iOS while fitting One UI's shorter bar.
 */
public final class IosSpec {
    private IosSpec() {}

    /** Signal bars are 11.6 dp tall at 100%, the height the module has always used. */
    public static final float DP_PER_POINT = 11.6f / 12.3333f;

    // Mobile signal: four bars, bottom aligned, circular corners.
    static final float SIGNAL_W = 19.3333f, SIGNAL_H = 12.3333f;
    static final float BAR_W = 3.3333f, BAR_STEP = 5.3333f, BAR_RADIUS = 1.1667f;
    private static final float[] BAR_HEIGHTS = {4.6667f, 7f, 9.6667f, 12.3333f};

    static float barHeight(int bar) {
        return BAR_HEIGHTS[bar];
    }

    // Wi-Fi: three sectors around one centre, filled and stroked with round joins.
    static final float WIFI_W = 17f, WIFI_H = 12.3333f, WIFI_CX = 8.5f, WIFI_CY = 12f;
    static final float WIFI_STROKE = .6667f, WIFI_START = 226.434f, WIFI_SWEEP = 87.132f;
    /** Inner and outer radius of each sector, centre first. */
    static final float[][] WIFI_RADII = {{0f, 3.1667f}, {5.5833f, 7.4167f}, {9.8333f, 11.6667f}};

    /** Bars and sectors that are not lit. */
    static final float INACTIVE = .2f;

    // Battery: outlined body, inner fill with clearance, terminal on the right.
    static final float BATTERY_W = 27.3333f, BATTERY_H = 13f;
    static final float BODY_LEFT = .5f, BODY_TOP = .5f, BODY_W = 24f, BODY_H = 12f;
    static final float BODY_RADIUS = 3.1667f, BODY_STROKE = 1f, BODY_OPACITY = .4f;
    static final float FILL_LEFT = 2f, FILL_TOP = 2f, FILL_W = 21f, FILL_H = 9f, FILL_RADIUS = 1.8333f;
    static final float TERMINAL_LEFT = 26f, TERMINAL_W = 1.3333f, TERMINAL_TOP = 4.445f, TERMINAL_H = 4.11f;
    static final float TERMINAL_OPACITY = .5f;
    static final float BOLT_CX = 12.5f, BOLT_CY = 6.5f;

    static final int GREEN = 0xFF34C759, YELLOW = 0xFFFFCC00, RED = 0xFFFF3B30;

    /** Width of the battery fill: in proportion to the level, never less than one point. */
    static float fillWidth(int level) {
        return Math.max(1f, FILL_W * level / 100f);
    }

    /** Corner radius of the fill: below 18% it shrinks with the level. */
    static float fillRadius(int level) {
        return Math.min(FILL_RADIUS, FILL_W * level / 200f);
    }

    /** Height of the fill: narrow fills are also shorter, following the body's corners. */
    static float fillHeight(int level) {
        return FILL_H - FILL_RADIUS + fillRadius(level);
    }
}
