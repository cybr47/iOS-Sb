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
 * horizontal battery. One class serves the home bar and the Quick Settings header, so both
 * render identically.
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
    /** The network type as a shape, or null when it has to be drawn as text. */
    private NetworkLabel networkShape;
    /** Px per point at 100%, for the icons and (following the font size setting) the network type. */
    private float baseIcon, baseNetwork, baseText;
    private int leading;
    /**
     * Part of the first icon's shift below one pixel: the start margin holds whole pixels, so
     * this is drawn as an offset inside the cluster (0 to 1 px) to keep 0.1 dp steps exact.
     */
    private float leadingFraction;
    private float signalScale, airplaneScale, wifiScale, batteryScale, networkScale;
    private float percentSize, networkSize, contentWidth;

    public IosCluster(Context context, boolean panel) {
        super(context);
        this.panel = panel;
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        text.setFontFeatureSettings("tnum");
        // On the GPU a path's edges have three shades at most and look stepped beside One UI's
        // icons, which the CPU draws. This layer is drawn by the CPU too, and only again when the
        // content, size or tint changes; moving or fading the bar reuses it.
        setLayerType(LAYER_TYPE_SOFTWARE, null);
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
        baseIcon = dp(IosSpec.DP_PER_POINT);
        baseNetwork = sp(IosSpec.DP_PER_POINT);
        baseText = sp(12.5f);
        sizes();
    }

    /** Applies the per-icon sizes from "Resize status icons". */
    private void sizes() {
        signalScale = baseIcon * settings.factor(BarSettings.StatusIcon.SIGNAL, panel);
        airplaneScale = baseIcon * settings.factor(BarSettings.StatusIcon.AIRPLANE, panel);
        wifiScale = baseIcon * settings.factor(BarSettings.StatusIcon.WIFI, panel);
        batteryScale = baseIcon * settings.factor(BarSettings.StatusIcon.BATTERY, panel);
        percentSize = baseText * settings.factor(BarSettings.StatusIcon.PERCENT, panel);
        networkSize = baseText * settings.factor(BarSettings.StatusIcon.NETWORK, panel);
        networkScale = baseNetwork * settings.factor(BarSettings.StatusIcon.NETWORK, panel);
    }

    private void update() {
        if (state == null) return;
        BarState.Radio radio = state.radio();
        airplane = radio.airplane();
        cellular = radio.showsCellular(panel, settings.combineSignal());
        wifi = radio.wifi();
        network = radio.mobileText(panel, settings.networkType());
        networkShape = NetworkLabel.of(network);
        sizes();
        percent = settings.batteryPercent().shows(panel) ? state.battery().level() + "%" : "";

        float oldFraction = leadingFraction;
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

        if (Math.ceil(old + oldFraction) != Math.ceil(contentWidth + leadingFraction)) requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = (int) Math.ceil(contentWidth + leadingFraction) + getPaddingLeft() + getPaddingRight();
        int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                ? Math.round(dp(20)) : MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(resolveSize(width, widthSpec), height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (state == null) return;
        if (leadingFraction == 0f) {
            layout(canvas, state.radio());
            return;
        }
        int saved = canvas.save();
        canvas.translate(leadingFraction, 0);
        layout(canvas, state.radio());
        canvas.restoreToCount(saved);
    }

    /**
     * Lays the icons out left to right, drawing them when {@code canvas} is set, and returns the
     * width. Each icon has its own gap ("Resize status icons"), the space to its left:
     * <ul>
     * <li>after another icon of the group, the gap itself;</li>
     * <li>as the first icon of the group, the space after One UI's own system icons, which the
     * gap changes by its difference from the default (see {@link #leadingShift()}). Without
     * this, mobile signal and Wi-Fi, usually first, would ignore their sliders;</li>
     * <li>for the battery with the percentage hidden, the percentage gap plus the battery
     * gap's difference from its default.</li>
     * </ul>
     * With every gap at its default this is exactly the spacing earlier versions drew.
     */
    private float layout(Canvas canvas, BarState.Radio radio) {
        if (radio == null) radio = state.radio();
        float x = getPaddingLeft(), start = x;
        BarSettings.StatusIcon first = null;
        if (airplane) {
            first = BarSettings.StatusIcon.AIRPLANE;
            if (canvas != null) glyphs.airplane(canvas, x, y(BarSettings.StatusIcon.AIRPLANE), airplaneScale, tint);
            x += IosGlyphs.airplaneWidth(airplaneScale);
        }
        if (cellular) {
            if (first != null) x += gap(BarSettings.StatusIcon.SIGNAL);
            else first = BarSettings.StatusIcon.SIGNAL;
            if (canvas != null) {
                glyphs.signal(canvas, x, y(BarSettings.StatusIcon.SIGNAL), signalScale, tint, radio.displayedCellBars(),
                        leadingFraction);
            }
            x += IosGlyphs.signalWidth(signalScale);
        }
        if (!network.isEmpty()) {
            if (first != null) x += gap(BarSettings.StatusIcon.NETWORK);
            else first = BarSettings.StatusIcon.NETWORK;
            float centerY = y(BarSettings.StatusIcon.NETWORK);
            if (networkShape == null) {
                x = label(canvas, network, x, centerY, networkSize, semibold);
            } else {
                if (canvas != null) glyphs.network(canvas, networkShape, x, centerY, networkScale, tint);
                x += networkShape.width() * networkScale;
            }
        }
        if (wifi) {
            if (first != null) x += gap(BarSettings.StatusIcon.WIFI);
            else first = BarSettings.StatusIcon.WIFI;
            if (canvas != null) {
                glyphs.wifi(canvas, x, y(BarSettings.StatusIcon.WIFI), wifiScale, tint, radio.wifiBars(),
                        radio.wifiWarning());
            }
            x += IosGlyphs.wifiWidth(wifiScale) + (radio.wifiWarning() ? IosGlyphs.wifiWarningWidth(wifiScale) : 0);
        }
        if (!percent.isEmpty()) {
            if (first != null) x += gap(BarSettings.StatusIcon.PERCENT);
            else first = BarSettings.StatusIcon.PERCENT;
            x = label(canvas, percent, x, y(BarSettings.StatusIcon.PERCENT), percentSize, regular)
                    + gap(BarSettings.StatusIcon.BATTERY);
        } else if (first != null) {
            // The percentage's slot is empty; its gap still separates the battery, and the
            // battery's own slider adjusts it from there.
            x += Math.max(0f, gap(BarSettings.StatusIcon.PERCENT) + change(BarSettings.StatusIcon.BATTERY));
        } else {
            first = BarSettings.StatusIcon.BATTERY;
        }
        if (canvas != null) glyphs.battery(canvas, x, y(BarSettings.StatusIcon.BATTERY), batteryScale, tint, state.battery());
        x += IosGlyphs.batteryWidth(batteryScale);
        float shift = change(first);
        leading = (int) Math.floor(shift);
        leadingFraction = shift - leading;
        return x - start;
    }

    /**
     * Extra space, in px, between One UI's system icons and the first icon of the group: how
     * far that icon's gap is from its default. Negative values pull the group closer than stock.
     * The bars apply it as the cluster's start margin, in whole pixels; the remainder is drawn
     * inside the cluster.
     */
    public int leadingShift() {
        return leading;
    }

    /** How far an icon's gap is from its default, in px. */
    private float change(BarSettings.StatusIcon icon) {
        return dp(settings.gap(icon, panel) - icon.defaultGap);
    }

    private float gap(BarSettings.StatusIcon icon) {
        return dp(settings.gap(icon, panel));
    }

    /** Vertical centre of an icon: the view's centre, moved up by a positive offset. */
    private float y(BarSettings.StatusIcon icon) {
        return getHeight() / 2f - dp(settings.offset(icon, panel));
    }

    private float label(Canvas canvas, String value, float x, float centerY, float size, Typeface font) {
        style(size, font);
        if (canvas != null) {
            text.setColor(tint);
            canvas.drawText(value, x, centerY - (text.ascent() + text.descent()) / 2f, text);
        }
        return x + text.measureText(value);
    }

    private void style(float size, Typeface font) {
        text.setTextSize(size);
        text.setTypeface(font);
    }

    private float sp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
