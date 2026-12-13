package dev.cybr47.iossb.core;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One UI's battery pill as a single seamless shape.
 *
 * <p>One UI draws a rectangle with half-circle ends: the edge is straight, then suddenly bends at
 * 1/r, and the eye sees a join there. Here the curve leaves the straight edge gradually. Its
 * curvature grows evenly from zero and then stays constant round the tip, so there is no join,
 * and it starts as far from the end as iOS's continuous corners do, see
 * {@link ContinuousCorners#EXTENT}.
 *
 * <p>One UI also stacks three layers, which thickens and tints the smoothed edge. Here every
 * pixel is painted once, in the colour the layers add up to.
 *
 * <p>Main thread only.
 */
public final class BatteryPill {
    /** Béziers from the straight edge to the tip. */
    static final int PIECES = 6;
    /** How many of them cover the part where the curvature rises. */
    private static final int RISING = 4;
    private static final int STEPS = 40;
    /** The home bar, lock screen and Quick Settings use only a few sizes, with or without the bolt. */
    private static final int KEPT = 6;

    private static final Map<Long, SmoothShape> SHAPES = new LinkedHashMap<>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, SmoothShape> eldest) {
            return size() > KEPT;
        }
    };
    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);

    private BatteryPill() {}

    /**
     * Draws the pill at the canvas origin.
     *
     * @param filled width of the charged part in px
     * @param rtl the charged part starts on the right
     */
    public static void draw(Canvas canvas, int width, int height, int filled, boolean rtl, int fill, int rest) {
        if (width <= 0 || height <= 0) return;
        SmoothShape shape = SHAPES.computeIfAbsent((long) width << 32 | height, key -> new SmoothShape(path(width, height)));
        int charge = Math.max(0, Math.min(width, filled)), split = rtl ? width - charge : charge;
        part(canvas, shape, 0, split, height, rtl ? rest : fill);
        part(canvas, shape, split, width, height, rtl ? fill : rest);
    }

    private static void part(Canvas canvas, SmoothShape shape, int left, int right, int height, int color) {
        if (left >= right || color >>> 24 == 0) return;
        int saved = canvas.save();
        canvas.clipRect(left, 0, right, height);
        PAINT.setColor(color);
        shape.draw(canvas, PAINT);
        canvas.restoreToCount(saved);
    }

    /** {@code top} painted over {@code bottom}, as one colour. */
    public static int over(int top, int bottom) {
        float a = (top >>> 24) / 255f, b = (bottom >>> 24) / 255f * (1 - a), sum = a + b;
        if (sum <= 0) return 0;
        int color = Math.round(sum * 255) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            color |= Math.round(((top >> shift & 255) * a + (bottom >> shift & 255) * b) / sum) << shift;
        }
        return color;
    }

    /** {@code color} where {@code below} was painted before, the way SRC_IN replaces it. */
    public static int in(int color, int below) {
        return Math.round((color >>> 24) * (below >>> 24) / 255f) << 24 | color & 0xffffff;
    }

    private static Path path(float width, float height) {
        // Upright pills do not occur; they would get plain round ends.
        float radius = Math.min(width, height) / 2f;
        float[] end = end(width / 2f / radius);
        Path path = new Path();
        path.moveTo(end[0] * radius, 0);
        path.lineTo(width - end[0] * radius, 0);
        half(path, end, radius, width, -1, 0, 1, false);
        half(path, end, radius, width, -1, height, -1, true);
        path.lineTo(end[0] * radius, height);
        half(path, end, radius, 0, 1, height, -1, false);
        half(path, end, radius, 0, 1, 0, 1, true);
        path.close();
        return path;
    }

    /** Half an end: from the straight edge to the tip, or back when {@code reverse}. */
    private static void half(Path path, float[] end, float radius, float x, int inX, float y, int inY,
                             boolean reverse) {
        int last = end.length / 2 - 1;
        if (reverse) path.lineTo(x + inX * end[2 * last] * radius, y + inY * end[2 * last + 1] * radius);
        for (int i = 1; i <= last; i += 3) {
            int a = reverse ? last - i : i, b = reverse ? a - 1 : a + 1, c = reverse ? a - 2 : a + 2;
            path.cubicTo(x + inX * end[2 * a] * radius, y + inY * end[2 * a + 1] * radius,
                    x + inX * end[2 * b] * radius, y + inY * end[2 * b + 1] * radius,
                    x + inX * end[2 * c] * radius, y + inY * end[2 * c + 1] * radius);
        }
    }

    /**
     * A quarter of the outline for a pill of half height 1, as Bézier points: distance from the
     * tip along the pill and depth from its edge. {@code room} is half the pill's length; with
     * less than the full extent the curve shortens, down to a quarter circle.
     */
    static float[] end(float room) {
        double extent = Math.max(1, Math.min(ContinuousCorners.EXTENT, room)), low = 0, high = 1;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            double[] size = walk(middle, null);
            if (size[0] / size[1] < extent) low = middle;
            else high = middle;
        }
        float[] points = new float[2 * (3 * PIECES + 1)];
        walk(low, points);
        return points;
    }

    /**
     * Follows the curve from the edge to the tip, a quarter turn over a length of 1. Its curvature
     * rises evenly over the first {@code ramp} of the way and is constant after that. Returns the
     * length and depth covered and, when {@code points} is given, the scaled Bézier points.
     */
    private static double[] walk(double ramp, float[] points) {
        double peak = Math.PI / 2 / (1 - ramp / 2), x = 0, y = 0;
        double[] knots = new double[2 * (PIECES + 1)], angles = new double[PIECES + 1], handles = new double[PIECES];
        for (int piece = 0; piece < PIECES; piece++) {
            // A piece never spans the point where the curvature stops rising.
            double from = knot(piece, ramp), length = knot(piece + 1, ramp) - from, step = length / STEPS;
            for (int i = 0; i < STEPS; i++) {
                double a = turn(from + i * step, ramp, peak), b = turn(from + (i + .5) * step, ramp, peak);
                double c = turn(from + (i + 1) * step, ramp, peak);
                x += step / 6 * (Math.cos(a) + 4 * Math.cos(b) + Math.cos(c));
                y += step / 6 * (Math.sin(a) + 4 * Math.sin(b) + Math.sin(c));
            }
            knots[2 * piece + 2] = x;
            knots[2 * piece + 3] = y;
            angles[piece + 1] = turn(from + length, ramp, peak);
            double bend = angles[piece + 1] - angles[piece];
            handles[piece] = bend < 1e-9 ? length / 3 : 4 / 3. * Math.tan(bend / 4) / bend * length;
        }
        if (points != null) {
            for (int i = 0; i <= PIECES; i++) {
                for (int side = -1; side <= 1; side++) {
                    int point = 2 * (3 * i + side);
                    if (point < 0 || point >= points.length) continue;
                    double handle = side == 0 ? 0 : side * handles[side < 0 ? i - 1 : i];
                    points[point] = (float) ((x - knots[2 * i] - handle * Math.cos(angles[i])) / y);
                    points[point + 1] = (float) ((knots[2 * i + 1] + handle * Math.sin(angles[i])) / y);
                }
            }
        }
        return new double[] {x, y};
    }

    private static double knot(int index, double ramp) {
        return index <= RISING ? ramp * index / RISING : ramp + (1 - ramp) * (index - RISING) / (PIECES - RISING);
    }

    private static double turn(double at, double ramp, double peak) {
        return at < ramp ? peak * at * at / (2 * ramp) : peak * (at - ramp / 2);
    }
}
