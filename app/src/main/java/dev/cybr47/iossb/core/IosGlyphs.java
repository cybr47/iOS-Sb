package dev.cybr47.iossb.core;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import java.util.List;

/**
 * Canvas renderings of the status icons.
 *
 * <ul>
 * <li>Mobile signal and airplane mode: owner-supplied VectorDrawables (see {@link PxVectors}).
 * Unlit signal bars are drawn at the source's 25% fill alpha.</li>
 * <li>Battery: Iconify's {@code LandscapeBatteryiOS15} paths from {@code battery_configs.xml}
 * (perimeter, fill mask and bolt on a 24 x 12 grid) and its colours: green while charging,
 * yellow in power saving and red at 20% or less. The terminal points right.</li>
 * <li>Wi-Fi: Iconify has no iOS Wi-Fi pack, so this keeps the module's own three-segment
 * classic iOS fan.</li>
 * </ul>
 *
 * Iconify is Copyright (C) Mahmud0808 and contributors, GPL-3.0. See NOTICE.md.
 */
public final class IosGlyphs {
    // Signal and airplane: owner-supplied vectors (PxVectors), cropped to their drawn bounds.
    private static final Path[] SIGNAL = new Path[4];
    private static final RectF SIGNAL_BOUNDS = new RectF();
    private static final Path AIRPLANE = new Path();
    private static final RectF AIRPLANE_BOUNDS = new RectF();

    static {
        Matrix matrix = new Matrix();
        matrix.setScale(PxVectors.SIGNAL_SCALE_X, PxVectors.SIGNAL_SCALE_Y);
        matrix.postTranslate(PxVectors.SIGNAL_TRANSLATE_X, PxVectors.SIGNAL_TRANSLATE_Y);
        List<Path> bars = SvgPath.subpaths(PxVectors.SIGNAL_BARS);
        if (bars.size() != SIGNAL.length) throw new IllegalStateException("Expected four signal bars");
        RectF bounds = new RectF();
        for (Path bar : bars) bar.transform(matrix);
        // Order the bars left to right, shortest first.
        bars.sort((a, b) -> {
            RectF ra = new RectF(), rb = new RectF();
            a.computeBounds(ra, true);
            b.computeBounds(rb, true);
            return Float.compare(ra.left, rb.left);
        });
        for (int i = 0; i < SIGNAL.length; i++) {
            SIGNAL[i] = bars.get(i);
            SIGNAL[i].computeBounds(bounds, true);
            if (i == 0) SIGNAL_BOUNDS.set(bounds);
            else SIGNAL_BOUNDS.union(bounds);
        }
        for (Path bar : SIGNAL) bar.offset(-SIGNAL_BOUNDS.left, -SIGNAL_BOUNDS.top);
        SIGNAL_BOUNDS.offsetTo(0, 0);

        matrix.setScale(PxVectors.AIRPLANE_SCALE, PxVectors.AIRPLANE_SCALE);
        matrix.postTranslate(PxVectors.AIRPLANE_TRANSLATE_X, PxVectors.AIRPLANE_TRANSLATE_Y);
        for (Path part : SvgPath.subpaths(PxVectors.AIRPLANE)) AIRPLANE.addPath(part, matrix);
        AIRPLANE.computeBounds(AIRPLANE_BOUNDS, true);
        AIRPLANE.offset(-AIRPLANE_BOUNDS.left, -AIRPLANE_BOUNDS.top);
        AIRPLANE_BOUNDS.offsetTo(0, 0);
    }

    // Battery, Iconify iOS 15 grid.
    private static final float BATTERY_LEFT = .97f, BATTERY_TOP = .78f;
    private static final float BATTERY_W = 23.03f - BATTERY_LEFT, BATTERY_H = 11.22f - BATTERY_TOP;
    private static final RectF FILL = new RectF(2.87f, 2.63f, 19.13f, 9.37f);
    private static final float FILL_RADIUS = 1.45f;
    private static final Path FRAME = batteryFrame();
    private static final Path BOLT = bolt();

    // Wi-Fi, module's own drawing.
    private static final float WIFI_W = 15.45f, WIFI_H = 11.3f;
    private static final Path[] WIFI = {wifiOuter(), wifiInner(), wifiBase()};

    public static final int CHARGING = 0xFF34C759, POWER_SAVE = 0xFFFFCC0A, LOW = 0xFFFF3B30;
    private static final float FRAME_OPACITY = .4f, UNLIT_OPACITY = .3f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knockout = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path level = new Path();
    private final RectF levelRect = new RectF();

    public IosGlyphs() {
        knockout.setStyle(Paint.Style.STROKE);
        knockout.setStrokeJoin(Paint.Join.ROUND);
        knockout.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    public static float signalWidth(float height) {
        return height * SIGNAL_BOUNDS.width() / SIGNAL_BOUNDS.height();
    }

    public static float airplaneWidth(float height) {
        return height * AIRPLANE_BOUNDS.width() / AIRPLANE_BOUNDS.height();
    }

    public void airplane(Canvas canvas, float left, float centerY, float height, int tint) {
        float scale = height / AIRPLANE_BOUNDS.height();
        canvas.save();
        canvas.translate(left, centerY - height / 2f);
        canvas.scale(scale, scale);
        paint.setStyle(Paint.Style.FILL);
        color(tint, 1f);
        canvas.drawPath(AIRPLANE, paint);
        canvas.restore();
    }

    public static float wifiWidth(float height) {
        return height * WIFI_W / WIFI_H;
    }

    public static float batteryWidth(float height) {
        return height * BATTERY_W / BATTERY_H;
    }

    public void signal(Canvas canvas, float left, float centerY, float height, int tint, int bars) {
        float scale = height / SIGNAL_BOUNDS.height();
        canvas.save();
        canvas.translate(left, centerY - height / 2f);
        canvas.scale(scale, scale);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < SIGNAL.length; i++) {
            color(tint, i < bars ? 1f : PxVectors.SIGNAL_UNLIT_ALPHA);
            canvas.drawPath(SIGNAL[i], paint);
        }
        canvas.restore();
    }

