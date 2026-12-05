package dev.cybr47.iossb.core;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

final class ClassicGlyphs {
    static final float CELL_WIDTH = 17.5f;
    static final float WIFI_WIDTH = 15.4f;
    static final float BATTERY_WIDTH = 24.5f;

    private static final float[] CELL_HEIGHTS = {4.3f, 6.2f, 8.5f, 10.7f};
    private static final Path[] WIFI = {wifiOuter(), wifiInner(), wifiBase()};
    private static final Path BOLT = polygon(13.9f, 1.8f, 8.5f, 6.4f, 11.55f, 6.4f,
            10.55f, 10.1f, 16.15f, 5.25f, 13.05f, 5.25f);
    private static final Path PLANE = polygon(7, 0, 8.3f, 1.3f, 8.35f, 4.85f, 13.6f, 8.1f,
            13.6f, 9.3f, 8.35f, 7.7f, 8.35f, 10.35f, 10.2f, 11.5f,
            10.2f, 12.05f, 7, 11.45f, 3.8f, 12.05f, 3.8f, 11.5f, 5.65f, 10.35f,
            5.65f, 7.7f, 0.4f, 9.3f, 0.4f, 8.1f, 5.65f, 4.85f, 5.7f, 1.3f);

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    void cellular(Canvas canvas, float x, float y, float scale, int tint, int bars) {
        begin(canvas, x, y, scale, 11f);
        for (int i = 0; i < CELL_HEIGHTS.length; i++) {
            color(tint, i < bars ? 1f : .26f);
            float left = i * 4.55f;
            canvas.drawRoundRect(left, 10.8f - CELL_HEIGHTS[i], left + 3.5f,
                    10.8f, .87f, .87f, paint);
        }
        canvas.restore();
    }

    void wifi(Canvas canvas, float x, float y, float scale, int tint, int bars, boolean warning) {
        begin(canvas, x, y, scale, 11.5f);
        for (int i = 0; i < WIFI.length; i++) {
            color(tint, bars >= WIFI.length - i ? 1f : .26f);
            canvas.drawPath(WIFI[i], paint);
        }
        if (warning) {
            color(tint, 1f);
            canvas.drawRoundRect(15f, 5.85f, 16.4f, 9f, .7f, .7f, paint);
            canvas.drawCircle(15.7f, 10.55f, .72f, paint);
        }
        canvas.restore();
    }

    void battery(Canvas canvas, float x, float y, float scale, int tint, BarState.Battery battery) {
        begin(canvas, x, y, scale, 11.7f);
        color(tint, .38f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.93f);
        canvas.drawRoundRect(.5f, .65f, 22.2f, 11.05f, 2.45f, 2.45f, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(23.25f, 3.85f, 24.5f, 7.85f, .64f, .76f, paint);
        int fill = switch (battery.fill()) {
            case NORMAL -> tint;
            case CHARGING -> 0xff30cc55;
            case LOW -> 0xffff3b30;
            case POWER_SAVE -> 0xffffcc00;
        };
        float width = 18.55f * battery.level() / 100f;
        if (width > 0f) {
            color(fill, battery.fill() == BarState.Fill.NORMAL ? 1f : Color.alpha(tint) / 255f);
            float radius = Math.min(1.25f, width / 2f);
            canvas.drawRoundRect(2.08f, 2.25f, 2.08f + width, 9.45f, radius, radius, paint);
        }
        if (battery.charging()) {
            // The bolt stays legible even when its left edge sits outside a small green fill.
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(.8f);
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            color(0xff20482e, .86f * Color.alpha(tint) / 255f);
            canvas.drawPath(BOLT, paint);
            paint.setStyle(Paint.Style.FILL);
            color(Color.WHITE, Color.alpha(tint) / 255f);
            canvas.drawPath(BOLT, paint);
        }
        canvas.restore();
    }

    void airplane(Canvas canvas, float x, float y, float scale, int tint) {
        begin(canvas, x, y, scale, 12f);
        color(tint, 1f);
        canvas.drawPath(PLANE, paint);
        canvas.restore();
    }

    void dot(Canvas canvas, float x, float y, float radius, int tint) {
        color(tint, 1f);
        canvas.drawCircle(x, y, radius, paint);
    }

    private void begin(Canvas canvas, float x, float y, float scale, float height) {
        canvas.save();
        canvas.translate(x, y - height * scale / 2f);
        canvas.scale(scale, scale);
    }

    private void color(int tint, float opacity) {
        paint.setColor(tint);
        paint.setAlpha(Math.round(Color.alpha(tint) * opacity));
    }

    private static Path wifiOuter() {
        Path path = new Path();
        path.moveTo(.15f, 3.1f);
        path.cubicTo(4.25f, -.95f, 11.17f, -.95f, 15.28f, 3.1f);
        path.quadTo(15.57f, 3.42f, 15.24f, 3.77f);
        path.lineTo(14.17f, 4.85f);
        path.quadTo(13.91f, 5.12f, 13.55f, 4.82f);
        path.cubicTo(10.46f, 1.88f, 4.99f, 1.88f, 1.88f, 4.82f);
        path.quadTo(1.55f, 5.13f, 1.25f, 4.81f);
        path.lineTo(.16f, 3.73f);
        path.quadTo(-.15f, 3.4f, .15f, 3.1f);
        path.close();
        return path;
    }

    private static Path wifiInner() {
        Path path = new Path();
        path.moveTo(2.99f, 5.92f);
        path.cubicTo(5.45f, 3.71f, 9.99f, 3.71f, 12.44f, 5.92f);
        path.quadTo(12.71f, 6.18f, 12.44f, 6.47f);
        path.lineTo(11.27f, 7.64f);
        path.quadTo(11.01f, 7.89f, 10.7f, 7.63f);
        path.cubicTo(9.16f, 6.41f, 6.28f, 6.41f, 4.73f, 7.63f);
        path.quadTo(4.43f, 7.89f, 4.16f, 7.64f);
        path.lineTo(2.99f, 6.47f);
        path.quadTo(2.72f, 6.18f, 2.99f, 5.92f);
        path.close();
        return path;
    }

    private static Path wifiBase() {
        Path path = new Path();
        path.moveTo(5.85f, 8.78f);
        path.quadTo(7.72f, 7.2f, 9.59f, 8.78f);
        path.quadTo(9.9f, 9.04f, 9.58f, 9.35f);
        path.lineTo(8.02f, 10.96f);
        path.quadTo(7.71f, 11.26f, 7.42f, 10.96f);
        path.lineTo(5.86f, 9.35f);
        path.quadTo(5.53f, 9.04f, 5.85f, 8.78f);
        path.close();
        return path;
    }

    private static Path polygon(float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        path.close();
        return path;
    }
}
