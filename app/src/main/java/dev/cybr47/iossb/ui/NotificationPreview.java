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
 * Preview of notification cards with the chosen roundness. Uses the same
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
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), 14 * d, 14 * d, wallpaper);
        float margin = 14 * d, y = 16 * d;
        // A short card (pill-height) and a taller expanded card.
        y = drawCard(canvas, margin, y, getWidth() - margin, 64 * d, radius, d) + 10 * d;
        drawCard(canvas, margin, y, getWidth() - margin, 112 * d, radius, d);
    }

    private float drawCard(Canvas canvas, float left, float top, float right, float height, float radius, float d) {
        float bottom = top + height;
        if (settings.continuousCorners()) {
            ContinuousCorners.set(path, left, top, right, bottom, radius, radius, ContinuousCorners.IOS_SMOOTHING);
        } else {
            path.reset();
            float r = Math.min(radius, height / 2f);
            path.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW);
        }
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
