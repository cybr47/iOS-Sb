package dev.cybr47.iossb.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import dev.cybr47.iossb.core.ClassicRow;

final class PreviewIcons implements ClassicRow.Icons {
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean panel;
    private int count;

    PreviewIcons(boolean panel, int count) {
        this.panel = panel;
        this.count = count;
        pen.setStrokeWidth(1.45f);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStyle(Paint.Style.STROKE);
    }

    void setCount(int count) {
        this.count = count;
    }

    @Override public int count() { return count; }

    @Override
    public void draw(int index, Canvas canvas, float centerX, float centerY, int size, int tint) {
        canvas.save();
        canvas.translate(centerX - size / 2f, centerY - size / 2f);
        canvas.scale(size / 16f, size / 16f);
        pen.setColor(tint);
        path.reset();
        if (panel) {
            switch (index % 4) {
                case 0 -> {
                    path.moveTo(4, 4);
                    path.lineTo(12, 12);
                    path.lineTo(8, 14);
                    path.lineTo(8, 2);
                    path.lineTo(12, 4);
                    path.lineTo(4, 12);
                }
                case 1 -> {
                    canvas.drawCircle(8, 8, 5.6f, pen);
                    path.moveTo(5.5f, 8);
                    path.lineTo(10.5f, 8);
                }
                case 2 -> {
                    canvas.drawCircle(8, 8, 4.4f, pen);
                    canvas.drawLine(3, 4, 5, 2.5f, pen);
                    canvas.drawLine(11, 2.5f, 13, 4, pen);
                    path.moveTo(8, 5.5f);
                    path.lineTo(8, 8);
                    path.lineTo(10, 9);
                }
                default -> {
                    canvas.drawCircle(6, 6, 3, pen);
                    path.moveTo(8.2f, 8.3f);
                    path.lineTo(13, 13);
                    path.moveTo(11, 11);
                    path.lineTo(12.8f, 9.5f);
                }
            }
        } else {
            switch (index % 3) {
                case 0 -> {
                    canvas.drawRoundRect(2, 3.5f, 14, 12.5f, 1.6f, 1.6f, pen);
                    path.moveTo(3, 5);
                    path.lineTo(8, 9);
                    path.lineTo(13, 5);
                }
                case 1 -> {
                    path.moveTo(2.2f, 3.8f);
                    path.lineTo(13.8f, 3.8f);
                    path.lineTo(13.8f, 10.5f);
                    path.lineTo(7.3f, 10.5f);
                    path.lineTo(4.1f, 13.3f);
                    path.lineTo(4.1f, 10.5f);
                    path.lineTo(2.2f, 10.5f);
                    path.close();
                }
                default -> {
                    canvas.drawCircle(8, 8, 5.5f, pen);
                    path.moveTo(8, 4.7f);
                    path.lineTo(8, 8);
                    path.lineTo(10.7f, 9.6f);
                }
            }
        }
        canvas.drawPath(path, pen);
        canvas.restore();
    }
}
