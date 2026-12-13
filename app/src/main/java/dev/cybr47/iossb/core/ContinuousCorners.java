package dev.cybr47.iossb.core;

import android.graphics.Path;

/**
 * Rounded rectangles with continuous corners, the way iOS draws them.
 *
 * <p>A plain rounded corner is a quarter circle joined to straight edges. The curvature jumps
 * from zero to 1/r at the join, which the eye picks up as a seam. iOS 16's corner
 * ({@code kCACornerCurveContinuous}, and UIKit's rounded rectangle path) starts 1.528665 radii
 * before the corner, the factor Core Animation reports for the curve, and bends in three cubic
 * Béziers: one that eases out of the edge, one round the middle, and the first one mirrored.
 *
 * <p>The numbers below are fitted to that curve and stay within 0.2% of the radius of it. They
 * also remove the one flaw of UIKit's path, a 2.5 degree kink with a jump in curvature where
 * its Béziers meet: here the curvature climbs from zero on the edge to 1.08/r in the middle
 * and back without a step, so no join is visible at any size.
 *
 * <p>Where a side is too short for the full curve, that side's ease-in shrinks, down to a plain
 * circular end when the radius is half the side. The other side keeps its own, so a card that
 * is wide and low still leaves its long edges smoothly. The radius is never larger than half
 * the shorter side.
 */
public final class ContinuousCorners {
    /** Where the curve starts, in radii from the corner (CALayer's expansion factor). */
    public static final float EXTENT = 1.528665f;

    /** Direction of the curve where its Béziers meet, measured from the edge. */
    private static final double JOIN = Math.toRadians(19.11975);

    /**
     * Half a corner of radius 1, as eight numbers: distance from the corner, along the edge, of
     * the start and its two control points; distance and depth of the first join; distance and
     * depth of the control point after it; depth of the second control point.
     */
    private static final float[] SMOOTH = {EXTENT, 1.094002f, .851437f, .642066f, .072582f, .374857f, .165214f, 0f};
    /** The same Béziers laid over a quarter circle. */
    private static final float[] CIRCLE = circle();

    /** Corner and direction selectors: corner x and y (0 = left or top), then the direction along
     * the edge into the corner (u) and out of it (v), clockwise from the top right. */
    private static final int[][] CORNERS = {
            {1, 0, 1, 0, 0, 1},
            {1, 1, 0, 1, -1, 0},
            {0, 1, -1, 0, 0, -1},
            {0, 0, 0, -1, 1, 0},
    };

    // Main thread only (SystemUI drawing), so setting a path allocates nothing.
    private static final float[] IN = new float[SMOOTH.length], OUT = new float[SMOOTH.length];

    private ContinuousCorners() {}

    private static float[] circle() {
        double near = 4 / 3. * Math.tan(JOIN / 4), middle = 4 / 3. * Math.tan((Math.PI / 2 - 2 * JOIN) / 4);
        double sin = Math.sin(JOIN), cos = Math.cos(JOIN);
        return new float[] {1f, (float) (1 - near), (float) (1 - sin + near * cos), (float) (1 - sin),
                (float) (1 - cos), (float) (1 - sin - middle * cos), (float) (1 - cos + middle * sin),
                (float) (1 - cos - near * sin)};
    }

    /** Replaces {@code path} with a continuous-corner rectangle. Main thread only; allocation-free. */
    public static void set(Path path, float left, float top, float right, float bottom,
                           float topRadius, float bottomRadius) {
        path.reset();
        float width = right - left, height = bottom - top;
        if (!(width > 0) || !(height > 0)) return;
        float limit = Math.min(width, height) / 2f;
        for (int i = 0; i < CORNERS.length; i++) {
            int[] corner = CORNERS[i];
            float radius = Math.max(0f, Math.min(corner[1] == 0 ? topRadius : bottomRadius, limit));
            float x = corner[0] == 0 ? left : right, y = corner[1] == 0 ? top : bottom;
            int ux = corner[2], uy = corner[3], vx = corner[4], vy = corner[5];
            profile(IN, radius, (ux != 0 ? width : height) / 2f);
            profile(OUT, radius, (vx != 0 ? width : height) / 2f);
            // Into the corner a point is s before it along u and t inwards along v; out of it, s
            // after it along v and t inwards against u.
            if (i == 0) path.moveTo(x - ux * IN[0], y - uy * IN[0]);
            else path.lineTo(x - ux * IN[0], y - uy * IN[0]);
            if (radius <= 0f) continue;
            path.cubicTo(x - ux * IN[1], y - uy * IN[1], x - ux * IN[2] + vx * IN[7],
                    y - uy * IN[2] + vy * IN[7],
                    x - ux * IN[3] + vx * IN[4], y - uy * IN[3] + vy * IN[4]);
            path.cubicTo(x - ux * IN[5] + vx * IN[6], y - uy * IN[5] + vy * IN[6],
                    x + vx * OUT[5] - ux * OUT[6], y + vy * OUT[5] - uy * OUT[6],
                    x + vx * OUT[3] - ux * OUT[4], y + vy * OUT[3] - uy * OUT[4]);
            path.cubicTo(x + vx * OUT[2] - ux * OUT[7], y + vy * OUT[2] - uy * OUT[7], x + vx * OUT[1], y + vy * OUT[1],
                    x + vx * OUT[0], y + vy * OUT[0]);
        }
        path.close();
    }

    /** Half a corner in px, with as much of the ease-in as {@code room} along the edge allows. */
    static void profile(float[] out, float radius, float room) {
        float smooth = radius <= 0f ? 0f : Math.max(0f, Math.min(1f, (room / radius - 1f) / (EXTENT - 1f)));
        for (int i = 0; i < out.length; i++) out[i] = radius * (CIRCLE[i] + (SMOOTH[i] - CIRCLE[i]) * smooth);
    }
}
