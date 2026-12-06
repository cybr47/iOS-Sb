package dev.cybr47.iossb.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import dev.cybr47.iossb.core.BarSettings;
import dev.cybr47.iossb.core.ContinuousCorners;

/**
 * Preview of a notification card and the music card with the chosen roundness. Uses the same
 * {@link ContinuousCorners} path as the System UI hook, on One UI 9's 36 dp maximum radius.
 */
final class NotificationPreview extends View {
    /** One UI 9 dimen/notification_corner_radius. */
    static final float ONE_UI_MAX_RADIUS_DP = 36f;

    private final Paint wallpaper = new Paint();
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean dark;
    private BarSettings settings = BarSettings.DEFAULT;

    NotificationPreview(Context context, boolean dark) {
        super(context);
        this.dark = dark;
        card.setColor(dark ? 0xE6262A36 : 0xF2FFFFFF);
        line.setColor(dark ? 0x66FFFFFF : 0x55182034);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setSettings(BarSettings settings) {
        if (settings.equals(this.settings)) return;
        this.settings = settings;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        wallpaper.setShader(new LinearGradient(0, 0, w, h,
                dark ? new int[] {0xff2b3a67, 0xff5a3d6e, 0xff1f5260} : new int[] {0xff7fa7e8, 0xffc59bd6, 0xff8fd0c8},
                null, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float radius = ONE_UI_MAX_RADIUS_DP * d * settings.notificationRoundness() / 100f;
        float music = ONE_UI_MAX_RADIUS_DP * d * settings.mediaRoundness() / 100f;
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 14 * d, 14 * d, wallpaper);
        float margin = 14 * d, y = 16 * d;
        // The music card on top, as in the shade, then a notification.
        y = drawMusic(canvas, margin, y, getWidth() - margin, 112 * d, music, d) + 10 * d;
        drawCard(canvas, margin, y, getWidth() - margin, 64 * d, radius, d);
    }

    private float drawMusic(Canvas canvas, float left, float top, float right, float height, float radius, float d) {
        float bottom = top + height;
        shape(left, top, right, bottom, radius);
        canvas.drawPath(path, card);
        // Artwork, title lines, progress bar and controls.
        canvas.drawRoundRect(left + 18 * d, top + 16 * d, left + 62 * d, top + 60 * d, 8 * d, 8 * d, line);
        canvas.drawRoundRect(left + 74 * d, top + 26 * d, left + 74 * d + (right - left) * .4f, top + 32 * d,
                3 * d, 3 * d, line);
        canvas.drawRoundRect(left + 74 * d, top + 42 * d, left + 74 * d + (right - left) * .25f, top + 48 * d,
                3 * d, 3 * d, line);
        canvas.drawRoundRect(left + 18 * d, top + 76 * d, right - 18 * d, top + 80 * d, 2 * d, 2 * d, line);
        float cx = (left + right) / 2f, cy = top + 96 * d;
        canvas.drawCircle(cx - 40 * d, cy, 5 * d, line);
        canvas.drawCircle(cx, cy, 8 * d, line);
        canvas.drawCircle(cx + 40 * d, cy, 5 * d, line);
        return bottom;
    }

    private void shape(float left, float top, float right, float bottom, float radius) {
        if (settings.continuousCorners()) {
            ContinuousCorners.set(path, left, top, right, bottom, radius, radius, ContinuousCorners.IOS_SMOOTHING);
        } else {
            path.reset();
            float r = Math.min(radius, (bottom - top) / 2f);
            path.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW);
        }
    }

    private float drawCard(Canvas canvas, float left, float top, float right, float height, float radius, float d) {
        float bottom = top + height;
        shape(left, top, right, bottom, radius);
        canvas.drawPath(path, card);
        // Icon and text placeholders.
        float cy = top + 32 * d;
        canvas.drawCircle(left + 34 * d, cy, 14 * d, line);
        canvas.drawRoundRect(left + 58 * d, cy - 9 * d, left + 58 * d + (right - left) * .45f, cy - 3 * d, 3 * d, 3 * d, line);
        canvas.drawRoundRect(left + 58 * d, cy + 3 * d, left + 58 * d + (right - left) * .3f, cy + 9 * d, 3 * d, 3 * d, line);
        if (height > 80 * d) {
            canvas.drawRoundRect(left + 20 * d, top + 62 * d, right - 20 * d, top + 68 * d, 3 * d, 3 * d, line);
            canvas.drawRoundRect(left + 20 * d, top + 78 * d, right - 60 * d, top + 84 * d, 3 * d, 3 * d, line);
        }
        return bottom;
    }
}
