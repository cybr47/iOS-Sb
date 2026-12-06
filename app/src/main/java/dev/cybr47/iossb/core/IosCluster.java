package dev.cybr47.iossb.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;

/**
 * The right-hand iOS group: mobile signal (and 4G / 5G), Wi-Fi, battery percentage and the
 * horizontal battery. One class serves the home bar, the Quick Settings header and the
 * settings previews, so all three render identically.
 *
 * <p>In the home bar the mobile signal follows smart connectivity (hidden while Wi-Fi is
 * connected). In the panel it is always shown alongside Wi-Fi.
 */
public final class IosCluster extends View {
    /** Samsung's "sec" family follows Settings > Display > Font style. */
    public static final Typeface SYSTEM_FONT = Typeface.create("sec", Typeface.NORMAL);

    private final boolean panel;
    private final IosGlyphs glyphs = new IosGlyphs();
    private final TextPaint text = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
    private Typeface base = SYSTEM_FONT;
    private Typeface regular = Typeface.create(SYSTEM_FONT, 500, false);
    private Typeface semibold = Typeface.create(SYSTEM_FONT, 600, false);

    private BarSettings settings = BarSettings.DEFAULT;
    private BarState state;
    private int tint = Color.WHITE;
    private boolean airplane, cellular, wifi;
    private String network = "", percent = "";
    private float baseIcon, baseWifi, baseText;
    private float signalH, airplaneH, wifiH, batteryH, percentSize, networkSize, contentWidth;

    public IosCluster(Context context, boolean panel) {
        super(context);
        this.panel = panel;
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        text.setFontFeatureSettings("tnum");
        dimensions();
    }

    public boolean panel() {
        return panel;
    }

    public void setContent(BarSettings settings, BarState state) {
        if (settings.equals(this.settings) && state.equals(this.state)) return;
        this.settings = settings;
        this.state = state;
        update();
    }

    public void setTint(int tint) {
        if (this.tint == tint) return;
        this.tint = tint;
        invalidate();
    }

    public int tint() {
        return tint;
    }

    public void setTypeface(Typeface typeface) {
        if (typeface == null) typeface = SYSTEM_FONT;
        if (typeface.equals(base)) return;
        base = typeface;
        regular = Typeface.create(typeface, 500, false);
        semibold = Typeface.create(typeface, 600, false);
        update();
    }

