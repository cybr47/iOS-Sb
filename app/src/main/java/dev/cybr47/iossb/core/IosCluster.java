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

        float width = 0;
        if (airplane) width += IosGlyphs.airplaneWidth(airplaneH);
        if (cellular) width += (width > 0 ? dp(4) : 0) + IosGlyphs.signalWidth(signalH);
        if (!network.isEmpty()) width += (width > 0 ? dp(3) : 0) + measure(network, networkSize, semibold);
        if (wifi) {
            width += (width > 0 ? dp(4) : 0) + IosGlyphs.wifiWidth(wifiH);
            if (radio.wifiWarning()) width += IosGlyphs.wifiWarningWidth(wifiH);
        }
        if (width > 0) width += dp(6);
        if (!percent.isEmpty()) width += measure(percent, percentSize, regular) + dp(3);
        width += IosGlyphs.batteryWidth(batteryH);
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
        BarState.Radio radio = state.radio();
        float y = getHeight() / 2f;
        float x = getPaddingLeft();
        boolean any = false;
        if (airplane) {
            glyphs.airplane(canvas, x, y, airplaneH, tint);
            x += IosGlyphs.airplaneWidth(airplaneH);
            any = true;
        }
        if (cellular) {
            if (any) x += dp(4);
            glyphs.signal(canvas, x, y, signalH, tint, radio.displayedCellBars());
            x += IosGlyphs.signalWidth(signalH);
            any = true;
        }
        if (!network.isEmpty()) {
            if (any) x += dp(3);
            x = label(canvas, network, x, y, networkSize, semibold);
            any = true;
        }
        if (wifi) {
            if (any) x += dp(4);
            glyphs.wifi(canvas, x, y, wifiH, tint, radio.wifiBars(), radio.wifiWarning());
            x += IosGlyphs.wifiWidth(wifiH) + (radio.wifiWarning() ? IosGlyphs.wifiWarningWidth(wifiH) : 0);
            any = true;
        }
        if (any) x += dp(6);
        if (!percent.isEmpty()) x = label(canvas, percent, x, y, percentSize, regular) + dp(3);
        glyphs.battery(canvas, x, y, batteryH, tint, state.battery());
    }

    private float label(Canvas canvas, String value, float x, float centerY, float size, Typeface font) {
        style(size, font);
        text.setColor(tint);
        canvas.drawText(value, x, centerY - (text.ascent() + text.descent()) / 2f, text);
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
