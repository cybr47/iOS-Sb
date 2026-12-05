package dev.cybr47.iossb.core;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

public final class ClassicRow extends ViewGroup {
    public interface Ink {
        int color(int left, int right);
    }

    public interface Icons {
        int count();
        void draw(int index, Canvas canvas, float centerX, float centerY, int size, int tint);
    }

    public record Edges(int left, int cutLeft, int cutRight, int right, int chipStart, int chipEnd) {}
    private static final Edges NONE = new Edges(0, 0, 0, 0, 0, 0);

    private final boolean panel;
    private final boolean preview;
    private final ClassicGlyphs glyphs = new ClassicGlyphs();
    private final TextPaint text = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
    /** Samsung's "sec" family follows the font chosen in Settings > Display > Font style. */
    public static final Typeface SYSTEM_FONT = Typeface.create("sec", Typeface.NORMAL);
    private Typeface base = SYSTEM_FONT;
    private Typeface regular = Typeface.create(SYSTEM_FONT, 500, false);
    private Typeface semibold = Typeface.create(SYSTEM_FONT, 600, false);

    private BarSettings settings = BarSettings.DEFAULT;
    private BarState state;
    private BarState.Clock clock;
    private String percent = "", carrier = "", network = "";
    private Ink ink = (left, right) -> Color.WHITE;
    private Icons systemIcons, demoNotifications;
    private View notificationArea;
    private Edges edges = NONE;
    private float density, iconScale, carrierTextSize, detailTextSize, clockTextSize, suffixTextSize,
            networkTextSize;
    private int left, leftContentEnd, cutLeft, cutRight, right, rightStart, notificationEnd;
    private int notificationCount;
    private boolean active;
    private boolean fits;
    private float startAlpha = 1f, endAlpha = 1f, notificationAlpha = 1f;
    private float glyphY;

    public ClassicRow(Context context, boolean panel, boolean preview) {
        super(context);
        this.panel = panel;
        this.preview = preview;
        setClipChildren(false);
        setClipToPadding(false);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setWillNotDraw(false);
        text.setFontFeatureSettings("tnum");
        refreshDimensions();
    }

    public void setContent(BarSettings settings, BarState state) {
        if (settings.equals(this.settings) && state.equals(this.state)) return;
        this.settings = settings;
        this.state = state;
        clock = state.clock(settings);
        percent = settings.batteryPercent().shows(panel) ? state.battery().level() + "%" : "";
        setContentDescription((panel ? "Panel status bar" : "Main status bar") + ", "
                + state.battery().level() + " percent battery" + (panel ? "" : ", " + clock.time()
                + (clock.suffix().isEmpty() ? "" : " " + clock.suffix())));
        reflow();
    }

    public void setEdges(Edges edges) {
        if (edges.equals(this.edges)) return;
        this.edges = edges;
        reflow();
    }

    public Edges edges() {
        return edges;
    }

    /** Uses the typeface SystemUI itself renders the status bar with, so user font choices apply. */
    public void setTypeface(Typeface typeface) {
        if (typeface == null) typeface = SYSTEM_FONT;
        if (typeface.equals(base)) return;
        base = typeface;
        regular = Typeface.create(typeface, 500, false);
        semibold = Typeface.create(typeface, 600, false);
        reflow();
    }

    public void setInk(Ink ink) {
        this.ink = ink;
        invalidate();
    }

    public void setIcons(Icons systemIcons, Icons demoNotifications) {
        this.systemIcons = systemIcons;
        this.demoNotifications = demoNotifications;
        reflow();
    }

    public void iconsChanged() {
        reflow();
    }

    public void setNativeNotificationArea(View area) {
        if (notificationArea == area) return;
        notificationArea = area;
        requestLayout();
    }

    public BarGeometry.Notifications notifications(int eligible) {
        return BarGeometry.notifications(Math.max(0, notificationEnd - cutRight), eligible,
                dp(16), dp(13), dp(5.5f));
    }

