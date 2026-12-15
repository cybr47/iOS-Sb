package dev.cybr47.iossb.core;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.View;

/**
 * One UI 6's standing battery, with its percentage on the left or right, for One UI 9's own status
 * bar and Quick Settings header while the iOS status bar is off.
 *
 * <p>The drawing follows {@code LegacySamsungBatteryMeterDrawable.draw} from One UI 6 SystemUI:
 * the cap and the base are Samsung's paths, dimmed when not reached; the body between them is
 * split at the level into a 35% part and a filled part; a charging bolt is light above the split
 * and dark below it; "!" marks a critical level. Samsung scans a scratch bitmap each frame to find
 * the body and builds a bitmap for the bolt; here the body comes from the paths' known edges and
 * the bolt is drawn twice with a clip, so drawing allocates nothing. The battery's missing-battery
 * "X" and overheat blink are not shown: the module does not read battery health.
 */
public final class SamsungBatteryView extends View {
    private static final Path CAP = path(SamsungSpec.CAP), BASE = path(SamsungSpec.BASE),
            BOLT = path(SamsungSpec.BOLT);
    private static final int BODY_ALPHA = 0x59;
    private static final int FALLBACK_ERROR = 0xFFF4473D;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint body = new Paint();
    private final TextPaint text = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint warning = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
    private final int error;
    private final float gap, density;
    /** Whole pixels, from the size setting; the width keeps One UI 6's proportion. */
    private float iconWidth, iconHeight, offset;
    private int size = BarSettings.DEFAULT_SAMSUNG_SIZE, textSize = BarSettings.DEFAULT_SAMSUNG_TEXT;
    /** The percentage's own vertical shift in px, on top of the battery's, positive up. */
    private float textShift;
    private float warningHeight;
    private Typeface typeface = IosCluster.SYSTEM_FONT;
    private BarSettings.SamsungPercent placement = BarSettings.SamsungPercent.LEFT;
    private int tint = Color.WHITE, level = -1;
    private boolean charging;
    private String percent = "";

