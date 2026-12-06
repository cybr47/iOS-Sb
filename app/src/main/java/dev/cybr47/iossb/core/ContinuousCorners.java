package dev.cybr47.iossb.core;

import android.graphics.Path;
import android.graphics.RectF;

/**
 * Rounded rectangles with continuous ("squircle") corners, the way iOS draws them.
 *
 * <p>A plain rounded corner is a quarter circle joined to straight edges. The curvature jumps
 * from zero to 1/r at the join, which the eye picks up as a visible seam. iOS instead eases
 * into the corner: each corner starts earlier along the edge, ramps its curvature up through a
 * cubic Bézier, passes through a shorter circular arc of the same radius, then ramps back down.
 *
 * <p>This follows the corner-smoothing construction published by Figma ("Desperately seeking
 * squircles") at 60% smoothing, the value Figma documents as matching iOS. With the same
 * radius the result always lies inside the plain rounded rectangle, so a circular shape (such
 * as a GradientDrawable) clipped by this path shows only the continuous edge.
 *
 * <p>When a side is too short for the full smoothing, smoothing is reduced first and then the
 * radius, so small cards degrade gracefully to a capsule instead of overlapping corners.
 */
public final class ContinuousCorners {
    /** Figma's iOS-equivalent corner smoothing. */
    public static final float IOS_SMOOTHING = 0.6f;

    private static final float[][] CORNERS = {
            // corner x, corner y selectors (0 = left/top, 1 = right/bottom), then u (along the
            // edge into the corner) and v (along the edge leaving it), clockwise.
            {1, 0, 1, 0, 0, 1},   // top right
            {1, 1, 0, 1, -1, 0},  // bottom right
            {0, 1, -1, 0, 0, -1}, // bottom left
            {0, 0, 0, -1, 1, 0},  // top left
    };

    private ContinuousCorners() {}

    /** Replaces {@code path} with a continuous-corner rectangle. Main thread only; allocation-free. */
    public static void set(Path path, float left, float top, float right, float bottom,
                           float topRadius, float bottomRadius, float smoothing) {
        path.reset();
        float width = right - left, height = bottom - top;
        if (width <= 0 || height <= 0) return;
        float budget = Math.min(width, height) / 2f;
        Corner[] corners = SCRATCH;
        corners[0].init(topRadius, smoothing, budget);
        corners[1].init(bottomRadius, smoothing, budget);
        corners[2].init(bottomRadius, smoothing, budget);
        corners[3].init(topRadius, smoothing, budget);
        // Start where the top-left corner ends, on the top edge.
        path.moveTo(left + corners[3].length, top);
        for (int i = 0; i < 4; i++) {
            float[] spec = CORNERS[i];
            float cx = spec[0] == 0 ? left : right, cy = spec[1] == 0 ? top : bottom;
            corners[i].emit(path, cx, cy, spec[2], spec[3], spec[4], spec[5]);
        }
        path.close();
    }

    /** One corner's Figma parameters. Lengths are measured from the corner along each edge. */
    private static final class Corner {
        float radius, length, a, b, c, d, arcLength, arcDegrees;
        /** Scratch points p0, p1, p2 of {@link #emit}. */
        private final float[] p0 = new float[2], p1 = new float[2], p2 = new float[2];

        void init(float radius, float smoothing, float budget) {
            radius = Math.max(0f, Math.min(radius, budget));
            this.radius = radius;
            if (radius <= 0f) {
                length = a = b = c = d = arcLength = arcDegrees = 0f;
                return;
            }
            float s = Math.max(0f, Math.min(smoothing, budget / radius - 1f));
            float p = Math.min((1f + s) * radius, budget);
            double arcMeasure = 90.0 * (1.0 - s);
            double arc = Math.sin(Math.toRadians(arcMeasure / 2)) * radius * Math.sqrt(2);
            double alpha = (90.0 - arcMeasure) / 2;
            double p3ToP4 = radius * Math.tan(Math.toRadians(alpha / 2));
            double beta = 45.0 * s;
            double cc = p3ToP4 * Math.cos(Math.toRadians(beta));
            double dd = cc * Math.tan(Math.toRadians(beta));
            double bb = (p - arc - cc - dd) / 3;
            length = p;
            a = (float) (2 * bb);
            b = (float) bb;
            c = (float) cc;
            d = (float) dd;
            arcLength = (float) arc;
            arcDegrees = (float) arcMeasure;
        }

        /** Draws from the end of the previous edge through this corner. */
        void emit(Path path, float cx, float cy, float ux, float uy, float vx, float vy) {
            if (radius <= 0f) {
                path.lineTo(cx, cy);
                return;
            }
            // Local frame: x runs along u (into the corner), y along v (out of it).
            float sx = cx - ux * length, sy = cy - uy * length;
            path.lineTo(sx, sy);
            point(p0, sx, sy, ux, uy, vx, vy, a + b + c, d);
            path.cubicTo(x(sx, ux, vx, a, 0), y(sy, uy, vy, a, 0),
                    x(sx, ux, vx, a + b, 0), y(sy, uy, vy, a + b, 0), p0[0], p0[1]);
            point(p1, p0[0], p0[1], ux, uy, vx, vy, arcLength, arcLength);
            if (arcDegrees > 0.01f) {
                // Circle centre sits radius back along u and radius forward along v.
                float ox = cx - ux * radius + vx * radius, oy = cy - uy * radius + vy * radius;
                float start = (float) Math.toDegrees(Math.atan2(p0[1] - oy, p0[0] - ox));
                OVAL.set(ox - radius, oy - radius, ox + radius, oy + radius);
                path.arcTo(OVAL, start, arcDegrees, false);
            } else {
                path.lineTo(p1[0], p1[1]);
            }
            point(p2, p1[0], p1[1], ux, uy, vx, vy, d, a + b + c);
            path.cubicTo(x(p1[0], ux, vx, d, c), y(p1[1], uy, vy, d, c),
                    x(p1[0], ux, vx, d, b + c), y(p1[1], uy, vy, d, b + c), p2[0], p2[1]);
        }

        private static float x(float origin, float ux, float vx, float along, float across) {
            return origin + ux * along + vx * across;
        }

        private static float y(float origin, float uy, float vy, float along, float across) {
            return origin + uy * along + vy * across;
        }

        private static void point(float[] out, float ox, float oy, float ux, float uy, float vx, float vy,
                                  float along, float across) {
            out[0] = x(ox, ux, vx, along, across);
            out[1] = y(oy, uy, vy, along, across);
        }
    }

    // Main thread only (SystemUI drawing and the settings preview).
    private static final RectF OVAL = new RectF();
    private static final Corner[] SCRATCH = {new Corner(), new Corner(), new Corner(), new Corner()};
}