    public void wifi(Canvas canvas, float left, float centerY, float height, int tint, int bars,
                     boolean warning) {
        float scale = height / WIFI_H;
        canvas.save();
        canvas.translate(left, centerY - height / 2f);
        canvas.scale(scale, scale);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < WIFI.length; i++) {
            color(tint, bars >= WIFI.length - i ? 1f : UNLIT_OPACITY);
            canvas.drawPath(WIFI[i], paint);
        }
        canvas.restore();
        if (warning) {
            // Small "!" after the fan for Wi-Fi without internet.
            color(tint, 1f);
            float x = left + wifiWidth(height) + height * .14f, unit = height / 11f;
            canvas.drawRoundRect(x, centerY - 4.2f * unit, x + 1.4f * unit, centerY + 1.4f * unit,
                    .7f * unit, .7f * unit, paint);
            canvas.drawCircle(x + .7f * unit, centerY + 3.4f * unit, .75f * unit, paint);
        }
    }

    public static float wifiWarningWidth(float height) {
        return height * .14f + height / 11f * 1.4f;
    }

    public void battery(Canvas canvas, float left, float centerY, float height, int tint,
                        BarState.Battery battery) {
        float scale = height / BATTERY_H;
        int layer = canvas.saveLayer(left, centerY - height / 2f,
                left + batteryWidth(height), centerY + height / 2f, null);
        canvas.translate(left, centerY - height / 2f);
        canvas.scale(scale, scale);
        canvas.translate(-BATTERY_LEFT, -BATTERY_TOP);

        paint.setStyle(Paint.Style.FILL);
        color(tint, FRAME_OPACITY);
        canvas.drawPath(FRAME, paint);

        int fill = switch (battery.fill()) {
            case CHARGING -> CHARGING;
            case POWER_SAVE -> POWER_SAVE;
            case LOW -> LOW;
            case NORMAL -> tint;
        };
        level.reset();
        if (battery.level() > 0) {
            float right = battery.level() >= 95 ? FILL.right
                    : FILL.left + FILL.width() * battery.level() / 100f;
            levelRect.set(FILL.left, FILL.top, Math.max(right, FILL.left + .6f), FILL.bottom);
            float radius = Math.min(FILL_RADIUS, levelRect.width() / 2f);
            level.addRoundRect(levelRect, radius, radius, Path.Direction.CW);
            // Coloured states keep the tint's alpha so fades still apply.
            color(fill, battery.fill() == BarState.Fill.NORMAL ? 1f : Color.alpha(tint) / 255f);
            canvas.drawPath(level, paint);
        }
        if (battery.charging()) {
            // Iconify cuts a protective outline round the bolt, then draws it in the tint.
            knockout.setStrokeWidth(1.4f);
            canvas.drawPath(BOLT, knockout);
            color(tint, 1f);
            canvas.drawPath(BOLT, paint);
        }
        canvas.restoreToCount(layer);
    }

    private void color(int tint, float opacity) {
        paint.setColor(tint);
        paint.setAlpha(Math.round(Color.alpha(tint) * opacity));
    }

    /** Iconify config_landscapeBatteryPerimeteriOS15: outer ring with inner cut-out, plus terminal. */
    private static Path batteryFrame() {
        Path path = new Path();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRoundRect(new RectF(.97f, .78f, 21.03f, 11.22f), 2.82f, 2.82f, Path.Direction.CW);
        path.addRoundRect(new RectF(2f, 1.75f, 20f, 10.25f), 2f, 2f, Path.Direction.CCW);
        path.moveTo(21.82f, 7.59f);
        path.cubicTo(23.43f, 7.11f, 23.43f, 4.89f, 21.82f, 4.41f);
        path.lineTo(21.82f, 7.59f);
        path.close();
        return path;
    }

    /** Iconify config_landscapeBatteryBoltiOS15. */
    private static Path bolt() {
        Path path = new Path();
        path.moveTo(10.39f, 6.94f);
        path.lineTo(7.95f, 6.94f);
        path.quadTo(7.30f, 6.86f, 7.70f, 6.29f);
        path.lineTo(11.98f, 1.28f);
        path.cubicTo(12.34f, .91f, 13.07f, 1.16f, 12.71f, 2.02f);
        path.lineTo(11.53f, 5.06f);
        path.lineTo(13.97f, 5.06f);
        path.quadTo(14.62f, 5.14f, 14.21f, 5.71f);
        path.lineTo(9.94f, 10.72f);
        path.cubicTo(9.58f, 11.09f, 8.84f, 10.84f, 9.21f, 9.98f);
        path.lineTo(10.39f, 6.94f);
        path.close();
        return path;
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
}
