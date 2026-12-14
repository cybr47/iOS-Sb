package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The curve itself: {@code profile} gives the numbers the path is built from. */
public class ContinuousCornersTest {
    private static final int STEPS = 400;

    /** Two Béziers: from the edge to the first join, and on to the mirrored join. */
    private static double[][][] curves(float radius, float roomIn, float roomOut) {
        float[] a = new float[8], b = new float[8];
        ContinuousCorners.profile(a, radius, roomIn);
        ContinuousCorners.profile(b, radius, roomOut);
        return new double[][][] {
                {{a[0], 0}, {a[1], 0}, {a[2], a[7]}, {a[3], a[4]}},
                {{a[3], a[4]}, {a[5], a[6]}, {b[6], b[5]}, {b[4], b[3]}},
                {{b[4], b[3]}, {b[7], b[2]}, {0, b[1]}, {0, b[0]}},
        };
    }

    private static double[] derivative(double[][] p, double t, int order) {
        double[] out = new double[2];
        for (int i = 0; i < 2; i++) {
            double a = p[1][i] - p[0][i], b = p[2][i] - p[1][i], c = p[3][i] - p[2][i], u = 1 - t;
            out[i] = order == 1 ? 3 * (u * u * a + 2 * u * t * b + t * t * c) : 6 * (u * (b - a) + t * (c - b));
        }
        return out;
    }

    private static double curvature(double[][] p, double t) {
        double[] v = derivative(p, t, 1), w = derivative(p, t, 2);
        return Math.abs(v[0] * w[1] - v[1] * w[0]) / Math.pow(Math.hypot(v[0], v[1]), 3);
    }

    private static double angle(double[][] p, double t) {
        double[] v = derivative(p, t, 1);
        return Math.toDegrees(Math.atan2(v[1], -v[0]));
    }

    /** Full corner: no kink, no jump in curvature, none at the edge, never much above 1/r. */
    @Test
    public void curvatureIsContinuousAtEveryRadius() {
        for (float radius : new float[] {1.83f, 3.1667f, 12, 26, 78, 108, 400}) {
            double[][][] curves = curves(radius, radius * 4, radius * 4);
            assertEquals(0, curvature(curves[0], 0) * radius, 1e-3);
            assertEquals(0, angle(curves[0], 0), 1e-3);
            double last = 0;
            for (int i = 0; i <= STEPS; i++) {
                double k = curvature(curves[0], i / (double) STEPS) * radius;
                assertTrue("eases in steadily", k >= last - 1e-3);
                last = k;
            }
            assertEquals(angle(curves[0], 1), angle(curves[1], 0), .02);
            assertEquals(last, curvature(curves[1], 0) * radius, .01);
            for (int i = 0; i <= STEPS; i++) {
                double k = curvature(curves[1], i / (double) STEPS) * radius;
                assertTrue("even through the middle: " + k, k > 1.07 && k < 1.09);
            }
            assertEquals(angle(curves[1], 1), angle(curves[2], 0), .02);
        }
    }

    /** Apple's path for the same corner, at the points where its curves start and meet. */
    @Test
    public void followsTheIosCurve() {
        float[] half = new float[8];
        ContinuousCorners.profile(half, 100, 1000);
        assertEquals(152.8665, half[0], 1e-3);
        // Apple's join lies within 0.2% of the radius of this curve.
        assertTrue(distance(curves(100, 1000, 1000), 63.1494, 7.4911) < .2);
        assertTrue(distance(curves(100, 1000, 1000), 100.3859, .9364) < .2);
    }

    private static double distance(double[][][] curves, double x, double y) {
        double best = Double.MAX_VALUE;
        for (double[][] p : curves) {
            for (int i = 0; i <= 4000; i++) {
                double t = i / 4000., u = 1 - t;
                double px = 0, py = 0;
                double[] w = {u * u * u, 3 * u * u * t, 3 * u * t * t, t * t * t};
                for (int j = 0; j < 4; j++) {
                    px += w[j] * p[j][0];
                    py += w[j] * p[j][1];
                }
                best = Math.min(best, Math.hypot(px - x, py - y));
            }
        }
        return best;
    }

    /** Low cards: corners never overlap, never kink, and end as a half circle. */
    @Test
    public void shortSidesStaySmoothAndFit() {
        float radius = 78;
        for (float room = radius; room < radius * 1.8f; room += radius * .05f) {
            double[][][] curves = curves(radius, 1000, room);
            assertTrue(curves[2][3][1] <= room + 1e-3);
            assertEquals(angle(curves[0], 1), angle(curves[1], 0), .02);
            assertEquals(angle(curves[1], 1), angle(curves[2], 0), .02);
            for (double[][] curve : curves) {
                for (int i = 0; i <= STEPS; i++) {
                    assertTrue(curvature(curve, i / (double) STEPS) * radius < 1.2);
                }
            }
        }
        float[] circle = new float[8];
        ContinuousCorners.profile(circle, radius, radius);
        assertEquals(radius, circle[0], 1e-3);
        for (double[][] p : curves(radius, radius, radius)) {
            for (int i = 0; i <= STEPS; i++) {
                double t = i / (double) STEPS, u = 1 - t, x = 0, y = 0;
                double[] w = {u * u * u, 3 * u * u * t, 3 * u * t * t, t * t * t};
                for (int j = 0; j < 4; j++) {
                    x += w[j] * p[j][0];
                    y += w[j] * p[j][1];
                }
                assertEquals(radius, Math.hypot(x - radius, y - radius), .02);
            }
        }
    }
}
