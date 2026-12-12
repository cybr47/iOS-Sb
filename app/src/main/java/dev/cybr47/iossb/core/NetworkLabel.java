package dev.cybr47.iossb.core;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.HashMap;
import java.util.Map;

/**
 * Network type indicators (5G, LTE, 5G+, SOS and so on) as shapes. The letters are drawn by this
 * project as lines of constant thickness, set to the width, height, weight and spacing measured
 * on iOS 16: 9.86 pt capitals, about 1.4 pt thick, narrower letters for labels of three or more
 * characters, and stacked UW and UC suffixes.
 *
 * <p>LTE+, LTE-A, 4G+, 2G, H and H+ do not exist on iOS; they use the same letters. A label
 * with a character that is not drawn here (such as "No SIM") has no shape and stays text.
 */
public final class NetworkLabel {
    /** Height of the capitals, and how far their baseline sits below the bar's centre, in points. */
    private static final float CAPS = 9.86f, BASELINE = 5.5f;
    private static final float STROKE = 1.4f;
    private static final float BEARING_LEFT = 1f, BEARING_RIGHT = .65f;
    private static final String LETTERS = "12345GEHLTAx+-";
    private static final Map<String, NetworkLabel> CACHE = new HashMap<>();

    /** Filled shape whose capitals start at y = 0, and the label's advance, in points. */
    private final Path shape;
    private final float width, top;

    private NetworkLabel(Path shape, float width, float top) {
        this.shape = shape;
        this.width = width;
        this.top = top;
    }

    /** Whether {@code label} has a shape. */
    public static boolean supports(String label) {
        if (label.equals("SOS")) return true;
        String letters = letters(label);
        for (int i = 0; i < letters.length(); i++) {
            if (LETTERS.indexOf(letters.charAt(i)) < 0) return false;
        }
        return !letters.isEmpty();
    }

    /** The label's shape, or null when it has to be drawn as text. Built once per label. */
    static NetworkLabel of(String label) {
        NetworkLabel cached = CACHE.get(label);
        if (cached == null && supports(label)) {
            cached = label.equals("SOS") ? sos() : build(label);
            CACHE.put(label, cached);
        }
        return cached;
    }

    float width() {
        return width;
    }

    void draw(Canvas canvas, float left, float centerY, float scale, Paint paint) {
        int saved = canvas.save();
        canvas.translate(left, centerY + top * scale);
        canvas.scale(scale, scale);
        canvas.drawPath(shape, paint);
        canvas.restoreToCount(saved);
    }

    /** "UW", "UC" or "E" after a 5G label, drawn small; otherwise empty. */
    private static String suffix(String label) {
        return switch (label) {
            case "5G UW" -> "UW";
            case "5G UC" -> "UC";
            case "5G E" -> "E";
            default -> "";
        };
    }

    /** The full-size part of a label, without its suffix. */
    private static String letters(String label) {
        return suffix(label).isEmpty() ? label : "5G";
    }

    private static NetworkLabel build(String label) {
        String letters = letters(label), suffix = suffix(label);
        boolean narrow = letters.length() > 2 || !suffix.isEmpty();
        Path shape = new Path();
        float x = BEARING_LEFT;
        for (int i = 0; i < letters.length(); i++) {
            char letter = letters.charAt(i);
            if (i > 0) x += gap(letters.charAt(i - 1), letter, narrow);
            x += place(shape, letter(letter, fit(letter, narrow)), x, 0f);
        }
        switch (suffix) {
            case "E" -> {
                x += 2.44f;
                x += place(shape, smallE(), x, CAPS - 7.34f);
            }
            case "UW" -> {
                place(shape, smallU(), x + 1.33f, -.24f);
                x += .65f;
                x += place(shape, smallW(), x, 5.55f);
            }
            case "UC" -> {
                place(shape, smallU(), x + 1.33f, -.24f);
                x += 1.07f;
                x += place(shape, smallC(), x, 5.3f);
            }
            default -> { }
        }
        // iOS sets a lone G or E one point larger, on a lower baseline.
        if (label.equals("G") || label.equals("E")) {
            float larger = 15f / 14f;
            Matrix matrix = new Matrix();
            matrix.setScale(larger, larger);
            shape.transform(matrix);
            return new NetworkLabel(shape, (x + BEARING_RIGHT) * larger, 6.1667f - CAPS * larger);
        }
        return new NetworkLabel(shape, x + BEARING_RIGHT, BASELINE - CAPS);
    }

