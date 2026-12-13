package dev.cybr47.iossb.hook;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;

import dev.cybr47.iossb.core.SymbolDrawable;

/**
 * An icon's own drawable, drawn larger or smaller, higher or lower, and with more or less space to
 * its left. The artwork is the wrapped drawable's and is never changed: tint, colour filter, alpha
 * and state all pass through to it.
 *
 * <p>The size and gap change the intrinsic width only. One UI's icon strip measures and places
 * its icon views by that width, so the neighbours move with it through Samsung's own layout. The
 * intrinsic height stays, so the bar's rows never change, and a taller or shifted icon simply
 * reaches past its view.
 */
final class AdjustedIcon extends DrawableWrapper {
    private final int iconWidth, iconHeight, width;
    private final float scale, left, top;

    /**
     * @param scale  size, 1 is the drawable's own
     * @param offset distance to move up, in px
     * @param gap    space to add on the left, in px; negative to take some away
     */
    AdjustedIcon(Drawable icon, float scale, float offset, float gap) {
        super(icon);
        iconWidth = icon.getIntrinsicWidth();
        iconHeight = icon.getIntrinsicHeight();
        this.scale = scale;
        width = Math.max(1, Math.round(iconWidth * scale + gap));
        left = width - iconWidth * scale;
        top = iconHeight * (1 - scale) / 2f - offset;
        icon.setBounds(0, 0, iconWidth, iconHeight);
    }

    /**
     * Called once the icon view holds this drawable. The view let go of the wrapped one just
     * before, which clears its callback, and an animated icon needs it to ask for new frames.
     */
    void adopt() {
        Drawable icon = getDrawable();
        if (icon != null) icon.setCallback(this);
    }

    @Override public int getIntrinsicWidth() { return width; }
    @Override public int getIntrinsicHeight() { return iconHeight; }

    /** The icon keeps its own size; {@link #draw} places it. */
    @Override
    protected void onBoundsChange(Rect bounds) {
        Drawable icon = getDrawable();
        if (icon != null) icon.setBounds(0, 0, iconWidth, iconHeight);
    }

    @Override
    public void draw(Canvas canvas) {
        draw(canvas, getBounds(), getDrawable());
    }

    /** The same picture with bounds of its own, for One UI's header shadow. */
    Drawable forShadow() {
        Drawable icon = getDrawable();
        // The module's symbols keep a bitmap for one position, so the shadow gets its own.
        Drawable source = icon instanceof SymbolDrawable symbol ? symbol.copy() : icon;
        if (source != icon) source.setBounds(0, 0, iconWidth, iconHeight);
        return new Drawable() {
            @Override public void draw(Canvas canvas) { AdjustedIcon.this.draw(canvas, getBounds(), source); }
            @Override public int getIntrinsicWidth() { return width; }
            @Override public int getIntrinsicHeight() { return iconHeight; }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter filter) {}
        };
    }

    private void draw(Canvas canvas, Rect bounds, Drawable icon) {
        if (icon == null) return;
        int saved = canvas.save();
        // One UI's shadow gives the drawable the whole view; the icon stays in its middle.
        canvas.translate(bounds.left + (bounds.width() - width) / 2f + left,
                bounds.top + (bounds.height() - iconHeight) / 2f + top);
        canvas.scale(scale, scale);
        icon.draw(canvas);
        canvas.restoreToCount(saved);
    }
}
