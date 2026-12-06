package dev.cybr47.iossb.core;

import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;

/** Minimal parser for VectorDrawable / SVG path data: M L H V C S Q T Z, absolute and relative. */
public final class SvgPath {
    private final String data;
    private int index;

    private SvgPath(String data) {
        this.data = data;
    }

    /** Returns one {@link Path} per subpath (each starting with M). */
    public static List<Path> subpaths(String data) {
        return new SvgPath(data).parse();
    }

    private List<Path> parse() {
        List<Path> out = new ArrayList<>();
        Path path = null;
        float x = 0, y = 0, startX = 0, startY = 0, ctrlX = 0, ctrlY = 0;
        char command = 0, previous = 0;
        while (true) {
            skipSeparators();
            if (index >= data.length()) break;
            char c = data.charAt(index);
            if (Character.isLetter(c)) {
                command = c;
                index++;
            } else if (command == 0) {
                throw new IllegalArgumentException("Path data must start with a command");
            } else if (command == 'M') {
                command = 'L';
            } else if (command == 'm') {
                command = 'l';
            }
            boolean relative = Character.isLowerCase(command);
            float ox = relative ? x : 0, oy = relative ? y : 0;
            switch (Character.toUpperCase(command)) {
                case 'M' -> {
                    path = new Path();
                    out.add(path);
                    x = ox + number();
                    y = oy + number();
                    startX = x;
                    startY = y;
                    path.moveTo(x, y);
                }
                case 'L' -> {
                    x = ox + number();
                    y = oy + number();
                    require(path).lineTo(x, y);
                }
                case 'H' -> {
                    x = ox + number();
                    require(path).lineTo(x, y);
                }
                case 'V' -> {
                    y = oy + number();
                    require(path).lineTo(x, y);
                }
                case 'C' -> {
                    float x1 = ox + number(), y1 = oy + number();
                    ctrlX = ox + number();
                    ctrlY = oy + number();
                    x = ox + number();
                    y = oy + number();
                    require(path).cubicTo(x1, y1, ctrlX, ctrlY, x, y);
                }
                case 'S' -> {
                    boolean smooth = "CcSs".indexOf(previous) >= 0;
                    float x1 = smooth ? 2 * x - ctrlX : x, y1 = smooth ? 2 * y - ctrlY : y;
                    ctrlX = ox + number();
                    ctrlY = oy + number();
                    x = ox + number();
                    y = oy + number();
                    require(path).cubicTo(x1, y1, ctrlX, ctrlY, x, y);
                }
                case 'Q' -> {
                    ctrlX = ox + number();
                    ctrlY = oy + number();
                    x = ox + number();
                    y = oy + number();
                    require(path).quadTo(ctrlX, ctrlY, x, y);
                }
                case 'T' -> {
                    boolean smooth = "QqTt".indexOf(previous) >= 0;
                    ctrlX = smooth ? 2 * x - ctrlX : x;
                    ctrlY = smooth ? 2 * y - ctrlY : y;
                    x = ox + number();
                    y = oy + number();
                    require(path).quadTo(ctrlX, ctrlY, x, y);
                }
                case 'Z' -> {
                    require(path).close();
                    x = startX;
                    y = startY;
                }
                default -> throw new IllegalArgumentException("Unsupported path command " + command);
            }
            previous = command;
        }
        return out;
    }

    private static Path require(Path path) {
        if (path == null) throw new IllegalArgumentException("Path command before M");
        return path;
    }

    private void skipSeparators() {
        while (index < data.length()) {
            char c = data.charAt(index);
            if (c == ',' || Character.isWhitespace(c)) index++;
            else break;
        }
    }

    private float number() {
        skipSeparators();
        int start = index;
        if (index < data.length() && (data.charAt(index) == '-' || data.charAt(index) == '+')) index++;
        boolean dot = false, exponent = false;
        while (index < data.length()) {
            char c = data.charAt(index);
            if (Character.isDigit(c)) {
                index++;
            } else if (c == '.' && !dot && !exponent) {
                dot = true;
                index++;
            } else if ((c == 'e' || c == 'E') && !exponent) {
                exponent = true;
                index++;
                if (index < data.length() && (data.charAt(index) == '-' || data.charAt(index) == '+')) index++;
            } else {
                break;
            }
        }
        if (start == index) throw new IllegalArgumentException("Expected a number at " + start);
        return Float.parseFloat(data.substring(start, index));
    }
}