    /** Space between two letters, measured on LTE, 1x, 5G and 5G+. */
    private static float gap(char before, char letter, boolean narrow) {
        if (before == 'L' && letter == 'T') return -.29f;
        if (letter == 'x') return 1.9f;
        return narrow ? 1.2f : 1.35f;
    }

    /** Width relative to the letter's drawing. L, T and E are drawn at their narrow width. */
    private static float fit(char letter, boolean narrow) {
        if ("LTE".indexOf(letter) >= 0) return narrow ? 1f : 1.135f;
        return narrow ? .87f : 1f;
    }

    /** A drawn letter: its area and the width of its ink. */
    private record Letter(Path area, float width) {}

    private static float place(Path shape, Letter letter, float x, float y) {
        shape.addPath(letter.area, x, y);
        return letter.width;
    }

    private static Letter letter(char letter, float fit) {
        return switch (letter) {
            case '1' -> area(Shapes.line(true, 2.62f, 0f, 4.13f, 0f, 4.13f, 9.86f, 2.7f, 9.86f,
                    2.7f, 1.5f, 2.64f, 1.5f, 0f, 3.32f, 0f, 1.85f), 4.13f, fit);
            case '2' -> two(fit);
            case '3' -> three(fit);
            case '4' -> {
                Path p = Shapes.line(true, 4.05f, 0f, 6.22f, 0f, 6.22f, 6.62f, 7.66f, 6.62f, 7.66f, 7.9f,
                        6.22f, 7.9f, 6.22f, 9.86f, 4.83f, 9.86f, 4.83f, 7.9f, 0f, 7.9f, 0f, 6.58f);
                p.op(Shapes.line(true, 4.83f, 1.29f, 4.77f, 1.29f, 1.47f, 6.54f, 1.47f, 6.62f, 4.83f, 6.62f),
                        Path.Op.DIFFERENCE);
                yield area(p, 7.66f, fit);
            }
            case '5' -> five(fit);
            case 'G' -> {
                Path p = new Path();
                p.moveTo(7.95f, 3.1f);
                p.cubicTo(7.5f, 1.4f, 6.3f, .46f, 4.55f, .46f);
                p.cubicTo(2.15f, .46f, .7f, 2.15f, .7f, 4.93f);
                p.cubicTo(.7f, 7.72f, 2.15f, 9.4f, 4.57f, 9.4f);
                p.cubicTo(6.75f, 9.4f, 8.12f, 8.02f, 8.12f, 5.85f);
                p.lineTo(8.12f, 5.48f);
                p.lineTo(4.65f, 5.48f);
                yield lines(p, 8.82f, fit);
            }
            case 'L' -> lines(Shapes.line(false, .7f, 0f, .7f, 9.2f, 5.45f, 9.2f), 5.45f, fit);
            case 'T' -> {
                Path p = Shapes.line(false, 0f, .66f, 6.7f, .66f);
                p.addPath(Shapes.line(false, 3.35f, .66f, 3.35f, 9.86f));
                yield lines(p, 6.7f, fit);
            }
            case 'E' -> {
                Path p = Shapes.line(false, 5.55f, .66f, .7f, .66f, .7f, 9.2f, 5.55f, 9.2f);
                p.addPath(Shapes.line(false, .7f, 4.83f, 5.25f, 4.83f));
                yield lines(p, 5.55f, fit);
            }
            case 'H' -> {
                Path p = Shapes.line(false, .7f, 0f, .7f, 9.86f);
                p.addPath(Shapes.line(false, 7f, 0f, 7f, 9.86f));
                p.addPath(Shapes.line(false, .7f, 4.83f, 7f, 4.83f));
                yield lines(p, 7.7f, fit);
            }
            case 'A' -> {
                Path p = Shapes.line(true, 3.15f, 0f, 4.85f, 0f, 8f, 9.86f, 6.5f, 9.86f, 5.72f, 7.25f,
                        2.28f, 7.25f, 1.5f, 9.86f, 0f, 9.86f);
                p.op(Shapes.line(true, 4f, 1.4f, 5.35f, 5.98f, 2.65f, 5.98f), Path.Op.DIFFERENCE);
                yield area(p, 8f, fit);
            }
            case 'x' -> {
                Path p = Shapes.line(true, .12f, 2.43f, 1.75f, 2.43f, 6.69f, 9.86f, 5.02f, 9.86f);
                p.op(Shapes.line(true, 6.57f, 2.43f, 4.98f, 2.43f, 0f, 9.86f, 1.6f, 9.86f), Path.Op.UNION);
                yield area(p, 6.69f, fit);
            }
            case '+' -> {
                Path p = Shapes.line(false, 0f, 5.87f, 6.49f, 5.87f);
                p.addPath(Shapes.line(false, 3.245f, 2.41f, 3.245f, 9.34f));
                yield lines(p, 6.49f, 1f);
            }
            case '-' -> lines(Shapes.line(false, 0f, 5.87f, 3.4f, 5.87f), 3.4f, 1f);
            default -> throw new IllegalArgumentException("No shape for " + letter);
        };
    }

