package dev.cybr47.iossb.core;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

/**
 * Draws the cluster's icons from the measurements in {@link IosSpec}. {@code scale} is always
 * px per point, {@code left} the icon's left edge and {@code centerY} its vertical centre.
 * Shapes are built once and shared; drawing allocates nothing.
 */
public final class IosGlyphs {
    private static final Path[] WIFI = new Path[IosSpec.WIFI_RADII.length];
    private static final Path BODY = new Path(), TERMINAL = terminal(), BOLT = bolt(),
            AIRPLANE = StatusSymbol.AIRPLANE.path();
    /** The bolt's corner rounding, and the clear band around it. */
    private static final float BOLT_STROKE = 1f, BOLT_CLEARANCE = 3.3f;
    /** How far the bolt and its clear band reach above and below the battery. */
    private static final float BOLT_OVERHANG = 1.5f;

    static {
        for (int i = 0; i < WIFI.length; i++) WIFI[i] = sector(IosSpec.WIFI_RADII[i]);
        ContinuousCorners.set(BODY, IosSpec.BODY_LEFT, IosSpec.BODY_TOP,
                IosSpec.BODY_LEFT + IosSpec.BODY_W, IosSpec.BODY_TOP + IosSpec.BODY_H,
                IosSpec.BODY_RADIUS, IosSpec.BODY_RADIUS);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);