    public void setNotificationCount(int count) {
        if (notificationCount == count) return;
        notificationCount = count;
        invalidate();
    }

    public void setActive(boolean active) {
        if (this.active == active) return;
        this.active = active;
        setImportantForAccessibility(active ? IMPORTANT_FOR_ACCESSIBILITY_YES
                : IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        invalidate();
    }

    public void showGroups(float start, float end, float notifications) {
        if (start == startAlpha && end == endAlpha && notifications == notificationAlpha) return;
        startAlpha = start;
        endAlpha = end;
        notificationAlpha = notifications;
        invalidate();
    }

    public boolean fits() {
        return fits;
    }

    private void reflow() {
        int oldCutRight = cutRight, oldEnd = notificationEnd;
        calculate(getWidth());
        if (oldCutRight != cutRight || oldEnd != notificationEnd) requestLayout();
        invalidate();
    }

    private void calculate(int width) {
        fits = false;
        if (state == null || width <= 0) return;
        if (preview) {
            // The shade header sits below the camera, so its preview has no cutout gap.
            int gap = panel ? 0 : dp(11);
            edges = new Edges(dp(7), width / 2 - gap, width / 2 + gap, width - dp(7), 0, 0);
        }
        left = Math.min(width, Math.max(0, edges.left()));
        right = Math.min(width, Math.max(left, edges.right()));
        cutLeft = Math.max(left, Math.min(edges.cutLeft(), right));
        cutRight = Math.min(right, Math.max(edges.cutRight(), cutLeft));
        float rightWidth = ClassicGlyphs.BATTERY_WIDTH * iconScale;
        if (!percent.isEmpty()) rightWidth += measure(percent, detailTextSize, regular) + dp(3);
        if (!panel) {
            rightWidth += dp(5) + measure(clock.time(), clockTextSize, semibold);
            if (!clock.suffix().isEmpty()) {
                rightWidth += suffixGap() + measure(clock.suffix(), suffixTextSize, semibold);
            }
        }
        rightStart = (int) Math.floor(right - rightWidth);

        BarState.Radio radio = state.radio();
        network = radio.mobileText();
        networkTextSize = detailTextSize * settings.networkScale() / 100f;
        float radioWidth = 0f;
        if (radio.cellular(panel, settings)) radioWidth += ClassicGlyphs.CELL_WIDTH * iconScale;
        if (radio.airplaneIcon()) radioWidth += 14 * iconScale;
        if (radio.wifi()) {
            if (radioWidth > 0) radioWidth += dp(3);
            radioWidth += (radio.wifiWarning() ? 17 : ClassicGlyphs.WIFI_WIDTH) * iconScale;
        }
        if (!network.isEmpty()) {
            if (radioWidth > 0) radioWidth += dp(2);
            radioWidth += measure(network, networkTextSize, semibold);
        }
        int leftLimit = cutLeft;
        if (edges.chipEnd() > edges.chipStart() && edges.chipStart() < cutLeft) {
            leftLimit = Math.min(leftLimit, edges.chipStart() - dp(3));
        }
        String requestedCarrier = state.carrier(settings, panel);
        float carrierSpace = leftLimit - left - radioWidth - (radioWidth > 0 ? dp(4) : 0);
        if (panel && systemIcons != null) {
            int nearCutout = Math.min(3, systemIcons.count() / 2);
            carrierSpace -= nearCutout * dp(16);
        }
        style(carrierTextSize, regular);
        carrier = TextUtils.ellipsize(requestedCarrier, text, Math.max(0, carrierSpace),
                TextUtils.TruncateAt.END).toString();
        leftContentEnd = left + (int) Math.ceil(text.measureText(carrier)
                + (carrier.isEmpty() || radioWidth == 0 ? 0 : dp(4)) + radioWidth);
        int criticalWidth = !panel && systemIcons != null ? systemIcons.count() * dp(15) : 0;
        notificationEnd = Math.max(cutRight, rightStart - dp(3) - criticalWidth);
        if (!panel && edges.chipStart() >= cutRight && edges.chipEnd() > edges.chipStart()) {
            cutRight = Math.min(notificationEnd, edges.chipEnd() + dp(2));
        }
        fits = rightStart >= cutRight && leftContentEnd <= leftLimit
                && rightStart - cutRight >= criticalWidth;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(width, height);
        calculate(width);
        if (notificationArea != null) {
            notificationArea.measure(MeasureSpec.makeMeasureSpec(Math.max(0, notificationEnd - cutRight),
                    MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        glyphY = getHeight() / 2f;
        if (notificationArea != null) {
            notificationArea.layout(cutRight, 0, notificationEnd, getHeight());
        }
    }

    @Override
    protected void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        refreshDimensions();
        reflow();
    }

    private void refreshDimensions() {
        density = getResources().getDisplayMetrics().density;
        iconScale = .93f * density;
        carrierTextSize = sp(12);
        detailTextSize = sp(10.5f);
        clockTextSize = sp(12.5f);
        suffixTextSize = clockTextSize;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!active || state == null || !fits) return;
        if (startAlpha > 0) drawConnectivity(canvas);
        if (endAlpha > 0) drawBatteryAndClock(canvas);
        if (panel) {
            drawPanelIcons(canvas);
        } else {
            drawMainIcons(canvas);
        }
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (notificationArea == null || !active || !fits || startAlpha <= 0) return;
        canvas.save();
        canvas.clipRect(cutRight, 0, notificationEnd, getHeight());
        super.dispatchDraw(canvas);
        canvas.restore();
    }

    private void drawConnectivity(Canvas canvas) {
        int tint = withAlpha(ink.color(left, leftContentEnd), startAlpha);
        float x = left;
        if (!carrier.isEmpty()) {
            x = label(canvas, carrier, x, carrierTextSize, regular, tint) + dp(4);
        }
        BarState.Radio radio = state.radio();
        if (radio.cellular(panel, settings)) {
            glyphs.cellular(canvas, x, glyphY, iconScale, tint, radio.displayedCellBars());
            x += ClassicGlyphs.CELL_WIDTH * iconScale;
            if (radio.wifi()) x += dp(3);
            if (!network.isEmpty()) x += dp(2);
        }
        if (radio.wifi()) glyphs.wifi(canvas, x, glyphY, iconScale, tint,
                radio.wifiBars(), radio.wifiWarning());
        if (radio.airplaneIcon()) glyphs.airplane(canvas, x, glyphY, iconScale, tint);
        if (!network.isEmpty()) label(canvas, network, x, networkTextSize, semibold, tint);
    }

    private void drawBatteryAndClock(Canvas canvas) {
        int tint = withAlpha(ink.color(rightStart, right), endAlpha);
        float x = rightStart;
        if (!percent.isEmpty()) {
            x = label(canvas, percent, x, detailTextSize, regular, tint) + dp(3);
        }
        glyphs.battery(canvas, x, glyphY, iconScale, tint, state.battery());
        if (!panel) {
            x = label(canvas, clock.time(), x + ClassicGlyphs.BATTERY_WIDTH * iconScale + dp(5),
                    clockTextSize, semibold, tint);
            if (!clock.suffix().isEmpty()) {
                label(canvas, clock.suffix(), x + suffixGap(), suffixTextSize, semibold, tint);
            }
        }
    }

    private void drawMainIcons(Canvas canvas) {
        float alpha = startAlpha * notificationAlpha;
        if (alpha > 0f) {
            int count = demoNotifications == null ? notificationCount : demoNotifications.count();
            BarGeometry.Notifications layout = notifications(count);
            for (int i = 0; demoNotifications != null && i < layout.count(); i++) {
                int x = cutRight + i * layout.step();
                drawSystemIcon(demoNotifications, i, canvas, x, layout.step(), alpha);
            }
            if (layout.overflow()) {
                int x = cutRight + layout.count() * layout.step(), dot = dp(5.5f);
                glyphs.dot(canvas, x + dot / 2f, glyphY, dp(1.25f),
                        withAlpha(ink.color(x, x + dot), alpha));
            }
        }
        if (systemIcons != null && endAlpha > 0f) {
            for (int i = 0; i < systemIcons.count(); i++) {
                drawSystemIcon(systemIcons, i, canvas, notificationEnd + i * dp(15), dp(15), endAlpha);
            }
        }
    }

    private void drawPanelIcons(Canvas canvas) {
        if (systemIcons == null || systemIcons.count() == 0) return;
        int step = dp(16), dotWidth = dp(5.5f);
        if (cutLeft == cutRight) {
            drawCentredPanelIcons(canvas, step, dotWidth);
            return;
        }
        BarGeometry.SystemIcons layout = BarGeometry.systemIcons(
                Math.max(0, cutLeft - leftContentEnd - dp(3)),
                Math.max(0, rightStart - cutRight - dp(3)), systemIcons.count(), step, dotWidth);
        int x = cutLeft - layout.left() * step;
        if (layout.dotOnLeft()) drawDot(canvas, x - dotWidth, dotWidth);
        for (int i = 0; i < layout.count(); i++) {
            if (i == layout.left()) x = cutRight;
            drawSystemIcon(systemIcons, i, canvas, x, step, 1f);
            x += step;
        }
        if (layout.dotOnRight()) drawDot(canvas, cutRight + layout.right() * step, dotWidth);
    }

    /** No cutout in the way: one contiguous group centred on the row, kept clear of both sides. */
    private void drawCentredPanelIcons(Canvas canvas, int step, int dotWidth) {
        int start = leftContentEnd + dp(6), end = rightStart - dp(6);
        int room = Math.max(0, end - start), total = systemIcons.count();
        int count = Math.min(total, room / step);
        boolean dot = count < total;
        if (dot) count = Math.max(0, Math.min(count, (room - dotWidth) / step));
        int width = count * step + (dot ? dotWidth : 0);
        if (width <= 0) return;
        int x = Math.round(cutLeft - width / 2f);
        x = Math.max(start, Math.min(x, end - width));
        for (int i = 0; i < count; i++, x += step) drawSystemIcon(systemIcons, i, canvas, x, step, 1f);
        if (dot) drawDot(canvas, x, dotWidth);
    }

    private void drawSystemIcon(Icons icons, int index, Canvas canvas, int x, int slot, float alpha) {
        icons.draw(index, canvas, x + slot / 2f, glyphY, Math.min(slot, dp(13)),
                withAlpha(ink.color(x, x + slot), alpha));
    }

    private void drawDot(Canvas canvas, int x, int width) {
        glyphs.dot(canvas, x + width / 2f, glyphY, dp(1.25f), ink.color(x, x + width));
    }

    private float label(Canvas canvas, String value, float x, float size, Typeface font, int tint) {
        style(size, font);
        text.setColor(tint);
        float baseline = glyphY - (text.ascent() + text.descent()) / 2f;
        canvas.drawText(value, x, baseline, text);
        return x + text.measureText(value);
    }

    private float suffixGap() {
        return measure(" ", clockTextSize, semibold);
    }

    private float measure(String value, float size, Typeface font) {
        style(size, font);
        return text.measureText(value);
    }

    private void style(float size, Typeface font) {
        text.setTextSize(size);
        text.setTypeface(font);
    }

    private static int withAlpha(int color, float alpha) {
        return (color & 0x00ffffff) | (Math.round(Color.alpha(color) * alpha) << 24);
    }

    public int dp(float value) {
        return Math.round(value * density);
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                getResources().getDisplayMetrics());
    }
}