    private static Letter two(float fit) {
        Path p = new Path();
        p.moveTo(.75f, 3.1f);
        p.cubicTo(.75f, 1.5f, 1.85f, .51f, 3.5f, .51f);
        p.cubicTo(5.1f, .51f, 6.2f, 1.45f, 6.2f, 2.85f);
        p.cubicTo(6.2f, 3.8f, 5.75f, 4.55f, 4.5f, 5.8f);
        p.lineTo(1.5f, 8.8f);
        Letter letter = lines(p, 7f, fit);
        letter.area.op(area(Shapes.line(true, .5f, 8.8f, 1f, 8.31f, 2.8f, 8.54f, 6.9f, 8.54f,
                6.9f, 9.86f, .5f, 9.86f), 7f, fit).area, Path.Op.UNION);
        return letter;
    }

    private static Letter three(float fit) {
        Path p = new Path();
        p.moveTo(.88f, 2.65f);
        p.cubicTo(1f, 1.3f, 2.05f, .51f, 3.55f, .51f);
        p.cubicTo(5.1f, .51f, 6.05f, 1.35f, 6.05f, 2.65f);
        p.cubicTo(6.05f, 3.95f, 5.1f, 4.75f, 3.65f, 4.75f);
        p.lineTo(2.2f, 4.75f);
        p.moveTo(3.65f, 4.75f);
        p.cubicTo(5.4f, 4.75f, 6.5f, 5.6f, 6.5f, 7.05f);
        p.cubicTo(6.5f, 8.45f, 5.3f, 9.36f, 3.55f, 9.36f);
        p.cubicTo(1.9f, 9.36f, .8f, 8.55f, .69f, 7.2f);
        return lines(p, 7.2f, fit);
    }

    private static Letter five(float fit) {
        Path p = Shapes.line(false, 6.45f, .64f, 1.3f, .64f, .93f, 5.5f);
        p.moveTo(.98f, 5.15f);
        p.cubicTo(1.55f, 4.4f, 2.45f, 4f, 3.45f, 4f);
        p.cubicTo(5.1f, 4f, 6.27f, 5.05f, 6.27f, 6.65f);
        p.cubicTo(6.27f, 8.25f, 5.1f, 9.42f, 3.42f, 9.42f);
        p.cubicTo(1.9f, 9.42f, .85f, 8.6f, .68f, 7.25f);
        return lines(p, 6.97f, fit);
    }

    private static Letter smallE() {
        Path p = Shapes.line(false, 4.33f, .65f, .7f, .65f, .7f, 6.69f, 4.33f, 6.69f);
        p.addPath(Shapes.line(false, .7f, 3.6f, 4.1f, 3.6f));
        return lines(p, 4.33f, 1f);
    }