    public IosGlyphs() {
        paint.setStrokeJoin(Paint.Join.ROUND);
        clear.setStyle(Paint.Style.FILL_AND_STROKE);
        clear.setStrokeJoin(Paint.Join.ROUND);
        clear.setStrokeWidth(BOLT_CLEARANCE);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    public static float signalWidth(float scale) {
        return IosSpec.SIGNAL_W * scale;
    }

    /** Px per point for a Wi-Fi fan {@code height} px tall. */
    public static float wifiScale(float height) {
        return height / IosSpec.WIFI_H;
    }

    public static float wifiWidth(float scale) {
        return IosSpec.WIFI_W * scale;
    }

    public static float wifiWarningWidth(float scale) {
        return 3.1f * scale;
    }

    public static float batteryWidth(float scale) {
        return IosSpec.BATTERY_W * scale;
    }

    public static float airplaneWidth(float scale) {
        return StatusSymbol.AIRPLANE.width * scale;
    }

    public void airplane(Canvas canvas, float left, float centerY, float scale, int tint) {
        int saved = origin(canvas, left, centerY, scale, StatusSymbol.AIRPLANE.height);
        fill(tint, 1f);
        canvas.drawPath(AIRPLANE, paint);
        canvas.restoreToCount(saved);
    }

    /**
     * The bars are drawn in pixels with every straight edge on a pixel boundary: at a fractional
     * scale their sides would otherwise fall inside a pixel and blur, unlike the curved icons.
     * All bars share one whole-pixel width; only the spacing between them may differ by a pixel.
     *
     * @param shiftX how far the canvas is moved right of the pixel grid, in px (0 for none)
     */
    public void signal(Canvas canvas, float left, float centerY, float scale, int tint, int bars,
                       float shiftX) {
        float width = Math.max(1f, Math.round(IosSpec.BAR_W * scale));
        float bottom = Math.round(centerY + IosSpec.SIGNAL_H * scale / 2f);
        float radius = Math.min(IosSpec.BAR_RADIUS * scale, width / 2f);
        for (int i = 0; i < 4; i++) {
            fill(tint, i < bars ? 1f : IosSpec.INACTIVE);
            float x = Math.round(left + shiftX + i * IosSpec.BAR_STEP * scale) - shiftX;
            float top = bottom - Math.max(width, Math.round(IosSpec.barHeight(i) * scale));
            canvas.drawRoundRect(x, top, x + width, bottom, radius, radius, paint);
        }
    }

    /** {@code warning}: connected without internet, shown as a small "!" after the fan. */
    public void wifi(Canvas canvas, float left, float centerY, float scale, int tint, int bars,
                     boolean warning) {
        int saved = origin(canvas, left, centerY, scale, IosSpec.WIFI_H);
        paint.setStrokeWidth(IosSpec.WIFI_STROKE);
        for (int i = 0; i < WIFI.length; i++) {
            fill(tint, i < bars ? 1f : IosSpec.INACTIVE);
            // One operation for fill and outline, so dimmed sectors have no darker overlap.
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            canvas.drawPath(WIFI[i], paint);
        }
        if (warning) {
            fill(tint, 1f);
            float x = IosSpec.WIFI_W + 1.5f;
            canvas.drawRoundRect(x, 1.6f, x + 1.6f, 8f, .8f, .8f, paint);
            canvas.drawCircle(x + .8f, 10.35f, .9f, paint);
        }
        canvas.restoreToCount(saved);
    }

    /** A network type such as "5G"; nothing is drawn for one without a shape. */
    public void network(Canvas canvas, String type, float left, float centerY, float scale, int tint) {
        NetworkLabel label = NetworkLabel.of(type);
        if (label != null) network(canvas, label, left, centerY, scale, tint);
    }

    public static float networkWidth(String type, float scale) {
        NetworkLabel label = NetworkLabel.of(type);
        return label == null ? 0f : label.width() * scale;
    }

    void network(Canvas canvas, NetworkLabel label, float left, float centerY, float scale, int tint) {
        fill(tint, 1f);
        label.draw(canvas, left, centerY, scale, paint);
    }

    /**
     * The outlined battery: a translucent rim, a separate fill with a clear gap to it, and the
     * terminal on the right. The rim keeps its own opacity at every level, so it stays visible
     * at 100%. Only the charging bolt needs a layer, for the clear band cut around it.
     */
    public void battery(Canvas canvas, float left, float centerY, float scale, int tint,
                        BarState.Battery battery) {
        int saved = origin(canvas, left, centerY, scale, IosSpec.BATTERY_H);
        if (battery.charging()) {
            canvas.saveLayer(0f, -BOLT_OVERHANG, IosSpec.BATTERY_W, IosSpec.BATTERY_H + BOLT_OVERHANG, null);
        }
        fill(tint, IosSpec.TERMINAL_OPACITY);
        canvas.drawPath(TERMINAL, paint);
        fill(tint, IosSpec.BODY_OPACITY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(IosSpec.BODY_STROKE);
        canvas.drawPath(BODY, paint);

        int level = battery.level();
        float height = IosSpec.fillHeight(level), radius = IosSpec.fillRadius(level);
        float top = IosSpec.FILL_TOP + (IosSpec.FILL_H - height) / 2f;
        switch (battery.fill()) {
            case CHARGING -> state(IosSpec.GREEN, tint);
            case POWER_SAVE -> state(IosSpec.YELLOW, tint);
            case LOW -> state(IosSpec.RED, tint);
            case NORMAL -> fill(tint, 1f);
        }
        canvas.drawRoundRect(IosSpec.FILL_LEFT, top, IosSpec.FILL_LEFT + IosSpec.fillWidth(level),
                top + height, radius, radius, paint);

        if (battery.charging()) {
            canvas.drawPath(BOLT, clear);
            fill(tint, 1f);
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            paint.setStrokeWidth(BOLT_STROKE);
            canvas.drawPath(BOLT, paint);
        }
        canvas.restoreToCount(saved);
    }

    private static int origin(Canvas canvas, float left, float centerY, float scale, float height) {
        int saved = canvas.save();
        canvas.translate(left, centerY - height * scale / 2f);
        canvas.scale(scale, scale);
        return saved;
    }

    private void fill(int color, float opacity) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setAlpha(Math.round(Color.alpha(color) * opacity));
    }

    /** A state colour, with the tint's alpha so the bar's fades still apply. */
    private void state(int color, int tint) {
        fill(color, Color.alpha(tint) / 255f);
    }

    /** One Wi-Fi sector between two radii. */
    private static Path sector(float[] radii) {
        float cx = IosSpec.WIFI_CX, cy = IosSpec.WIFI_CY, inner = radii[0], outer = radii[1];
        Path path = new Path();
        path.arcTo(new RectF(cx - outer, cy - outer, cx + outer, cy + outer),
                IosSpec.WIFI_START, IosSpec.WIFI_SWEEP, true);
        if (inner == 0f) {
            path.lineTo(cx, cy);
        } else {
            path.arcTo(new RectF(cx - inner, cy - inner, cx + inner, cy + inner),
                    IosSpec.WIFI_START + IosSpec.WIFI_SWEEP, -IosSpec.WIFI_SWEEP, false);
        }
        path.close();
        return path;
    }

    /** The slice of a circle right of a vertical cut, as tall as the cut and centred on the body. */
    private static Path terminal() {
        float w = IosSpec.TERMINAL_W, half = IosSpec.TERMINAL_H / 2f;
        float r = (half * half + w * w) / (2f * w);
        float cx = IosSpec.TERMINAL_LEFT + w - r, cy = IosSpec.TERMINAL_TOP + half;
        float angle = (float) Math.toDegrees(Math.asin(half / r));
        Path path = new Path();
        path.addArc(new RectF(cx - r, cy - r, cx + r, cy + r), -angle, 2f * angle);
        path.close();
        return path;
    }

    /** Six points, the same after a half turn around the battery's centre. */
    private static Path bolt() {
        float[] half = {1.95f, -6.3f, -3.95f, .78f, -.55f, .78f};
        float[] points = new float[12];
        for (int i = 0; i < 12; i++) {
            float value = i < 6 ? half[i] : -half[i - 6];
            points[i] = value + (i % 2 == 0 ? IosSpec.BOLT_CX : IosSpec.BOLT_CY);
        }
        return Shapes.line(true, points);
    }
}
