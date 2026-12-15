package dev.cybr47.iossb.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Android vector {@code pathData} with absolute M, L, C and Z commands only, which is all the
 * One UI 6 battery paths use. Parsed once; {@link #commands} holds each command letter followed by
 * its coordinates, so the result can be replayed into an {@code android.graphics.Path}.
 */
final class PathData {
    /** Each entry: the command letter, then its coordinates (0, 2 or 6 floats). */
    final List<Object[]> commands = new ArrayList<>();
    float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

    PathData(String data) {
        int i = 0, n = data.length();
        while (i < n) {
            char c = data.charAt(i);
            if (Character.isWhitespace(c) || c == ',') {
                i++;
                continue;
            }
            int count = switch (c) {
                case 'M', 'L' -> 2;
                case 'C' -> 6;
                case 'Z', 'z' -> 0;
                default -> throw new IllegalArgumentException("Unsupported path command " + c);
            };
            i++;
            float[] values = new float[count];
            for (int k = 0; k < count; k++) {
                while (i < n && (Character.isWhitespace(data.charAt(i)) || data.charAt(i) == ',')) i++;
                int start = i;
                if (i < n && (data.charAt(i) == '-' || data.charAt(i) == '+')) i++;
                while (i < n && (Character.isDigit(data.charAt(i)) || data.charAt(i) == '.')) i++;
                if (start == i) throw new IllegalArgumentException("Missing number after " + c);
                values[k] = Float.parseFloat(data.substring(start, i));
                if (k % 2 == 0) {
                    minX = Math.min(minX, values[k]);
                    maxX = Math.max(maxX, values[k]);
                } else {
                    minY = Math.min(minY, values[k]);
                    maxY = Math.max(maxY, values[k]);
                }
            }
            commands.add(new Object[] {Character.toUpperCase(c), values});
        }
    }
}
