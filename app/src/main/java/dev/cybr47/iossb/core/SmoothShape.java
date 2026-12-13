package dev.cybr47.iossb.core;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * Draws a filled path with the same edge quality as a vector drawable. On a hardware canvas the
 * GPU smooths a path with four samples per pixel, so its edges have only three shades between
 * empty and full and look stepped next to One UI's icons. Platform vector drawables avoid that by
 * drawing into a bitmap on the CPU, with full edge coverage, and so does this.
 *
 * <p>The bitmap is drawn for the exact size and sub-pixel position the canvas asks for and is put
 * on whole pixels, so it is never resampled. It is kept until either changes; repeated drawing
 * allocates nothing. Colour, alpha and filter come from the paint and need no new bitmap.
 */
final class SmoothShape {
    /** Differences below this are float noise in the canvas matrix, not a new position. */
    private static final float SAME = 1 / 256f;

    /** Largest bitmap side in px; status icons stay far below it. */
    private static final float MAX_SIZE = 512f;

    private final Path path;
    private final RectF area = new RectF();
    private final Matrix matrix = new Matrix(), inverse = new Matrix();
    private final float[] values = new float[9];
    private Bitmap bitmap;
    private float scaleX, scaleY, shiftX, shiftY;

    SmoothShape(Path path) {
        this.path = path;
        path.computeBounds(area, true);
    }

    @SuppressWarnings("deprecation") // The matrix recorded so far, as VectorDrawable reads it.
    void draw(Canvas canvas, Paint paint) {
        if (!canvas.isHardwareAccelerated()) {
            canvas.drawPath(path, paint);
            return;
        }
        canvas.getMatrix(matrix);
        matrix.getValues(values);
        float sx = values[Matrix.MSCALE_X], sy = values[Matrix.MSCALE_Y];
        // Not plain scaling and moving, or no longer icon sized: the canvas draws the path itself.
        if (values[Matrix.MSKEW_X] != 0 || values[Matrix.MSKEW_Y] != 0 || !(sx > 0.01f) || !(sy > 0.01f)
                || area.width() * sx > MAX_SIZE || area.height() * sy > MAX_SIZE || !matrix.invert(inverse)) {
            canvas.drawPath(path, paint);
            return;
        }
        float x = values[Matrix.MTRANS_X], y = values[Matrix.MTRANS_Y];
        int left = (int) Math.floor(x + area.left * sx) - 1, top = (int) Math.floor(y + area.top * sy) - 1;
        if (bitmap == null || differs(sx, scaleX) || differs(sy, scaleY) || differs(x - left, shiftX)
                || differs(y - top, shiftY)) {
            render(sx, sy, x - left, y - top);
        }
        int saved = canvas.save();
        canvas.concat(inverse);
        canvas.drawBitmap(bitmap, left, top, paint);
        canvas.restoreToCount(saved);
    }

    private static boolean differs(float a, float b) {
        return Math.abs(a - b) > SAME;
    }

    /** A new bitmap each time: the render thread may still be showing the old one. */
    private void render(float sx, float sy, float x, float y) {
        int width = (int) Math.ceil(x + area.right * sx) + 1, height = (int) Math.ceil(y + area.bottom * sy) + 1;
        Bitmap next = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        next.setDensity(Bitmap.DENSITY_NONE);
        Canvas canvas = new Canvas(next);
        canvas.translate(x, y);
        canvas.scale(sx, sy);
        Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        white.setColor(Color.WHITE);
        canvas.drawPath(path, white);
        bitmap = next;
        scaleX = sx;
        scaleY = sy;
        shiftX = x;
        shiftY = y;
    }
}
