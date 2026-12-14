package dev.cybr47.iossb.core;

import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Construction helpers for the icon paths. Used once per icon, never while drawing. */
final class Shapes {
    private Shapes() {}

    /** The area covered by drawing {@code line} with a stroke, as a path that can be filled. */
    static Path stroke(Path line, float width, Paint.Cap cap, Paint.Join join) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(cap);
        paint.setStrokeJoin(join);
        paint.setStrokeMiter(8f);
        Path area = new Path();
        paint.getFillPath(line, area);
        return area;
    }

    static Path round(Path line, float width) {
        return stroke(line, width, Paint.Cap.ROUND, Paint.Join.ROUND);
    }

    /** {@code shape} grown by {@code radius}, with rounded corners. */
    static Path grow(Path shape, float radius) {
        Path area = round(shape, radius * 2f);
        area.op(shape, Path.Op.UNION);
        return area;
    }

    /** Open or closed line through x, y pairs. */
    static Path line(boolean closed, float... points) {
        Path path = new Path();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        if (closed) path.close();
        return path;
    }

    static Path circle(float x, float y, float radius) {
        Path path = new Path();
        path.addCircle(x, y, radius, Path.Direction.CW);
        return path;
    }

    static Path box(float left, float top, float right, float bottom, float radius) {
        Path path = new Path();
        path.addRoundRect(new RectF(left, top, right, bottom), radius, radius, Path.Direction.CW);
        return path;
    }
}