    private void dimensions() {
        baseIcon = dp(11.6f);
        baseWifi = dp(10.6f);
        baseText = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12.5f,
                getResources().getDisplayMetrics());
        sizes();
    }

    /** Applies the per-icon sizes from "Resize status icons". */
    private void sizes() {
        signalH = baseIcon * settings.factor(BarSettings.StatusIcon.SIGNAL);
        airplaneH = baseIcon * settings.factor(BarSettings.StatusIcon.AIRPLANE);
        wifiH = baseWifi * settings.factor(BarSettings.StatusIcon.WIFI);
        batteryH = baseIcon * settings.factor(BarSettings.StatusIcon.BATTERY);
        percentSize = baseText * settings.factor(BarSettings.StatusIcon.PERCENT);
        networkSize = baseText * settings.factor(BarSettings.StatusIcon.NETWORK);
    }

    private void update() {
        if (state == null) return;
        BarState.Radio radio = state.radio();
        airplane = radio.airplane();
        cellular = radio.showsCellular(panel);
        wifi = radio.wifi();
        network = radio.mobileText(panel, settings.networkType());
        sizes();
        percent = settings.batteryPercent().shows(panel) ? state.battery().level() + "%" : "";

        float width = layout(null, null);
        float old = contentWidth;
        contentWidth = width;

        StringBuilder description = new StringBuilder();
        if (airplane) description.append("Airplane mode. ");
        if (cellular) description.append("Mobile signal ").append(radio.displayedCellBars()).append(" of 4 bars. ");
        if (!network.isEmpty()) description.append(network).append(". ");
        if (wifi) description.append("Wi-Fi ").append(radio.wifiBars()).append(" of 3 bars. ");
        description.append("Battery ").append(state.battery().level()).append(" percent");
        if (state.battery().charging()) description.append(", charging");
        setContentDescription(description);

        if (Math.ceil(old) != Math.ceil(contentWidth)) requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = (int) Math.ceil(contentWidth) + getPaddingLeft() + getPaddingRight();
        int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                ? Math.round(dp(20)) : MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(resolveSize(width, widthSpec), height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (state == null) return;
        layout(canvas, state.radio());
    }

    /**
     * Lays the icons out left to right, drawing them when {@code canvas} is set, and returns the
     * width. Each icon keeps its own gap ("Resize status icons"); a gap is space to the icon's
     * left from the previous icon of the group. Airplane mode, always first, is spaced from One
     * UI's system icons. With the percentage hidden, its gap still separates the battery from
     * the connectivity icons, as the module has always drawn it.
     */
    private float layout(Canvas canvas, BarState.Radio radio) {
        if (radio == null) radio = state.radio();
        float x = getPaddingLeft(), start = x;
        boolean any = false;
        if (airplane) {
            x += gap(BarSettings.StatusIcon.AIRPLANE);
            if (canvas != null) glyphs.airplane(canvas, x, y(BarSettings.StatusIcon.AIRPLANE), airplaneH, tint);
            x += IosGlyphs.airplaneWidth(airplaneH);
            any = true;
        }
        if (cellular) {
            if (any) x += gap(BarSettings.StatusIcon.SIGNAL);
            if (canvas != null) {
                glyphs.signal(canvas, x, y(BarSettings.StatusIcon.SIGNAL), signalH, tint, radio.displayedCellBars());
            }
            x += IosGlyphs.signalWidth(signalH);
            any = true;
        }
        if (!network.isEmpty()) {
            if (any) x += gap(BarSettings.StatusIcon.NETWORK);
            x = label(canvas, network, x, y(BarSettings.StatusIcon.NETWORK), networkSize, semibold);
            any = true;
        }
        if (wifi) {
            if (any) x += gap(BarSettings.StatusIcon.WIFI);
            if (canvas != null) {
                glyphs.wifi(canvas, x, y(BarSettings.StatusIcon.WIFI), wifiH, tint, radio.wifiBars(),
                        radio.wifiWarning());
            }
            x += IosGlyphs.wifiWidth(wifiH) + (radio.wifiWarning() ? IosGlyphs.wifiWarningWidth(wifiH) : 0);
            any = true;
        }
        if (any) x += gap(BarSettings.StatusIcon.PERCENT);
        if (!percent.isEmpty()) {
            x = label(canvas, percent, x, y(BarSettings.StatusIcon.PERCENT), percentSize, regular)
                    + gap(BarSettings.StatusIcon.BATTERY);
        }
        if (canvas != null) glyphs.battery(canvas, x, y(BarSettings.StatusIcon.BATTERY), batteryH, tint, state.battery());
        x += IosGlyphs.batteryWidth(batteryH);
        return x - start;
    }

    private float gap(BarSettings.StatusIcon icon) {
        return dp(settings.gap(icon));
    }

    /** Vertical centre of an icon: the view's centre, moved up by a positive offset. */
    private float y(BarSettings.StatusIcon icon) {
        return getHeight() / 2f - dp(settings.offset(icon));
    }

    private float label(Canvas canvas, String value, float x, float centerY, float size, Typeface font) {
        style(size, font);
        if (canvas != null) {
            text.setColor(tint);
            canvas.drawText(value, x, centerY - (text.ascent() + text.descent()) / 2f, text);
        }
        return x + text.measureText(value);
    }

    private float measure(String value, float size, Typeface font) {
        style(size, font);
        return text.measureText(value);
    }

    private void style(float size, Typeface font) {
        text.setTextSize(size);
        text.setTypeface(font);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
