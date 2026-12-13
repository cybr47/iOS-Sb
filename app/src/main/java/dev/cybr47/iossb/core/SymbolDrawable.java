package dev.cybr47.iossb.core;

import android.content.res.ColorStateList;
import android.graphics.BlendMode;
import android.graphics.BlendModeColorFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * A {@link StatusSymbol} that takes the place of one of One UI's icons. It reports the size of
 * the drawable it replaces, so the icon view and its neighbours keep their layout, and follows
 * the tint, colour filter and alpha the icon view applies. Its edges are as smooth as One UI's own, see {@link SmoothShape}.
 */
public final class SymbolDrawable extends Drawable {
    private final StatusSymbol symbol;
    /** Built before the drawable is used: a failure surfaces here and never while drawing. */
    private final SmoothShape shape;
    private final int width, height;
    private final float density, scale;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ColorStateList tint;
    private BlendMode tintMode = BlendMode.SRC_IN;
    private ColorFilter filter;
    private int alpha = 255;

    /** {@code width} and {@code height}: intrinsic size, in px, of the drawable being replaced. */
    public SymbolDrawable(StatusSymbol symbol, int width, int height, float density) {
        this.symbol = symbol;
        shape = new SmoothShape(symbol.path());
        this.width = width;
        this.height = height;
        this.density = density;
        scale = symbol.scale(width, height, density);
        paint.setColor(Color.WHITE);
        applyAlpha();
    }

    /** A separate instance of the same icon, for the header's shadow. */
    public SymbolDrawable copy() {
        return new SymbolDrawable(symbol, width, height, density);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        float size = scale * Math.min(bounds.width() / (float) width, bounds.height() / (float) height);
        int saved = canvas.save();
        canvas.translate(bounds.exactCenterX() - symbol.width * size / 2f,
                bounds.exactCenterY() - symbol.height * size / 2f);
        canvas.scale(size, size);
        shape.draw(canvas, paint);
        canvas.restoreToCount(saved);
    }

    @Override public int getIntrinsicWidth() { return width; }
    @Override public int getIntrinsicHeight() { return height; }
    @Override public int getAlpha() { return alpha; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public ColorFilter getColorFilter() { return filter; }

    @Override
    public void setAlpha(int value) {
        if (alpha == value) return;
        alpha = value;
        applyAlpha();
        invalidateSelf();
    }

    private void applyAlpha() {
        paint.setAlpha(Math.round(alpha * symbol.opacity));
    }

    @Override
    public void setColorFilter(ColorFilter value) {
        filter = value;
        applyColor();
        invalidateSelf();
    }

    @Override
    public void setTintList(ColorStateList value) {
        tint = value;
        applyColor();
        invalidateSelf();
    }

    @Override
    public void setTintBlendMode(BlendMode value) {
        tintMode = value == null ? BlendMode.SRC_IN : value;
        applyColor();
        invalidateSelf();
    }

    @Override
    public boolean isStateful() {
        return tint != null && tint.isStateful();
    }

    @Override
    protected boolean onStateChange(int[] state) {
        if (!isStateful()) return false;
        applyColor();
        return true;
    }

    /** As in the platform's drawables, a colour filter takes precedence over the tint. */
    private void applyColor() {
        paint.setColorFilter(filter != null ? filter : tint == null ? null
                : new BlendModeColorFilter(tint.getColorForState(getState(), tint.getDefaultColor()), tintMode));
    }
}