    private static Letter smallU() {
        Path p = new Path();
        p.moveTo(.6f, 0f);
        p.lineTo(.6f, 2.65f);
        p.cubicTo(.6f, 4.37f, 3.62f, 4.37f, 3.62f, 2.65f);
        p.lineTo(3.62f, 0f);
        return new Letter(Shapes.stroke(p, 1.2f, Paint.Cap.BUTT, Paint.Join.MITER), 4.22f);
    }

    private static Letter smallW() {
        return new Letter(Shapes.line(true, 0f, 0f, 1.16f, 0f, 1.83f, 2.9f, 1.9f, 2.9f, 2.6f, 0f,
                2.98f, 0f, 3.68f, 2.9f, 3.75f, 2.9f, 4.42f, 0f, 5.58f, 0f, 4.35f, 4.55f, 3.2f, 4.55f,
                2.82f, 2.1f, 2.76f, 2.1f, 2.38f, 4.55f, 1.23f, 4.55f), 5.58f);
    }

    private static Letter smallC() {
        Path p = new Path();
        p.moveTo(4.05f, 1.75f);
        p.cubicTo(3.85f, 1.02f, 3.25f, .58f, 2.42f, .58f);
        p.cubicTo(1.3f, .58f, .6f, 1.27f, .6f, 2.4f);
        p.cubicTo(.6f, 3.53f, 1.3f, 4.22f, 2.42f, 4.22f);
        p.cubicTo(3.25f, 4.22f, 3.87f, 3.78f, 4.07f, 3.02f);
        return new Letter(Shapes.stroke(p, 1.17f, Paint.Cap.BUTT, Paint.Join.MITER), 4.74f);
    }

    /** iOS draws SOS narrower and lower than the other labels: 18.3 x 9.33 pt, centred. */
    private static NetworkLabel sos() {
        Path curve = new Path();
        curve.moveTo(4.62f, 2.95f);
        curve.cubicTo(4.55f, 1.5f, 3.85f, .66f, 2.7f, .66f);
        curve.cubicTo(1.5f, .66f, .78f, 1.4f, .78f, 2.5f);
        curve.cubicTo(.78f, 3.6f, 1.45f, 4.08f, 2.7f, 4.5f);
        curve.cubicTo(4.05f, 4.95f, 4.7f, 5.5f, 4.7f, 6.72f);
        curve.cubicTo(4.7f, 7.92f, 3.92f, 8.67f, 2.7f, 8.67f);
        curve.cubicTo(1.45f, 8.67f, .74f, 7.85f, .68f, 6.4f);
        Path ring = new Path();
        ring.moveTo(2.985f, .66f);
        ring.cubicTo(4.55f, .66f, 5.28f, 2f, 5.28f, 4.665f);
        ring.cubicTo(5.28f, 7.33f, 4.55f, 8.67f, 2.985f, 8.67f);
        ring.cubicTo(1.42f, 8.67f, .69f, 7.33f, .69f, 4.665f);
        ring.cubicTo(.69f, 2f, 1.42f, .66f, 2.985f, .66f);
        ring.close();
        Letter s = lines(curve, 5.4f, 1f), o = lines(ring, 5.97f, 1f);
        Path shape = new Path();
        float x = BEARING_RIGHT, gap = .76f;
        x += place(shape, s, x, 0f) + gap;
        x += place(shape, o, x, 0f) + gap;
        x += place(shape, s, x, 0f);
        return new NetworkLabel(shape, x + BEARING_RIGHT, -9.33f / 2f);
    }

    /** Draws lines at the normal thickness; {@code fit} narrows the letter but not its lines. */
    private static Letter lines(Path path, float width, float fit) {
        float target = width * fit;
        if (fit != 1f) {
            Matrix matrix = new Matrix();
            matrix.setScale((target - STROKE) / (width - STROKE), 1f, STROKE / 2f, 0f);
            path.transform(matrix);
        }
        return new Letter(Shapes.stroke(path, STROKE, Paint.Cap.BUTT, Paint.Join.MITER), target);
    }

    private static Letter area(Path path, float width, float fit) {
        if (fit != 1f) {
            Matrix matrix = new Matrix();
            matrix.setScale(fit, 1f);
            path.transform(matrix);
        }
        return new Letter(path, width * fit);
    }
}
