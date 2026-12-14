package dev.cybr47.iossb.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The curve of the battery's ends, and the colours its single layer uses. */
public class BatteryPillTest {
    private static double[] at(float[] p, int piece, double t) {
        double u = 1 - t;
        double[] out = new double[6];
        for (int i = 0; i < 2; i++) {
            double a = p[6 * piece + i], b = p[6 * piece + 2 + i], c = p[6 * piece + 4 + i], d = p[6 * piece + 6 + i];
            out[i] = u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d;
            out[2 + i] = 3 * (u * u * (b - a) + 2 * u * t * (c - b) + t * t * (d - c));
            out[4 + i] = 6 * (u * (c - 2 * b + a) + t * (d - 2 * c + b));
        }
        return out;
    }

    private static double curvature(double[] v) {
        return Math.abs(v[2] * v[5] - v[3] * v[4]) / Math.pow(Math.hypot(v[2], v[3]), 3);
    }

    /** One UI's sizes: 24, 30 and 36 dp wide, 14 dp high. */
    @Test
    public void endsHaveNoJoin() {
        for (float width : new float[] {24, 30, 36}) {
            float[] end = BatteryPill.end(width / 14);
            assertEquals("starts as early as an iOS corner", ContinuousCorners.EXTENT, end[0], 1e-3);
            assertEquals(0, end[1], 1e-6);
            assertEquals("ends at the tip", 0, end[end.length - 2], 1e-6);
            assertEquals(1, end[end.length - 1], 1e-6);
            assertEquals("no bend on the straight edge", 0, curvature(at(end, 0, 0)), .02);
            double[] tip = at(end, BatteryPill.PIECES - 1, 1);
            assertEquals("upright at the tip", 0, tip[2] / tip[3], 1e-3);
            double last = 0;
            for (int piece = 0; piece < BatteryPill.PIECES; piece++) {
                for (int i = 0; i <= 50; i++) {
                    double now = curvature(at(end, piece, i / 50.));
                    assertTrue("bends steadily, " + last + " then " + now, now > last - .02 && now < last + .06);
                    last = now;
                }
            }
            assertTrue("stays round, not pointed: " + last, last < 1.35);
        }
    }

    /** With no room for the ease-in the end is One UI's half circle. */
    @Test
    public void shortPillIsRound() {
        float[] end = BatteryPill.end(1);
        for (int piece = 0; piece < BatteryPill.PIECES; piece++) {
            for (int i = 0; i <= 20; i++) {
                double[] p = at(end, piece, i / 20.);
                assertEquals(1, Math.hypot(1 - p[0], 1 - p[1]), 1e-3);
            }
        }
        assertTrue(BatteryPill.end(1.3f)[0] < 1.301f);
    }

    @Test
    public void coloursMatchTheStackedLayers() {
        assertEquals(0xff112233, BatteryPill.over(0xff112233, 0x80ffffff));
        assertEquals(0x80ffffff, BatteryPill.over(0, 0x80ffffff));
        assertEquals(0, BatteryPill.over(0, 0));
        // 50% black over 40% black covers 70%.
        assertEquals(0xb3000000, BatteryPill.over(0x80000000, 0x66000000));
        assertEquals(0x33ffffff, BatteryPill.in(0x66ffffff, 0x80000000));
        assertEquals(0x66ffffff, BatteryPill.in(0x66ffffff, 0xff000000));
    }
}