    public SamsungBatteryView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        gap = SamsungSpec.PERCENT_GAP_DP * density;
        TypedArray values = context.obtainStyledAttributes(new int[] {android.R.attr.colorError});
        error = values.getColor(0, FALLBACK_ERROR);
        values.recycle();
        // Samsung's paints draw the body with SRC, replacing the edge rows of the cap and the base.
        body.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
        warning.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        warning.setTextAlign(Paint.Align.CENTER);
        resize(BarSettings.DEFAULT_SAMSUNG_SIZE);
        text.setTextSize(textPixels(BarSettings.DEFAULT_SAMSUNG_TEXT));
        text.setTypeface(Typeface.create(typeface, 500, false));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private static Path path(String data) {
        Path path = new Path();
        for (Object[] command : new PathData(data).commands) {
            float[] v = (float[]) command[1];
            switch ((char) command[0]) {
                case 'M' -> path.moveTo(v[0], v[1]);
                case 'L' -> path.lineTo(v[0], v[1]);
                case 'C' -> path.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]);
                default -> path.close();
            }
        }
        return path;
    }

    private float textPixels(int tenthsOfSp) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, tenthsOfSp / 10f,
                getResources().getDisplayMetrics());
    }

    /** The icon's size from its height in tenths of a dp; "!" scales with it. */
    private void resize(int tenthsOfDp) {
        size = tenthsOfDp;
        iconHeight = Math.max(1, Math.round(tenthsOfDp / 10f * density));
        iconWidth = SamsungSpec.widthFor((int) iconHeight);
        warning.setTextSize(SamsungSpec.TEXT_RATIO * iconHeight);
        warningHeight = -warning.getFontMetrics().ascent;
    }

    /**
     * Updates level, charging, the battery's size and height, and the percentage's position, size
     * and height; redraws only on a change.
     */
    public void setContent(BarSettings settings, BarState.Battery battery) {
        BarSettings.SamsungPercent placement = settings.samsungPercent();
        int level = battery.level();
        boolean charging = battery.charging();
        float shift = settings.samsungOffset() / 10f * density;
        boolean sized = settings.samsungSize() != size;
        boolean lettered = settings.samsungPercentSize() != textSize;
        float textUp = settings.samsungPercentOffset() / 10f * density;
        if (placement == this.placement && level == this.level && charging == this.charging && !sized
                && !lettered && shift == offset && textUp == textShift) return;
        boolean resize = placement != this.placement || level != this.level || sized || lettered;
        if (sized) resize(settings.samsungSize());
        if (lettered) {
            textSize = settings.samsungPercentSize();
            text.setTextSize(textPixels(textSize));
        }
        offset = shift;
        textShift = textUp;
        this.placement = placement;
        this.level = level;
        this.charging = charging;
        percent = placement == BarSettings.SamsungPercent.HIDDEN ? "" : level + "%";
        setContentDescription("Battery " + level + " percent" + (charging ? ", charging" : ""));
        if (resize) requestLayout();
        invalidate();
    }

    public void setTint(int tint) {
        if (this.tint == tint) return;
        this.tint = tint;
        invalidate();
    }

    public void setTypeface(Typeface typeface) {
        if (typeface == null) typeface = IosCluster.SYSTEM_FONT;
        if (typeface.equals(this.typeface)) return;
        this.typeface = typeface;
        text.setTypeface(Typeface.create(typeface, 500, false));
        requestLayout();
        invalidate();
    }

    private float textWidth() {
        return percent.isEmpty() ? 0f : text.measureText(percent) + gap;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = (int) Math.ceil(textWidth() + iconWidth) + getPaddingLeft() + getPaddingRight();
        int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
                ? (int) iconHeight + getPaddingTop() + getPaddingBottom() : MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(resolveSize(width, widthSpec), height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (level < 0) return;
        float darkness = SamsungSpec.darkness(tint);
        // Whole pixels, so the body's edges stay sharp at any height; positive offsets move it up.
        float centerY = Math.round(getHeight() / 2f - offset);
        float x = getPaddingLeft();
        if (placement == BarSettings.SamsungPercent.LEFT) {
            text.setColor(tint);
            canvas.drawText(percent, x, textBaseline(centerY), text);
            x += textWidth();
        }
        drawIcon(canvas, Math.round(x), Math.round(centerY - iconHeight / 2f), darkness);
        if (placement == BarSettings.SamsungPercent.RIGHT) {
            text.setColor(tint);
            canvas.drawText(percent, x + iconWidth + gap, textBaseline(centerY), text);
        }
    }

    /** Centres the percentage on the battery, then moves it by its own height setting. */
    private float textBaseline(float centerY) {
        return centerY - textShift - (text.ascent() + text.descent()) / 2f;
    }

    /** The battery with its top left at whole pixels, so the body's edges are sharp. */
    private void drawIcon(Canvas canvas, float left, float top, float darkness) {
        float w = iconWidth, h = iconHeight;
        float sx = w / SamsungSpec.VIEW_W, sy = h / SamsungSpec.VIEW_H;
        float alpha = SamsungSpec.ALPHA_LIGHT_ICONS
                + (SamsungSpec.ALPHA_DARK_ICONS - SamsungSpec.ALPHA_LIGHT_ICONS) * darkness;
        int saved = canvas.saveLayerAlpha(left, top - 1f, left + w, top + h + 1f, Math.round(255 * alpha));
        canvas.translate(left, top);
        int colour = SamsungSpec.lowColour(level, charging) ? error : tint;

        // Cap and base, Samsung's paths scaled to the icon.
        canvas.save();
        canvas.scale(sx, sy);
        fill(tint, SamsungSpec.capFilled(level) ? 255 : SamsungSpec.DIM_ALPHA);
        canvas.drawPath(CAP, paint);
        boolean base = SamsungSpec.baseFilled(level);
        fill(base ? colour : tint, base ? 255 : SamsungSpec.DIM_ALPHA);
        canvas.drawPath(BASE, paint);
        canvas.restore();

        // The body, one pixel into the cap and the base as Samsung's scan gives it.
        float bodyTop = (float) Math.floor(SamsungSpec.BODY_TOP * sy);
        float bodyBottom = (float) Math.ceil(SamsungSpec.BODY_BOTTOM * sy);
        float filled = (int) ((bodyBottom - bodyTop) * SamsungSpec.fillFraction(level));
        float split = bodyBottom - filled;
        body.setColor(tint & 0xffffff | BODY_ALPHA << 24);
        canvas.drawRect(0f, bodyTop, w, split, body);
        body.setColor(colour);
        canvas.drawRect(0f, split, w, bodyBottom, body);

        if (charging) {
            int light = SamsungSpec.blend(darkness, SamsungSpec.BOLT_LIGHT, SamsungSpec.BOLT_DARK);
            int dark = SamsungSpec.blend(darkness, SamsungSpec.BOLT_DARK, SamsungSpec.BOLT_LIGHT);
            bolt(canvas, 0f, split, w, h, sx, sy, level <= SamsungSpec.CRITICAL ? light : dark);
            bolt(canvas, 0f, 0f, w, split, sx, sy, light);
        } else if (SamsungSpec.warning(level, false)) {
            warning.setColor(error);
            canvas.drawText("!", w * .5f, (h + warningHeight) * .48f, warning);
        }
        canvas.restoreToCount(saved);
    }

    private void bolt(Canvas canvas, float left, float top, float right, float bottom, float sx, float sy, int colour) {
        if (bottom <= top) return;
        canvas.save();
        canvas.clipRect(left, top, right, bottom);
        canvas.scale(sx, sy);
        fill(colour, 255);
        canvas.drawPath(BOLT, paint);
        canvas.restore();
    }

    private void fill(int colour, int alpha) {
        paint.setColor(colour);
        paint.setAlpha(Math.round(Color.alpha(colour) * alpha / 255f));
    }
}
